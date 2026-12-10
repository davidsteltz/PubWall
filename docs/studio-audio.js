/**
 * PubWall Tactile Stereo ASMR Audio Engine (Web Audio API)
 *
 * Zero external audio assets: synthesizes velocity-sensitive, binaurally widened,
 * stereo-panned surface textures for every PubWall medium in real time.
 *
 * - Spatial stereo panning tracks pointer X position across the viewport (-0.82..+0.82).
 * - Decorrelated stereo noise buffers + subtle Haas micro-delay create natural headphone width.
 * - Non-spray mediums respond strictly to movement velocity and fall silent when held still;
 *   Street Kit spray cans maintain pressurized aerosol hiss during hold-and-spray dwell.
 */

const MEDIUM_PROFILES = {
  stone_scratch: {
    filterType: "bandpass",
    baseFreq: 3100,
    velFreqBoost: 1500,
    q: 2.3,
    gain: 0.24,
    flutterHz: 34,
    flutterDepth: 0.22,
    gritClicks: true,
    isSpray: false,
    warmthFreq: 6800
  },
  graphite_pencil: {
    filterType: "bandpass",
    baseFreq: 1750,
    velFreqBoost: 1050,
    q: 1.65,
    gain: 0.22,
    flutterHz: 24,
    flutterDepth: 0.18,
    gritClicks: false,
    isSpray: false,
    warmthFreq: 5200
  },
  vine_charcoal: {
    filterType: "bandpass",
    baseFreq: 560,
    velFreqBoost: 480,
    q: 0.95,
    gain: 0.34,
    flutterHz: 16,
    flutterDepth: 0.24,
    gritClicks: false,
    isSpray: false,
    warmthFreq: 2600
  },
  felt_marker: {
    filterType: "bandpass",
    baseFreq: 860,
    velFreqBoost: 380,
    q: 2.1,
    gain: 0.2,
    flutterHz: 0,
    flutterDepth: 0,
    gritClicks: false,
    isSpray: false,
    warmthFreq: 2800
  },
  sumi_brush: {
    filterType: "bandpass",
    baseFreq: 1220,
    velFreqBoost: 680,
    q: 1.1,
    gain: 0.21,
    flutterHz: 11,
    flutterDepth: 0.1,
    gritClicks: false,
    isSpray: false,
    warmthFreq: 3800
  },
  gouache_paint: {
    filterType: "lowpass",
    baseFreq: 420,
    velFreqBoost: 290,
    q: 0.75,
    gain: 0.32,
    flutterHz: 9,
    flutterDepth: 0.08,
    gritClicks: false,
    isSpray: false,
    warmthFreq: 1400
  },
  spray_fine: {
    filterType: "bandpass",
    baseFreq: 4200,
    velFreqBoost: 900,
    q: 1.45,
    gain: 0.22,
    flutterHz: 0,
    flutterDepth: 0,
    gritClicks: false,
    isSpray: true,
    warmthFreq: 8200
  },
  spray_mist: {
    filterType: "bandpass",
    baseFreq: 2350,
    velFreqBoost: 650,
    q: 0.72,
    gain: 0.25,
    flutterHz: 0,
    flutterDepth: 0,
    gritClicks: false,
    isSpray: true,
    warmthFreq: 5600
  },
  spray_fat: {
    filterType: "bandpass",
    baseFreq: 1650,
    velFreqBoost: 1100,
    q: 0.55,
    gain: 0.32,
    flutterHz: 0,
    flutterDepth: 0,
    gritClicks: false,
    isSpray: true,
    warmthFreq: 5200
  }
};

export class StudioSoundEngine {
  constructor() {
    this.enabled = false;
    this.volume = 0.65;
    this.ctx = null;
    this.masterGain = null;
    this.noiseBuffer = null;
    this.activeVoice = null;
    this.currentToolId = "graphite_pencil";
    this.idleTimer = null;
    this.lastMoveMs = 0;
    this.lastGritMs = 0;
    this.lastScreenX = 0;
    this.lastScreenY = 0;
  }

  setEnabled(enabled) {
    this.enabled = Boolean(enabled);
    if (!this.enabled) {
      this.endStroke();
    } else {
      this._ensureContext();
    }
    this._syncMasterGain();
  }

  setVolume(vol) {
    const v = Number(vol);
    this.volume = Number.isFinite(v) ? Math.max(0.05, Math.min(1, v)) : 0.65;
    this._syncMasterGain();
  }

  _syncMasterGain() {
    if (!this.ctx || !this.masterGain) return;
    const now = this.ctx.currentTime;
    const target = this.enabled ? this.volume * 0.72 : 0;
    this.masterGain.gain.setTargetAtTime(target, now, 0.025);
  }

