package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import com.example.data.DrawingTool
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Ultra-lightweight Procedural Stereo ASMR Studio Sound Engine for PubWall Android.
 *
 * Performance-first design for silky 60-120fps drawing on all phones & emulators:
 * - Pre-baked decorrelated stereo pink/white texture table (computed once lazily; zero per-sample RNG).
 * - Control-rate (every 32 samples = 2ms) filter/pan/flutter math and branchless soft clipping
 *   (zero per-sample sin/cos/tanh calls).
 * - 100% lock-free pointer move updates (throttled to ~18ms) and lower-than-UI thread priority
 *   so Canvas & Compose UI rendering are never starved.
 * - Sleeps and pauses AudioTrack immediately when muted or idle.
 */
class StudioSoundEngine {

    private data class ToolAcousticProfile(
        val whiteMix: Float,
        val baseFreqHz: Float,
        val speedFreqHz: Float,
        val qFactor: Float,
        val isLowPass: Boolean,
        val baseGain: Float,
        val speedGain: Float,
        val gritRate: Float,
        val flutterHz: Float,
        val flutterDepth: Float,
        val sustainOnHold: Boolean,
        val bodyGain: Float = 0f
    )

    private class FoleyBurst(
        var delaySamples: Int,
        var ageSamples: Int = 0,
        val durationSamples: Int,
        val phaseStep1: Float,
        val phaseStep2: Float,
        var phase1: Float = 0f,
        var phase2: Float = 0f,
        val decayMult: Float,
        var env: Float,
        val panL: Float,
        val panR: Float,
        val noiseMix: Float
    )

    // Pre-baked decorrelated stereo pink + white noise tables (computed once on audio thread)
    private class BakedNoiseBank {
        val pinkL = FloatArray(TABLE_LEN)
        val pinkR = FloatArray(TABLE_LEN)
        val whiteL = FloatArray(TABLE_LEN)
        val whiteR = FloatArray(TABLE_LEN)

        init {
            fillChannel(0x1F2E3D4C5B6A7988L, pinkL, whiteL)
            fillChannel(0x7A8B9CADBECFD1E2L, pinkR, whiteR)
            // Subtle 6.5ms binaural Haas micro-shift baked directly into Right channel
            // for natural headphone ASMR width at zero runtime CPU cost
            val shift = 104
            val tmpP = pinkR.copyOf()
            val tmpW = whiteR.copyOf()
            for (i in 0 until TABLE_LEN) {
                val src = (i - shift + TABLE_LEN) % TABLE_LEN
                pinkR[i] = tmpP[i] * 0.62f + tmpP[src] * 0.38f
                whiteR[i] = tmpW[i] * 0.62f + tmpW[src] * 0.38f
            }
        }

