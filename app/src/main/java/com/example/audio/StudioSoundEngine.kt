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
import kotlin.math.tanh

/**
 * Procedural zero-asset Stereo ASMR Studio Sound Engine for PubWall Android.
 *
 * Synthesizes velocity-sensitive, binaurally panned surface textures for all 9 mediums
 * (limestone scratch, graphite tooth, velvety charcoal, felt marker, wet sumi bristle,
 * buttery gouache, and 3 pressurized spray cans with hold-to-spray sustain), plus tactile
 * foley bursts (metallic spray-can ball rattle, cardstock stencil tap, and wooden studio tick).
 *
 * Battery-conscious: the lightweight PCM synthesis thread sleeps and pauses its AudioTrack
 * whenever muted or idle, requiring zero Android permissions or bundled audio assets.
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
        val gritChance: Float,
        val flutterHz: Float,
        val flutterDepth: Float,
        val widthBoost: Float,
        val sustainOnHold: Boolean,
        val bodyFreqHz: Float = 0f,
        val bodyGain: Float = 0f
    )

    private class FoleyBurst(
        val type: Int, // 0 = can rattle partial, 1 = stencil tap, 2 = studio tick
        var delaySamples: Int,
        var ageSamples: Int = 0,
        val durationSamples: Int,
        val freq1Hz: Float,
        val freq2Hz: Float,
        val decayRate: Float,
        val amp: Float,
        val pan: Float,
        val noiseMix: Float
    )

    private class PinkNoiseState(seed: Long) {
        private var rng: Long = if (seed == 0L) 0x5DEECE66DL else seed
        private var b0 = 0f
        private var b1 = 0f
        private var b2 = 0f
        private var b3 = 0f
        private var b4 = 0f
        private var b5 = 0f
        private var b6 = 0f

        fun nextWhite(): Float {
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val bits = ((rng ushr 40).toInt() and 0xFFFFFF)
            return (bits / 8388608f) - 1f
        }

        fun nextPink(): Float {
            val white = nextWhite()
            b0 = 0.99886f * b0 + white * 0.0555179f
            b1 = 0.99332f * b1 + white * 0.0750759f
            b2 = 0.96900f * b2 + white * 0.1538520f
            b3 = 0.86650f * b3 + white * 0.3104856f
            b4 = 0.55000f * b4 + white * 0.5329522f
            b5 = -0.7616f * b5 - white * 0.0168980f
            val out = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362f) * 0.145f
            b6 = white * 0.115926f
            return out
        }
    }

    // Chamberlin 2-pole state-variable filter (stable, cheap per-sample cutoff modulation)
    private class StateVariableFilter {
        private var low = 0f
        private var band = 0f

        fun process(input: Float, f: Float, qInv: Float, lowPass: Boolean): Float {
            low += f * band
            val high = input - low - qInv * band
            band += f * high
            // Gentle soft clamp to keep filter unconditionally stable under rapid sweeps
            if (band > 2.5f) band = 2.5f else if (band < -2.5f) band = -2.5f
            if (low > 2.5f) low = 2.5f else if (low < -2.5f) low = -2.5f
            return if (lowPass) low else band
        }

        fun reset() {
            low = 0f
            band = 0f
        }
    }

    @Volatile private var enabled: Boolean = false
    @Volatile private var masterVolume: Float = 0.65f
    @Volatile private var released: Boolean = false

    @Volatile private var strokeActive: Boolean = false
    @Volatile private var activeTool: DrawingTool = DrawingTool.GRAPHITE_PENCIL
    @Volatile private var targetGain: Float = 0f
    @Volatile private var targetCutoffHz: Float = 1800f
    @Volatile private var targetPan: Float = 0f
    @Volatile private var targetSpeedNorm: Float = 0f
    @Volatile private var lastMoveUptimeMs: Long = 0L

    // Pointer tracking on UI thread
    private var lastScreenX: Float = 0f
    private var lastScreenY: Float = 0f
    private var lastEventTimeMs: Long = 0L
    private var smoothedSpeed: Float = 0f

    private val wakeLock = Object()
    private val foleyLock = Object()
    private val activeFoley = ArrayList<FoleyBurst>(8)

    private var audioThread: Thread? = null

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
            wakeWorker()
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
        wakeWorker()
    }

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
        val dtMs = (now - lastEventTimeMs).coerceIn(4L, 120L).toFloat()
        val distPx = hypot((screenX - lastScreenX).toDouble(), (screenY - lastScreenY).toDouble()).toFloat()
        lastScreenX = screenX
        lastScreenY = screenY
        lastEventTimeMs = now
        lastMoveUptimeMs = now
        activeTool = tool

        // Normalize px/ms velocity into 0..1 musical curve
        val instantSpeed = (distPx / dtMs) / 2.2f
        val clampedInstant = instantSpeed.coerceIn(0f, 1.15f)
        smoothedSpeed = smoothedSpeed * 0.62f + clampedInstant * 0.38f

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
        } else if (distPx < 0.35f) {
            profile.baseGain * 0.25f
        } else {
            profile.baseGain + profile.speedGain * effectiveSpeed
        }
        wakeWorker()
    }

    fun endStroke() {
        strokeActive = false
        targetGain = 0f
        targetSpeedNorm = 0f
        smoothedSpeed = 0f
    }

    /**
     * Plays a realistic 3-clink metallic mixing-ball rattle inside a hollow spray can.
     */
    fun playCanRattle() {
        if (!enabled || released) return
        ensureThreadStarted()
        val offsetsMs = intArrayOf(0, 68, 138)
        val freqs = floatArrayOf(1880f, 2140f, 1760f)
        val pans = floatArrayOf(-0.22f, 0.26f, -0.06f)
        val amps = floatArrayOf(0.24f, 0.28f, 0.20f)
        synchronized(foleyLock) {
            if (activeFoley.size > 12) activeFoley.clear()
            for (i in offsetsMs.indices) {
                activeFoley.add(
                    FoleyBurst(
                        type = 0,
                        delaySamples = (offsetsMs[i] * SAMPLE_RATE) / 1000,
                        durationSamples = (115 * SAMPLE_RATE) / 1000,
                        freq1Hz = freqs[i],
                        freq2Hz = freqs[i] * 1.67f,
                        decayRate = 28f,
                        amp = amps[i],
                        pan = pans[i],
                        noiseMix = 0.22f
                    )
                )
            }
        }
        wakeWorker()
    }

    /**
     * Plays a crisp matte cardstock placement tap when equipping or placing a stencil.
     */
    fun playStencilTap() {
        if (!enabled || released) return
        ensureThreadStarted()
        synchronized(foleyLock) {
            if (activeFoley.size > 12) activeFoley.clear()
            activeFoley.add(
                FoleyBurst(
                    type = 1,
                    delaySamples = 0,
                    durationSamples = (95 * SAMPLE_RATE) / 1000,
                    freq1Hz = 215f,
                    freq2Hz = 460f,
                    decayRate = 34f,
                    amp = 0.30f,
                    pan = 0f,
                    noiseMix = 0.35f
                )
            )
        }
        wakeWorker()
    }

    /**
     * Plays a gentle wooden-atelier click when enabling Studio Sound or selecting Atelier mediums.
     */
    fun playStudioTick() {
        if (!enabled || released) return
        ensureThreadStarted()
        synchronized(foleyLock) {
            if (activeFoley.size > 12) activeFoley.clear()
            activeFoley.add(
                FoleyBurst(
                    type = 2,
                    delaySamples = 0,
                    durationSamples = (55 * SAMPLE_RATE) / 1000,
                    freq1Hz = 890f,
                    freq2Hz = 1480f,
                    decayRate = 62f,
                    amp = 0.20f,
                    pan = 0f,
                    noiseMix = 0.14f
                )
            )
        }
        wakeWorker()
    }

    fun release() {
        released = true
        enabled = false
        strokeActive = false
        targetGain = 0f
        wakeWorker()
        audioThread?.interrupt()
        audioThread = null
    }

    private fun computePan(screenX: Float, viewportWidth: Float): Float {
        if (viewportWidth <= 1f) return 0f
        val norm = ((screenX / viewportWidth) * 2f - 1f).coerceIn(-1f, 1f)
        return norm * 0.82f
    }

    private fun ensureThreadStarted() {
        if (audioThread != null || released) return
        synchronized(this) {
            if (audioThread != null || released) return
            val t = Thread({ runAudioLoop() }, "PubWall-StudioAudio").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY + 1
            }
            audioThread = t
            t.start()
        }
    }

    private fun wakeWorker() {
        synchronized(wakeLock) {
            wakeLock.notifyAll()
        }
    }

    private fun runAudioLoop() {
        var track: AudioTrack? = null
        val pcmBuffer = ShortArray(BLOCK_FRAMES * 2)

        // Stereo decorrelated noise generators & filters
        val noiseL = PinkNoiseState(0x1F2E3D4C5B6A7988L)
        val noiseR = PinkNoiseState(0x7A8B9CADBECFD1E2L)
        val gritRng = PinkNoiseState(0x3141592653589793L)
        val filterL = StateVariableFilter()
        val filterR = StateVariableFilter()
        val bodyFilter = StateVariableFilter()

        // 7.5ms right-channel Haas micro-delay ring buffer for intimate binaural ASMR width
        val haasDelaySamples = 180
        val haasRing = FloatArray(haasDelaySamples)
        var haasIdx = 0

        // Smoothed parameter state (click-free sample-accurate ramps)
        var currentGain = 0f
        var currentCutoff = 1800f
        var currentPan = 0f
        var flutterPhase = 0.0
        var gritEnv = 0f
        var silentBlocks = 0
        var trackPlaying = false

        try {
            while (!released) {
                val hasFoley = synchronized(foleyLock) { activeFoley.isNotEmpty() }
                val shouldRun = enabled && (strokeActive || currentGain > 0.0008f || hasFoley)

                if (!shouldRun) {
                    if (trackPlaying) {
                        silentBlocks++
                        if (silentBlocks >= 6) {
                            try {
                                track?.pause()
                                track?.flush()
                            } catch (_: Exception) {
                            }
                            trackPlaying = false
                            filterL.reset()
                            filterR.reset()
                            bodyFilter.reset()
                            haasRing.fill(0f)
                        }
                    }
                    if (!trackPlaying) {
                        synchronized(wakeLock) {
                            if (!released && !(enabled && (strokeActive || synchronized(foleyLock) { activeFoley.isNotEmpty() }))) {
                                try {
                                    wakeLock.wait(250L)
                                } catch (_: InterruptedException) {
                                    // Exit cleanly if released
                                }
                            }
                        }
                        continue
                    }
                } else {
                    silentBlocks = 0
                    if (track == null) {
                        track = createAudioTrack()
                        if (track == null) {
                            // Device cannot open AudioTrack — sleep gently and avoid spinning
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
                            continue
                        }
                    }
                }

                // Idle watchdog for non-spray tools: fade smoothly when pointer rests still
                val toolSnapshot = activeTool
                val profile = profileFor(toolSnapshot)
                var desiredGain = if (enabled && strokeActive) targetGain else 0f
                if (enabled && strokeActive && !profile.sustainOnHold) {
                    val idleMs = SystemClock.uptimeMillis() - lastMoveUptimeMs
                    if (idleMs > 75L) {
                        desiredGain = 0f
                    }
                }
                val desiredCutoff = targetCutoffHz.coerceIn(180f, 7400f)
                val desiredPan = targetPan.coerceIn(-0.85f, 0.85f)
                val vol = if (enabled) masterVolume else 0f
                val speedNorm = targetSpeedNorm

                // Snapshot active foley bursts without holding lock in inner sample loop
                val blockFoley: List<FoleyBurst> = synchronized(foleyLock) {
                    if (activeFoley.isEmpty()) emptyList() else ArrayList(activeFoley)
                }

                val flutterStep = (2.0 * PI * profile.flutterHz) / SAMPLE_RATE
                val qInv = (1f / profile.qFactor).coerceIn(0.18f, 1.4f)
                val bodyF = if (profile.bodyFreqHz > 0f) {
                    (2f * sin(PI * profile.bodyFreqHz / SAMPLE_RATE)).toFloat().coerceIn(0.01f, 0.85f)
                } else 0f

                for (frame in 0 until BLOCK_FRAMES) {
                    // Exponential parameter smoothing (fast attack, silky ASMR release)
                    val gainAlpha = if (desiredGain > currentGain) 0.0042f else 0.0018f
                    currentGain += (desiredGain - currentGain) * gainAlpha
                    currentCutoff += (desiredCutoff - currentCutoff) * 0.0028f
                    currentPan += (desiredPan - currentPan) * 0.0022f

                    var left = 0f
                    var right = 0f

                    if (currentGain > 0.00025f) {
                        // Organic paper-tooth / bristle / valve flutter LFO
                        flutterPhase += flutterStep
                        if (flutterPhase > TWO_PI) flutterPhase -= TWO_PI
                        val flutter = 1f + sin(flutterPhase).toFloat() * profile.flutterDepth

                        // Decorrelated stereo pink + white noise beds
                        val rawL = noiseL.nextPink() * (1f - profile.whiteMix) + noiseL.nextWhite() * profile.whiteMix
                        val rawR = noiseR.nextPink() * (1f - profile.whiteMix) + noiseR.nextWhite() * profile.whiteMix

                        val f = (2.0 * sin(PI * (currentCutoff * flutter).coerceIn(160f, 8200f) / SAMPLE_RATE))
                            .toFloat()
                            .coerceIn(0.02f, 1.18f)

                        var texL = filterL.process(rawL, f, qInv, profile.isLowPass)
                        var texR = filterR.process(rawR, f, qInv, profile.isLowPass)

                        // Optional warm low-mid body (fat cap can whoosh, velvety charcoal, stone scrape)
                        if (profile.bodyGain > 0f) {
                            val bodySample = bodyFilter.process((rawL + rawR) * 0.5f, bodyF, 0.72f, true) * profile.bodyGain
                            texL += bodySample
                            texR += bodySample
                        }

                        // Subtle mineral grit / spatter micro-transients (Stone Scratch & Fat Cap Spray)
                        if (profile.gritChance > 0f) {
                            val prob = profile.gritChance * (0.35f + speedNorm * 0.9f)
                            if (abs(gritRng.nextWhite()) < prob) {
                                gritEnv = (0.35f + abs(gritRng.nextWhite()) * 0.65f)
                            }
                            if (gritEnv > 0.001f) {
                                val click = gritRng.nextWhite() * gritEnv * 0.42f
                                texL += click
                                texR += click * 0.85f
                                gritEnv *= 0.86f
                            }
                        }

                        // Binaural Haas micro-delay on right channel for close-mic studio space
                        val delayedR = haasRing[haasIdx]
                        haasRing[haasIdx] = texR
                        haasIdx = (haasIdx + 1) % haasDelaySamples
                        val wideR = texR * (1f - profile.widthBoost * 0.42f) + delayedR * (profile.widthBoost * 0.42f)

                        // Constant-power stereo panning tracking pointer X across viewport
                        val panAngle = ((currentPan + 1f) * 0.25f * PI).toFloat()
                        val panL = cos(panAngle)
                        val panR = sin(panAngle)

                        // Gentle cross-bleed keeps both ears natural on headphones even at hard pan
                        val env = currentGain * vol
                        left += (texL * panL + wideR * panL * 0.16f) * env
                        right += (wideR * panR + texL * panR * 0.16f) * env
                    }

                    // Additive stereo foley bursts (can rattle, stencil tap, studio click)
                    if (blockFoley.isNotEmpty() && vol > 0.001f) {
                        for (b in blockFoley) {
                            if (b.delaySamples > 0) {
                                b.delaySamples--
                                continue
                            }
                            if (b.ageSamples >= b.durationSamples) continue
                            val t = b.ageSamples.toFloat() / SAMPLE_RATE
                            val env = exp(-t * b.decayRate) * b.amp * vol
                            val tone = (
                                sin(TWO_PI * b.freq1Hz * t).toFloat() * 0.65f +
                                    sin(TWO_PI * b.freq2Hz * t).toFloat() * 0.35f
                                )
                            val noise = gritRng.nextWhite() * b.noiseMix
                            val sample = (tone * (1f - b.noiseMix) + noise) * env
                            val angle = ((b.pan + 1f) * 0.25f * PI).toFloat()
                            left += sample * cos(angle)
                            right += sample * sin(angle)
                            b.ageSamples++
                        }
                    }

                    // Soft studio limiter to guarantee crisp, distortion-free headroom
                    val outL = tanh(left.toDouble() * 1.15).toFloat()
                    val outR = tanh(right.toDouble() * 1.15).toFloat()
                    pcmBuffer[frame * 2] = (outL * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                    pcmBuffer[frame * 2 + 1] = (outR * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                }

                // Prune finished foley bursts
                if (blockFoley.isNotEmpty()) {
                    synchronized(foleyLock) {
                        activeFoley.removeAll { it.ageSamples >= it.durationSamples }
                    }
                }

                try {
                    track?.write(pcmBuffer, 0, pcmBuffer.size)
                } catch (_: Exception) {
                    // Recover gracefully if audio routing changed (e.g., Bluetooth headphones unplugged)
                    try {
                        track?.release()
                    } catch (_: Exception) {
                    }
                    track = null
                    trackPlaying = false
                }
            }
        } finally {
            try {
                track?.pause()
                track?.flush()
                track?.release()
            } catch (_: Exception) {
            }
        }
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
            baseFreqHz = 2500f,
            speedFreqHz = 1850f,
            qFactor = 2.4f,
            isLowPass = false,
            baseGain = 0.08f,
            speedGain = 0.34f,
            gritChance = 0.0085f,
            flutterHz = 26f,
            flutterDepth = 0.16f,
            widthBoost = 0.85f,
            sustainOnHold = false,
            bodyFreqHz = 620f,
            bodyGain = 0.12f
        )
        DrawingTool.GRAPHITE_PENCIL -> ToolAcousticProfile(
            whiteMix = 0.42f,
            baseFreqHz = 1480f,
            speedFreqHz = 1620f,
            qFactor = 1.9f,
            isLowPass = false,
            baseGain = 0.07f,
            speedGain = 0.30f,
            gritChance = 0.0018f,
            flutterHz = 19f,
            flutterDepth = 0.14f,
            widthBoost = 0.78f,
            sustainOnHold = false,
            bodyFreqHz = 440f,
            bodyGain = 0.14f
        )
        DrawingTool.VINE_CHARCOAL -> ToolAcousticProfile(
            whiteMix = 0.24f,
            baseFreqHz = 490f,
            speedFreqHz = 760f,
            qFactor = 1.25f,
            isLowPass = false,
            baseGain = 0.10f,
            speedGain = 0.38f,
            gritChance = 0.0032f,
            flutterHz = 14f,
            flutterDepth = 0.20f,
            widthBoost = 0.92f,
            sustainOnHold = false,
            bodyFreqHz = 260f,
            bodyGain = 0.26f
        )
        DrawingTool.FELT_MARKER -> ToolAcousticProfile(
            whiteMix = 0.34f,
            baseFreqHz = 780f,
            speedFreqHz = 960f,
            qFactor = 2.8f,
            isLowPass = false,
            baseGain = 0.06f,
            speedGain = 0.28f,
            gritChance = 0f,
            flutterHz = 11f,
            flutterDepth = 0.10f,
            widthBoost = 0.72f,
            sustainOnHold = false,
            bodyFreqHz = 380f,
            bodyGain = 0.12f
        )
        DrawingTool.SUMI_BRUSH -> ToolAcousticProfile(
            whiteMix = 0.28f,
            baseFreqHz = 560f,
            speedFreqHz = 820f,
            qFactor = 1.15f,
            isLowPass = true,
            baseGain = 0.08f,
            speedGain = 0.32f,
            gritChance = 0f,
            flutterHz = 9f,
            flutterDepth = 0.12f,
            widthBoost = 0.88f,
            sustainOnHold = false,
            bodyFreqHz = 240f,
            bodyGain = 0.18f
        )
        DrawingTool.GOUACHE_PAINT -> ToolAcousticProfile(
            whiteMix = 0.18f,
            baseFreqHz = 360f,
            speedFreqHz = 580f,
            qFactor = 1.05f,
            isLowPass = true,
            baseGain = 0.10f,
            speedGain = 0.34f,
            gritChance = 0f,
            flutterHz = 7.5f,
            flutterDepth = 0.13f,
            widthBoost = 0.90f,
            sustainOnHold = false,
            bodyFreqHz = 190f,
            bodyGain = 0.24f
        )
        DrawingTool.SPRAY_FINE -> ToolAcousticProfile(
            whiteMix = 0.86f,
            baseFreqHz = 3650f,
            speedFreqHz = 1950f,
            qFactor = 1.35f,
            isLowPass = false,
            baseGain = 0.22f,
            speedGain = 0.14f,
            gritChance = 0.0012f,
            flutterHz = 31f,
            flutterDepth = 0.07f,
            widthBoost = 0.94f,
            sustainOnHold = true,
            bodyFreqHz = 840f,
            bodyGain = 0.08f
        )
        DrawingTool.SPRAY_MIST -> ToolAcousticProfile(
            whiteMix = 0.72f,
            baseFreqHz = 2150f,
            speedFreqHz = 1450f,
            qFactor = 0.95f,
            isLowPass = false,
            baseGain = 0.24f,
            speedGain = 0.12f,
            gritChance = 0f,
            flutterHz = 18f,
            flutterDepth = 0.08f,
            widthBoost = 1.0f,
            sustainOnHold = true,
            bodyFreqHz = 520f,
            bodyGain = 0.12f
        )
        DrawingTool.SPRAY_FAT -> ToolAcousticProfile(
            whiteMix = 0.78f,
            baseFreqHz = 1520f,
            speedFreqHz = 1680f,
            qFactor = 0.88f,
            isLowPass = false,
            baseGain = 0.30f,
            speedGain = 0.16f,
            gritChance = 0.0042f,
            flutterHz = 24f,
            flutterDepth = 0.10f,
            widthBoost = 1.0f,
            sustainOnHold = true,
            bodyFreqHz = 300f,
            bodyGain = 0.24f
        )
    }

    companion object {
        private const val SAMPLE_RATE = 24_000
        private const val BLOCK_FRAMES = 320 // ~13.3ms ultra-responsive stereo frames
        private const val TWO_PI = 2.0 * PI
    }
}