  _ensureContext() {
    if (typeof window === "undefined") return null;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return null;

    if (!this.ctx) {
      this.ctx = new AudioCtx();
      this.masterGain = this.ctx.createGain();
      this.masterGain.gain.value = this.enabled ? this.volume * 0.72 : 0;

      // Soft warm limiting & silky top-end rolloff for headphone comfort
      const warmth = this.ctx.createBiquadFilter();
      warmth.type = "lowpass";
      warmth.frequency.value = 9600;
      warmth.Q.value = 0.5;

      this.masterGain.connect(warmth);
      warmth.connect(this.ctx.destination);
      this.noiseBuffer = this._createDecorrelatedStereoNoise(this.ctx, 2.6);
    }

    if (this.ctx.state === "suspended") {
      this.ctx.resume().catch(() => {});
    }
    return this.ctx;
  }

  _createDecorrelatedStereoNoise(ctx, durationSec) {
    const sr = ctx.sampleRate;
    const length = Math.max(1024, Math.floor(sr * durationSec));
    const buffer = ctx.createBuffer(2, length, sr);

    // Pink-tinted textured noise, independent L & R seeds for lush binaural headphone width
    for (let ch = 0; ch < 2; ch++) {
      const data = buffer.getChannelData(ch);
      let b0 = 0, b1 = 0, b2 = 0, b3 = 0, b4 = 0, b5 = 0, b6 = 0;
      for (let i = 0; i < length; i++) {
        const white = Math.random() * 2 - 1;
        b0 = 0.99886 * b0 + white * 0.0555179;
        b1 = 0.99332 * b1 + white * 0.0750759;
        b2 = 0.96900 * b2 + white * 0.1538520;
        b3 = 0.86650 * b3 + white * 0.3104856;
        b4 = 0.55000 * b4 + white * 0.5329522;
        b5 = -0.7616 * b5 - white * 0.0168980;
        const pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.095;
        b6 = white * 0.115926;
        // Blend 58% pink + 42% crisp white for realistic mineral/paper surface texture
        data[i] = Math.max(-1, Math.min(1, pink * 0.62 + white * 0.32));
      }
      // Crossfade loop seam so looping is completely click-free
      const fadeSamples = Math.min(512, Math.floor(length * 0.05));
      for (let i = 0; i < fadeSamples; i++) {
        const t = i / fadeSamples;
        data[length - fadeSamples + i] = data[length - fadeSamples + i] * (1 - t) + data[i] * t;
      }
    }
    return buffer;
  }

  _computePan(screenX, viewW) {
    if (!Number.isFinite(screenX) || !Number.isFinite(viewW) || viewW <= 1) return 0;
    const norm = (screenX / viewW) * 2 - 1;
    return Math.max(-0.82, Math.min(0.82, norm * 0.88));
  }

  beginStroke(toolId, screenX, screenY, viewW, strokeWidth = 5) {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.noiseBuffer) return;

    this.endStroke();
    this.currentToolId = toolId || "graphite_pencil";
    const profile = MEDIUM_PROFILES[this.currentToolId] || MEDIUM_PROFILES.graphite_pencil;
    const now = ctx.currentTime;
    const pan = this._computePan(screenX, viewW);
    this.lastScreenX = screenX;
    this.lastScreenY = screenY;
    this.lastMoveMs = performance.now();
    this.lastGritMs = this.lastMoveMs;

    const src = ctx.createBufferSource();
    src.buffer = this.noiseBuffer;
    src.loop = true;
    src.playbackRate.value = 0.96 + Math.random() * 0.08;

    const filter = ctx.createBiquadFilter();
    filter.type = profile.filterType;
    const widthShift = Math.max(-220, Math.min(220, (8 - Number(strokeWidth || 6)) * 22));
    filter.frequency.setValueAtTime(Math.max(180, profile.baseFreq + widthShift), now);
    filter.Q.setValueAtTime(profile.q, now);

    const toneShelf = ctx.createBiquadFilter();
    toneShelf.type = "lowpass";
    toneShelf.frequency.setValueAtTime(profile.warmthFreq, now);
    toneShelf.Q.value = 0.6;

    const voiceGain = ctx.createGain();
    voiceGain.gain.setValueAtTime(0.0001, now);

    // Optional paper/stone surface flutter LFO
    let lfo = null;
    let lfoGain = null;
    const modGain = ctx.createGain();
    modGain.gain.setValueAtTime(1.0, now);
    if (profile.flutterHz > 0 && profile.flutterDepth > 0) {
      lfo = ctx.createOscillator();
      lfo.type = "sine";
      lfo.frequency.setValueAtTime(profile.flutterHz, now);
      lfoGain = ctx.createGain();
      lfoGain.gain.setValueAtTime(profile.flutterDepth, now);
      lfo.connect(lfoGain);
      lfoGain.connect(modGain.gain);
      lfo.start(now);
    }