        private fun fillChannel(seed: Long, pinkOut: FloatArray, whiteOut: FloatArray) {
            var rng = seed
            var b0 = 0f
            var b1 = 0f
            var b2 = 0f
            var b3 = 0f
            var b4 = 0f
            var b5 = 0f
            var b6 = 0f
            for (i in 0 until TABLE_LEN) {
                rng = rng * 6364136223846793005L + 1442695040888963407L
                val white = (((rng ushr 40).toInt() and 0xFFFFFF) / 8388608f) - 1f
                whiteOut[i] = white
                b0 = 0.99886f * b0 + white * 0.0555179f
                b1 = 0.99332f * b1 + white * 0.0750759f
                b2 = 0.96900f * b2 + white * 0.1538520f
                b3 = 0.86650f * b3 + white * 0.3104856f
                b4 = 0.55000f * b4 + white * 0.5329522f
                b5 = -0.7616f * b5 - white * 0.0168980f
                val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362f) * 0.145f
                b6 = white * 0.115926f
                pinkOut[i] = pink
            }
            // Smooth 256-sample loop crossfade so wrapping is completely click-free
            val fade = 256
            for (i in 0 until fade) {
                val t = i.toFloat() / fade
                val tail = TABLE_LEN - fade + i
                pinkOut[tail] = pinkOut[tail] * (1f - t) + pinkOut[i] * t
                whiteOut[tail] = whiteOut[tail] * (1f - t) + whiteOut[i] * t
            }
        }
    }

    @Volatile private var enabled: Boolean = false
    @Volatile private var masterVolume: Float = 0.65f
    @Volatile private var released: Boolean = false
    @Volatile private var workerAwake: Boolean = false

    @Volatile private var strokeActive: Boolean = false
    @Volatile private var activeTool: DrawingTool = DrawingTool.GRAPHITE_PENCIL
    @Volatile private var targetGain: Float = 0f
    @Volatile private var targetCutoffHz: Float = 1800f
    @Volatile private var targetPan: Float = 0f
    @Volatile private var targetSpeedNorm: Float = 0f
    @Volatile private var lastMoveUptimeMs: Long = 0L

    // UI-thread pointer tracking (lock-free)
    private var lastScreenX: Float = 0f
    private var lastScreenY: Float = 0f
    private var lastEventTimeMs: Long = 0L
    private var smoothedSpeed: Float = 0f

    private val wakeLock = Object()
    private val foleyLock = Object()
    private val activeFoley = ArrayList<FoleyBurst>(8)

    @Volatile private var audioThread: Thread? = null

    fun setEnabled(isEnabled: Boolean) {
        val changed = enabled != isEnabled
        enabled = isEnabled
        if (!isEnabled) {
            strokeActive = false
            targetGain = 0f
        } else if (!released) {
            ensureThreadStarted()
        }
        if (changed) {
            wakeWorkerIfNeeded(force = true)
        }
    }

    fun setVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
    }

    fun beginStroke(
        tool: DrawingTool,
        screenX: Float,
        screenY: Float,
        viewportWidth: Float
    ) {
        if (!enabled || released) return
        ensureThreadStarted()
        val now = SystemClock.uptimeMillis()
        activeTool = tool
        strokeActive = true
        lastScreenX = screenX
        lastScreenY = screenY
        lastEventTimeMs = now
        lastMoveUptimeMs = now

        val profile = profileFor(tool)
        smoothedSpeed = if (profile.sustainOnHold) 0.55f else 0.24f
        targetSpeedNorm = smoothedSpeed
        targetPan = computePan(screenX, viewportWidth)
        targetCutoffHz = profile.baseFreqHz + profile.speedFreqHz * smoothedSpeed
        targetGain = profile.baseGain + profile.speedGain * smoothedSpeed
        wakeWorkerIfNeeded(force = false)
    }

    /**
     * Lock-free, throttled (~18ms) pointer update so 60-240Hz touch events never contend with audio.
     */
    fun updateStroke(
        tool: DrawingTool,
        screenX: Float,
        screenY: Float,
        viewportWidth: Float
    ) {
        if (!enabled || released) return
        if (!strokeActive) {
            beginStroke(tool, screenX, screenY, viewportWidth)
            return
        }
        val now = SystemClock.uptimeMillis()
        val dtRaw = now - lastEventTimeMs
        if (dtRaw < 18L) return // Throttle to ~55Hz max; audio smoothly interpolates between updates

        val dtMs = dtRaw.coerceIn(18L, 140L).toFloat()
        val distPx = hypot((screenX - lastScreenX).toDouble(), (screenY - lastScreenY).toDouble()).toFloat()
        lastScreenX = screenX
        lastScreenY = screenY
        lastEventTimeMs = now
        lastMoveUptimeMs = now
        activeTool = tool

        val instantSpeed = ((distPx / dtMs) / 2.2f).coerceIn(0f, 1.15f)
        smoothedSpeed = smoothedSpeed * 0.58f + instantSpeed * 0.42f

        val profile = profileFor(tool)
        val effectiveSpeed = if (profile.sustainOnHold) {
            maxOf(0.45f, smoothedSpeed.coerceAtMost(1f))
        } else {
            smoothedSpeed.coerceIn(0f, 1f)
        }
        targetSpeedNorm = effectiveSpeed
        targetPan = computePan(screenX, viewportWidth)
        targetCutoffHz = profile.baseFreqHz + profile.speedFreqHz * effectiveSpeed
        targetGain = if (profile.sustainOnHold) {
            profile.baseGain + profile.speedGain * effectiveSpeed
        } else if (distPx < 0.4f) {
            profile.baseGain * 0.22f
        } else {
            profile.baseGain + profile.speedGain * effectiveSpeed
        }
        wakeWorkerIfNeeded(force = false)
    }

    fun endStroke() {
        strokeActive = false
        targetGain = 0f
        targetSpeedNorm = 0f
        smoothedSpeed = 0f
    }

    fun playCanRattle() {
        if (!enabled || released || masterVolume <= 0.001f) return
        ensureThreadStarted()
        val offsetsMs = intArrayOf(0, 68, 138)
        val freqs = floatArrayOf(1880f, 2140f, 1760f)
        val pans = floatArrayOf(-0.22f, 0.26f, -0.06f)
        val amps = floatArrayOf(0.24f, 0.28f, 0.20f)
        synchronized(foleyLock) {
            if (activeFoley.size > 10) activeFoley.clear()
            for (i in offsetsMs.indices) {
                activeFoley.add(
                    makeFoley(
                        delayMs = offsetsMs[i],
                        durationMs = 105,
                        freq1Hz = freqs[i],
                        freq2Hz = freqs[i] * 1.67f,
                        decayRate = 30f,
                        amp = amps[i],
                        pan = pans[i],
                        noiseMix = 0.20f
                    )
                )
            }
        }
        wakeWorkerIfNeeded(force = false)
    }

    fun playStencilTap() {
        if (!enabled || released || masterVolume <= 0.001f) return
        ensureThreadStarted()
        synchronized(foleyLock) {
            if (activeFoley.size > 10) activeFoley.clear()
            activeFoley.add(
                makeFoley(
                    delayMs = 0,
                    durationMs = 88,
                    freq1Hz = 215f,
                    freq2Hz = 460f,
                    decayRate = 36f,
                    amp = 0.30f,
                    pan = 0f,
                    noiseMix = 0.32f
                )
            )
        }
        wakeWorkerIfNeeded(force = false)
    }

    fun playStudioTick() {
        if (!enabled || released || masterVolume <= 0.001f) return
        ensureThreadStarted()
        synchronized(foleyLock) {
            if (activeFoley.size > 10) activeFoley.clear()
            activeFoley.add(
                makeFoley(
                    delayMs = 0,
                    durationMs = 50,
                    freq1Hz = 890f,
                    freq2Hz = 1480f,
                    decayRate = 64f,
                    amp = 0.20f,
                    pan = 0f,
                    noiseMix = 0.14f
                )
            )
        }
        wakeWorkerIfNeeded(force = false)
    }

    fun release() {
        val threadToStop: Thread?
        synchronized(this) {
            released = true
            enabled = false
            strokeActive = false
            targetGain = 0f
            threadToStop = audioThread
            audioThread = null
        }
        wakeWorkerIfNeeded(force = true)
        threadToStop?.interrupt()
    }

    private fun makeFoley(
        delayMs: Int,
        durationMs: Int,
        freq1Hz: Float,
        freq2Hz: Float,
        decayRate: Float,
        amp: Float,
        pan: Float,
        noiseMix: Float
    ): FoleyBurst {
        val angle = ((pan + 1f) * 0.25f * PI).toFloat()
        return FoleyBurst(
            delaySamples = (delayMs * SAMPLE_RATE) / 1000,
            durationSamples = (durationMs * SAMPLE_RATE) / 1000,
            phaseStep1 = (TWO_PI * freq1Hz / SAMPLE_RATE).toFloat(),
            phaseStep2 = (TWO_PI * freq2Hz / SAMPLE_RATE).toFloat(),
            decayMult = exp((-decayRate / SAMPLE_RATE).toDouble()).toFloat(),
            env = amp,
            panL = cos(angle),
            panR = sin(angle),
            noiseMix = noiseMix
        )
    }

    private fun computePan(screenX: Float, viewportWidth: Float): Float {
        if (viewportWidth <= 1f) return 0f
        return (((screenX / viewportWidth) * 2f - 1f).coerceIn(-1f, 1f)) * 0.82f
    }

    private fun ensureThreadStarted() {
        if (audioThread != null || released) return
        synchronized(this) {
            if (audioThread != null || released) return
            val t = Thread({ runAudioLoop() }, "PubWall-StudioAudio").apply {
                isDaemon = true
                // Yield to Compose UI & RenderThread so canvas drawing stays locked at 60-120fps
                priority = Thread.NORM_PRIORITY - 1
            }
            audioThread = t
            t.start()
        }
    }

    private fun wakeWorkerIfNeeded(force: Boolean) {
        if (!force && workerAwake) return
        synchronized(wakeLock) {
            wakeLock.notifyAll()
        }
    }

    private fun runAudioLoop() {
        var track: AudioTrack? = null
        val bank = BakedNoiseBank()
        val pcmBuffer = ShortArray(BLOCK_FRAMES * 2)

        // Chamberlin 2-pole SVF states (inlined primitives for zero allocations)
        var lowL = 0f
        var bandL = 0f
        var lowR = 0f
        var bandR = 0f
        var bodyLow = 0f

        var tableIdx = 0
        var gritIdx = 1731
        var currentGain = 0f
        var currentCutoff = 1800f
        var currentPan = 0f
        var flutterPhase = 0f
        var gritEnv = 0f
        var silentBlocks = 0
        var trackPlaying = false

        try {
            while (!released) {
                val hasFoley = synchronized(foleyLock) { activeFoley.isNotEmpty() }
                val shouldRun = enabled && (strokeActive || currentGain > 0.001f || hasFoley)

                if (!shouldRun) {
                    if (trackPlaying) {
                        silentBlocks++
                        if (silentBlocks >= 4) {
                            try {
                                track?.pause()
                                track?.flush()
                            } catch (_: Exception) {
                            }
                            trackPlaying = false
                            lowL = 0f
                            bandL = 0f
                            lowR = 0f
                            bandR = 0f
                            bodyLow = 0f
                        }
                    }
                    if (!trackPlaying) {
                        workerAwake = false
                        synchronized(wakeLock) {
                            if (!released && !(enabled && (strokeActive || synchronized(foleyLock) { activeFoley.isNotEmpty() }))) {
                                try {
                                    wakeLock.wait(250L)
                                } catch (_: InterruptedException) {
                                }
                            }
                        }
                        workerAwake = true
                        continue
                    }
                } else {
                    workerAwake = true
                    silentBlocks = 0
                    if (track == null) {
                        track = createAudioTrack()
                        if (track == null) {
                            workerAwake = false
                            synchronized(wakeLock) {
                                try {
                                    wakeLock.wait(1000L)
                                } catch (_: InterruptedException) {
                                }
                            }
                            continue
                        }
                    }
                    if (!trackPlaying) {
                        try {
                            track.play()
                            trackPlaying = true
                        } catch (_: Exception) {
                            try {
                                track.release()
                            } catch (_: Exception) {
                            }
                            track = null
                            trackPlaying = false
                            workerAwake = false
                            synchronized(wakeLock) {
                                try {
                                    wakeLock.wait(500L)
                                } catch (_: InterruptedException) {
                                }
                            }
                            continue
                        }
                    }
                }

                val profile = profileFor(activeTool)
                var desiredGain = if (enabled && strokeActive) targetGain else 0f
                if (enabled && strokeActive && !profile.sustainOnHold) {
                    if (SystemClock.uptimeMillis() - lastMoveUptimeMs > 85L) {
                        desiredGain = 0f
                    }
                }
                val desiredCutoff = targetCutoffHz.coerceIn(180f, 6200f)
                val desiredPan = targetPan.coerceIn(-0.85f, 0.85f)
                val vol = if (enabled) masterVolume else 0f
                val speedNorm = targetSpeedNorm
                val whiteMix = profile.whiteMix
                val pinkMix = 1f - whiteMix
                val qInv = (1f / profile.qFactor).coerceIn(0.22f, 1.35f)
                val isLowPass = profile.isLowPass
                val bodyGain = profile.bodyGain
                val gritThreshold = 1f - profile.gritRate * (0.4f + speedNorm * 0.9f)
                val flutterStepCtrl = (TWO_PI * profile.flutterHz * CTRL_STEP / SAMPLE_RATE).toFloat()

                val blockFoley: List<FoleyBurst> = synchronized(foleyLock) {
                    if (activeFoley.isEmpty()) emptyList() else ArrayList(activeFoley)
                }

                // Process in 32-sample control sub-blocks: trig math runs 32x less often!
                var frame = 0
                while (frame < BLOCK_FRAMES) {
                    val gainAlpha = if (desiredGain > currentGain) 0.22f else 0.10f
                    currentGain += (desiredGain - currentGain) * gainAlpha
                    currentCutoff += (desiredCutoff - currentCutoff) * 0.16f
                    currentPan += (desiredPan - currentPan) * 0.14f

                    flutterPhase += flutterStepCtrl
                    if (flutterPhase > TWO_PI_F) flutterPhase -= TWO_PI_F
                    val flutter = 1f + fastSin(flutterPhase) * profile.flutterDepth

                    val effHz = (currentCutoff * flutter).coerceIn(160f, 6400f)
                    val f = (2.0 * sin(PI * effHz / SAMPLE_RATE)).toFloat().coerceIn(0.03f, 1.15f)
                    val panAngle = ((currentPan + 1f) * 0.25f * PI).toFloat()
                    val panL = cos(panAngle)
                    val panR = sin(panAngle)
                    val env = currentGain * vol

                    val subEnd = minOf(BLOCK_FRAMES, frame + CTRL_STEP)
                    if (env > 0.00025f) {
                        for (s in frame until subEnd) {
                            val idx = tableIdx
                            tableIdx = if (idx + 1 >= TABLE_LEN) 0 else idx + 1

                            val rawL = bank.pinkL[idx] * pinkMix + bank.whiteL[idx] * whiteMix
                            val rawR = bank.pinkR[idx] * pinkMix + bank.whiteR[idx] * whiteMix

                            lowL += f * bandL
                            val highL = rawL - lowL - qInv * bandL
                            bandL += f * highL
                            if (bandL > 2.2f) bandL = 2.2f else if (bandL < -2.2f) bandL = -2.2f

                            lowR += f * bandR
                            val highR = rawR - lowR - qInv * bandR
                            bandR += f * highR
                            if (bandR > 2.2f) bandR = 2.2f else if (bandR < -2.2f) bandR = -2.2f

                            var texL = if (isLowPass) lowL else bandL
                            var texR = if (isLowPass) lowR else bandR

                            if (bodyGain > 0f) {
                                bodyLow += 0.14f * ((rawL + rawR) * 0.5f - bodyLow)
                                val b = bodyLow * bodyGain
                                texL += b
                                texR += b
                            }

                            if (profile.gritRate > 0f) {
                                gritIdx = if (gritIdx + 7 >= TABLE_LEN) 0 else gritIdx + 7
                                val r = abs(bank.whiteL[gritIdx])
                                if (r > gritThreshold) {
                                    gritEnv = 0.55f
                                }
                                if (gritEnv > 0.004f) {
                                    val c = bank.whiteR[gritIdx] * gritEnv * 0.42f
                                    texL += c
                                    texR += c * 0.85f
                                    gritEnv *= 0.84f
                                }
                            }

                            var left = (texL * panL + texR * panL * 0.16f) * env
                            var right = (texR * panR + texL * panR * 0.16f) * env

                            if (blockFoley.isNotEmpty()) {
                                for (k in blockFoley.indices) {
                                    val fb = blockFoley[k]
                                    if (fb.delaySamples > 0) {
                                        fb.delaySamples--
                                        continue
                                    }
                                    if (fb.ageSamples >= fb.durationSamples) continue
                                    val tone = fastSin(fb.phase1) * 0.65f + fastSin(fb.phase2) * 0.35f
                                    fb.phase1 += fb.phaseStep1
                                    if (fb.phase1 > TWO_PI_F) fb.phase1 -= TWO_PI_F
                                    fb.phase2 += fb.phaseStep2
                                    if (fb.phase2 > TWO_PI_F) fb.phase2 -= TWO_PI_F
                                    val sample = (tone * (1f - fb.noiseMix) + bank.whiteL[idx] * fb.noiseMix) * fb.env * vol
                                    fb.env *= fb.decayMult
                                    fb.ageSamples++
                                    left += sample * fb.panL
                                    right += sample * fb.panR
                                }
                            }

                            // Fast branchless rational soft-clipper (zero tanh overhead)
                            val outL = left / (1f + abs(left) * 0.65f)
                            val outR = right / (1f + abs(right) * 0.65f)
                            pcmBuffer[s * 2] = (outL * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                            pcmBuffer[s * 2 + 1] = (outR * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                        }
                    } else if (blockFoley.isNotEmpty() && vol > 0.001f) {
                        for (s in frame until subEnd) {
                            val idx = tableIdx
                            tableIdx = if (idx + 1 >= TABLE_LEN) 0 else idx + 1
                            var left = 0f
                            var right = 0f
                            for (k in blockFoley.indices) {
                                val fb = blockFoley[k]
                                if (fb.delaySamples > 0) {
                                    fb.delaySamples--
                                    continue
                                }
                                if (fb.ageSamples >= fb.durationSamples) continue
                                val tone = fastSin(fb.phase1) * 0.65f + fastSin(fb.phase2) * 0.35f
                                fb.phase1 += fb.phaseStep1
                                if (fb.phase1 > TWO_PI_F) fb.phase1 -= TWO_PI_F
                                fb.phase2 += fb.phaseStep2
                                if (fb.phase2 > TWO_PI_F) fb.phase2 -= TWO_PI_F
                                val sample = (tone * (1f - fb.noiseMix) + bank.whiteL[idx] * fb.noiseMix) * fb.env * vol
                                fb.env *= fb.decayMult
                                fb.ageSamples++
                                left += sample * fb.panL
                                right += sample * fb.panR
                            }
                            val outL = left / (1f + abs(left) * 0.65f)
                            val outR = right / (1f + abs(right) * 0.65f)
                            pcmBuffer[s * 2] = (outL * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                            pcmBuffer[s * 2 + 1] = (outR * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                        }
                    } else {
                        if (blockFoley.isNotEmpty()) {
                            val stepSamples = subEnd - frame
                            for (k in blockFoley.indices) {
                                val fb = blockFoley[k]
                                val remainingDelay = fb.delaySamples
                                if (remainingDelay >= stepSamples) {
                                    fb.delaySamples = remainingDelay - stepSamples
                                } else {
                                    fb.delaySamples = 0
                                    val activeStep = stepSamples - remainingDelay
                                    fb.ageSamples = minOf(fb.durationSamples, fb.ageSamples + activeStep)
                                }
                            }
                        }
                        for (s in frame until subEnd) {
                            pcmBuffer[s * 2] = 0
                            pcmBuffer[s * 2 + 1] = 0
                        }
                    }
                    frame = subEnd
                }

                if (blockFoley.isNotEmpty()) {
                    synchronized(foleyLock) {
                        activeFoley.removeAll { it.ageSamples >= it.durationSamples }
                    }
                }

                try {
                    track?.write(pcmBuffer, 0, pcmBuffer.size)
                } catch (_: Exception) {
                    try {
                        track?.release()
                    } catch (_: Exception) {
                    }
                    track = null
                    trackPlaying = false
                }
            }
        } finally {
            workerAwake = false
            try {
                track?.pause()
                track?.flush()
                track?.release()
            } catch (_: Exception) {
            }
        }
    }

    /** Ultra-fast parabolic sine approximation on [0, 2π] (accurate to <0.1%, zero libm calls). */
    private fun fastSin(rad: Float): Float {
        val x = if (rad > PI_F) rad - TWO_PI_F else rad
        val y = B_SIN * x + C_SIN * x * abs(x)
        return 0.225f * (y * abs(y) - y) + y
    }

    private fun createAudioTrack(): AudioTrack? {
        return try {
            val minBufBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(BLOCK_FRAMES * 4)
            val bufferBytes = maxOf(minBufBytes, BLOCK_FRAMES * 4 * 2)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build()
            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (track.state == AudioTrack.STATE_INITIALIZED) track else {
                track.release()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun profileFor(tool: DrawingTool): ToolAcousticProfile = when (tool) {
        DrawingTool.STONE_SCRATCH -> ToolAcousticProfile(
            whiteMix = 0.68f,
            baseFreqHz = 2400f,
            speedFreqHz = 1650f,
            qFactor = 2.3f,
            isLowPass = false,
            baseGain = 0.08f,
            speedGain = 0.34f,
            gritRate = 0.012f,
            flutterHz = 24f,
            flutterDepth = 0.14f,
            sustainOnHold = false,
            bodyGain = 0.12f
        )
        DrawingTool.GRAPHITE_PENCIL -> ToolAcousticProfile(
            whiteMix = 0.42f,
            baseFreqHz = 1480f,
            speedFreqHz = 1520f,
            qFactor = 1.85f,
            isLowPass = false,
            baseGain = 0.07f,
            speedGain = 0.30f,
            gritRate = 0.0025f,
            flutterHz = 18f,
            flutterDepth = 0.12f,
            sustainOnHold = false,
            bodyGain = 0.14f
        )
        DrawingTool.VINE_CHARCOAL -> ToolAcousticProfile(
            whiteMix = 0.24f,
            baseFreqHz = 490f,
            speedFreqHz = 720f,
            qFactor = 1.2f,
            isLowPass = false,
            baseGain = 0.10f,
            speedGain = 0.38f,
            gritRate = 0.004f,
            flutterHz = 14f,
            flutterDepth = 0.18f,
            sustainOnHold = false,
            bodyGain = 0.26f
        )
        DrawingTool.FELT_MARKER -> ToolAcousticProfile(
            whiteMix = 0.34f,
            baseFreqHz = 780f,
            speedFreqHz = 920f,
            qFactor = 2.6f,
            isLowPass = false,
            baseGain = 0.06f,
            speedGain = 0.28f,
            gritRate = 0f,
            flutterHz = 11f,
            flutterDepth = 0.09f,
            sustainOnHold = false,
            bodyGain = 0.12f
        )
        DrawingTool.SUMI_BRUSH -> ToolAcousticProfile(
            whiteMix = 0.28f,
            baseFreqHz = 560f,
            speedFreqHz = 780f,
            qFactor = 1.15f,
            isLowPass = true,
            baseGain = 0.08f,
            speedGain = 0.32f,
            gritRate = 0f,
            flutterHz = 9f,
            flutterDepth = 0.10f,
            sustainOnHold = false,
            bodyGain = 0.18f
        )
        DrawingTool.GOUACHE_PAINT -> ToolAcousticProfile(
            whiteMix = 0.18f,
            baseFreqHz = 360f,
            speedFreqHz = 560f,
            qFactor = 1.05f,
            isLowPass = true,
            baseGain = 0.10f,
            speedGain = 0.34f,
            gritRate = 0f,
            flutterHz = 7.5f,
            flutterDepth = 0.11f,
            sustainOnHold = false,
            bodyGain = 0.24f
        )
        DrawingTool.TECHNICAL_PEN -> ToolAcousticProfile(
            whiteMix = 0.62f,
            baseFreqHz = 2650f,
            speedFreqHz = 1100f,
            qFactor = 2.4f,
            isLowPass = false,
            baseGain = 0.07f,
            speedGain = 0.20f,
            gritRate = 0.001f,
            flutterHz = 14f,
            flutterDepth = 0.04f,
            sustainOnHold = false,
            bodyGain = 0.06f
        )
        DrawingTool.BLUEPRINT_CHALK -> ToolAcousticProfile(
            whiteMix = 0.44f,
            baseFreqHz = 1450f,
            speedFreqHz = 820f,
            qFactor = 1.35f,
            isLowPass = false,
            baseGain = 0.10f,
            speedGain = 0.27f,
            gritRate = 0.004f,
            flutterHz = 12f,
            flutterDepth = 0.09f,
            sustainOnHold = false,
            bodyGain = 0.14f
        )
        DrawingTool.SPRAY_FINE -> ToolAcousticProfile(
            whiteMix = 0.86f,
            baseFreqHz = 3400f,
            speedFreqHz = 1650f,
            qFactor = 1.35f,
            isLowPass = false,
            baseGain = 0.22f,
            speedGain = 0.14f,
            gritRate = 0.002f,
            flutterHz = 28f,
            flutterDepth = 0.06f,
            sustainOnHold = true,
            bodyGain = 0.08f
        )
        DrawingTool.SPRAY_MIST -> ToolAcousticProfile(
            whiteMix = 0.72f,
            baseFreqHz = 2150f,
            speedFreqHz = 1350f,
            qFactor = 0.95f,
            isLowPass = false,
            baseGain = 0.24f,
            speedGain = 0.12f,
            gritRate = 0f,
            flutterHz = 18f,
            flutterDepth = 0.07f,
            sustainOnHold = true,
            bodyGain = 0.12f
        )
        DrawingTool.SPRAY_FAT -> ToolAcousticProfile(
            whiteMix = 0.78f,
            baseFreqHz = 1520f,
            speedFreqHz = 1550f,
            qFactor = 0.88f,
            isLowPass = false,
            baseGain = 0.30f,
            speedGain = 0.16f,
            gritRate = 0.006f,
            flutterHz = 22f,
            flutterDepth = 0.09f,
            sustainOnHold = true,
            bodyGain = 0.24f
        )
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val TABLE_LEN = 32_768 // ~2.05s seamless stereo noise loop
        private const val BLOCK_FRAMES = 512 // ~32ms ultra-low-overhead frames
        private const val CTRL_STEP = 32 // 2ms control-rate smoothing
        private const val TWO_PI = 2.0 * PI
        private const val PI_F = PI.toFloat()
        private const val TWO_PI_F = (2.0 * PI).toFloat()
        private const val B_SIN = (4.0 / PI).toFloat()
        private const val C_SIN = (-4.0 / (PI * PI)).toFloat()
    }
}