    // Binaural stereo width: direct path + subtle 8.5ms Haas cross-delayed micro-width
    const panner = typeof ctx.createStereoPanner === "function" ? ctx.createStereoPanner() : null;
    if (panner) {
      panner.pan.setValueAtTime(pan, now);
    }

    const splitter = ctx.createChannelSplitter(2);
    const merger = ctx.createChannelMerger(2);
    const haasDelayR = ctx.createDelay(0.04);
    haasDelayR.delayTime.setValueAtTime(profile.isSpray ? 0.0105 : 0.0075, now);

    src.connect(filter);
    filter.connect(toneShelf);
    toneShelf.connect(modGain);
    modGain.connect(voiceGain);
    voiceGain.connect(splitter);
    splitter.connect(merger, 0, 0);
    splitter.connect(haasDelayR, 1);
    haasDelayR.connect(merger, 0, 1);

    if (panner) {
      merger.connect(panner);
      panner.connect(this.masterGain);
    } else {
      merger.connect(this.masterGain);
    }

    src.start(now, Math.random() * 1.8);

    // Gentle contact transient for wet brush or pressurized spray ignition
    if (profile.isSpray) {
      voiceGain.gain.setTargetAtTime(profile.gain * 0.78, now, 0.035);
    } else if (this.currentToolId === "sumi_brush" || this.currentToolId === "gouache_paint") {
      voiceGain.gain.setTargetAtTime(profile.gain * 0.28, now, 0.02);
      this._scheduleIdleFade();
    } else if (this.currentToolId === "stone_scratch") {
      this._playGritTick(pan, 0.65);
      voiceGain.gain.setTargetAtTime(profile.gain * 0.2, now, 0.015);
      this._scheduleIdleFade();
    } else {
      voiceGain.gain.setTargetAtTime(profile.gain * 0.14, now, 0.018);
      this._scheduleIdleFade();
    }

    this.activeVoice = { src, filter, toneShelf, voiceGain, panner, lfo, lfoGain, profile, widthShift };
  }

  updateStroke(screenX, screenY, viewW) {
    if (!this.enabled || !this.activeVoice || !this.ctx) return;
    const nowPerf = performance.now();
    const dtMs = Math.max(4, nowPerf - this.lastMoveMs);
    const dist = Math.hypot(screenX - this.lastScreenX, screenY - this.lastScreenY);
    this.lastScreenX = screenX;
    this.lastScreenY = screenY;
    this.lastMoveMs = nowPerf;

    const { filter, voiceGain, panner, lfo, profile, widthShift } = this.activeVoice;
    const now = this.ctx.currentTime;
    const pan = this._computePan(screenX, viewW);
    if (panner) {
      panner.pan.setTargetAtTime(pan, now, 0.032);
    }

    const pxPerSec = (dist / dtMs) * 1000;
    const speedNorm = Math.max(0, Math.min(1, pxPerSec / 950));
    const targetFreq = Math.max(180, profile.baseFreq + widthShift + profile.velFreqBoost * speedNorm);
    filter.frequency.setTargetAtTime(targetFreq, now, 0.035);

    if (lfo && profile.flutterHz > 0) {
      lfo.frequency.setTargetAtTime(profile.flutterHz * (0.7 + speedNorm * 0.85), now, 0.04);
    }

    if (profile.isSpray) {
      const targetGain = profile.gain * (0.76 + speedNorm * 0.24);
      voiceGain.gain.setTargetAtTime(targetGain, now, 0.04);
    } else {
      const curve = Math.pow(speedNorm, 0.62);
      const targetGain = dist < 0.4 ? 0.0001 : profile.gain * (0.16 + curve * 0.84);
      voiceGain.gain.setTargetAtTime(targetGain, now, 0.024);

      if (profile.gritClicks && dist > 3.5 && nowPerf - this.lastGritMs > (42 - speedNorm * 22)) {
        if (Math.random() < 0.32 + speedNorm * 0.28) {
          this._playGritTick(pan, 0.35 + speedNorm * 0.45);
          this.lastGritMs = nowPerf;
        }
      }
      this._scheduleIdleFade();
    }
  }

  _scheduleIdleFade() {
    if (this.idleTimer) clearTimeout(this.idleTimer);
    this.idleTimer = setTimeout(() => {
      if (!this.activeVoice || !this.ctx || this.activeVoice.profile.isSpray) return;
      this.activeVoice.voiceGain.gain.setTargetAtTime(0.0001, this.ctx.currentTime, 0.032);
    }, 68);
  }

  endStroke() {
    if (this.idleTimer) {
      clearTimeout(this.idleTimer);
      this.idleTimer = null;
    }
    if (!this.activeVoice || !this.ctx) {
      this.activeVoice = null;
      return;
    }
    const voice = this.activeVoice;
    this.activeVoice = null;
    const now = this.ctx.currentTime;
    try {
      voice.voiceGain.gain.cancelScheduledValues(now);
      voice.voiceGain.gain.setTargetAtTime(0.0001, now, 0.025);
      setTimeout(() => {
        try { voice.src.stop(); } catch {}
        try { voice.lfo?.stop(); } catch {}
        try { voice.src.disconnect(); } catch {}
        try { voice.panner?.disconnect(); } catch {}
      }, 140);
    } catch {
      // Ignore cleanup races on tab close
    }
  }

  _playGritTick(pan, intensity = 0.5) {
    if (!this.enabled || !this.ctx || !this.masterGain) return;
    const ctx = this.ctx;
    const now = ctx.currentTime;
    const osc = ctx.createOscillator();
    const g = ctx.createGain();
    osc.type = "triangle";
    osc.frequency.setValueAtTime(2400 + Math.random() * 2100, now);
    osc.frequency.exponentialRampToValueAtTime(750, now + 0.018);

    g.gain.setValueAtTime(0.0001, now);
    g.gain.linearRampToValueAtTime(0.055 * intensity, now + 0.002);
    g.gain.exponentialRampToValueAtTime(0.0001, now + 0.02);

    osc.connect(g);
    if (typeof ctx.createStereoPanner === "function") {
      const p = ctx.createStereoPanner();
      p.pan.value = pan;
      g.connect(p);
      p.connect(this.masterGain);
    } else {
      g.connect(this.masterGain);
    }
    osc.start(now);
    osc.stop(now + 0.024);
  }

  /** Realistic 3-clink metallic ball-bearing rattle when picking up a Street Kit spray can */
  playCanRattle() {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.masterGain) return;
    const baseNow = ctx.currentTime;
    const offsets = [0, 0.072, 0.145];
    const pans = [-0.18, 0.16, -0.06];

    offsets.forEach((off, idx) => {
      const t = baseNow + off;
      const osc1 = ctx.createOscillator();
      const osc2 = ctx.createOscillator();
      const g = ctx.createGain();

      osc1.type = "sine";
      osc2.type = "triangle";
      const baseHz = 2350 + idx * 140 + Math.random() * 160;
      osc1.frequency.setValueAtTime(baseHz, t);
      osc2.frequency.setValueAtTime(baseHz * 1.63, t);

      g.gain.setValueAtTime(0.0001, t);
      g.gain.linearRampToValueAtTime(idx === 1 ? 0.095 : 0.07, t + 0.004);
      g.gain.exponentialRampToValueAtTime(0.0001, t + 0.052);

      osc1.connect(g);
      osc2.connect(g);
      if (typeof ctx.createStereoPanner === "function") {
        const p = ctx.createStereoPanner();
        p.pan.value = pans[idx];
        g.connect(p);
        p.connect(this.masterGain);
      } else {
        g.connect(this.masterGain);
      }
      osc1.start(t);
      osc2.start(t);
      osc1.stop(t + 0.058);
      osc2.stop(t + 0.058);
    });
  }

  /** Soft cardstock-on-limestone tap for placing or adjusting a stencil */
  playStencilTap() {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.masterGain) return;
    const now = ctx.currentTime;
    const osc = ctx.createOscillator();
    const g = ctx.createGain();
    osc.type = "sine";
    osc.frequency.setValueAtTime(240, now);
    osc.frequency.exponentialRampToValueAtTime(92, now + 0.048);

    g.gain.setValueAtTime(0.0001, now);
    g.gain.linearRampToValueAtTime(0.11, now + 0.004);
    g.gain.exponentialRampToValueAtTime(0.0001, now + 0.055);

    osc.connect(g);
    g.connect(this.masterGain);
    osc.start(now);
    osc.stop(now + 0.06);
  }

  /** Delicate wooden-atelier click when toggling Studio Sound on or switching an Atelier brush */
  playStudioTick() {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.masterGain) return;
    const now = ctx.currentTime;
    const osc = ctx.createOscillator();
    const g = ctx.createGain();
    osc.type = "sine";
    osc.frequency.setValueAtTime(680, now);
    osc.frequency.exponentialRampToValueAtTime(340, now + 0.028);

    g.gain.setValueAtTime(0.0001, now);
    g.gain.linearRampToValueAtTime(0.065, now + 0.003);
    g.gain.exponentialRampToValueAtTime(0.0001, now + 0.032);

    osc.connect(g);
    g.connect(this.masterGain);
    osc.start(now);
    osc.stop(now + 0.036);
  }
}
