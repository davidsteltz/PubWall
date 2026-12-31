/**
 * PubWall Tactile Stereo ASMR Audio Engine (Web Audio API)
 *
 * Ultra-lightweight, zero-asset stereo ASMR synthesis:
 * - Single persistent 4-node stereo voice graph (reused across all strokes: zero per-stroke graph rebuilds).
 * - Decorrelated 2-channel pink/white noise with pre-baked 7ms Haas micro-width baked once into the buffer.
 * - Throttled (~24ms) AudioParam updates & single idle timer so high-refresh touch/pointer drawing stays 60-120fps.
 */

const MEDIUM_PROFILES = {
  stone_scratch: {
    filterType: "bandpass",
    baseFreq: 3100,
    velFreqBoost: 1500,
    q: 2.3,
    gain: 0.24,
    gritClicks: true,
    isSpray: false
  },
  graphite_pencil: {
    filterType: "bandpass",
    baseFreq: 1750,
    velFreqBoost: 1050,
    q: 1.65,
    gain: 0.22,
    gritClicks: false,
    isSpray: false
  },
  vine_charcoal: {
    filterType: "bandpass",
    baseFreq: 560,
    velFreqBoost: 480,
    q: 0.95,
    gain: 0.34,
    gritClicks: false,
    isSpray: false
  },
  felt_marker: {
    filterType: "bandpass",
    baseFreq: 860,
    velFreqBoost: 380,
    q: 2.1,
    gain: 0.2,
    gritClicks: false,
    isSpray: false
  },
  sumi_brush: {
    filterType: "bandpass",
    baseFreq: 1220,
    velFreqBoost: 680,
    q: 1.1,
    gain: 0.21,
    gritClicks: false,
    isSpray: false
  },
  gouache_paint: {
    filterType: "lowpass",
    baseFreq: 420,
    velFreqBoost: 290,
    q: 0.75,
    gain: 0.32,
    gritClicks: false,
    isSpray: false
  },
  technical_pen: {
    filterType: "bandpass",
    baseFreq: 2650,
    velFreqBoost: 1100,
    q: 2.4,
    gain: 0.19,
    gritClicks: false,
    isSpray: false
  },
  blueprint_chalk: {
    filterType: "bandpass",
    baseFreq: 1450,
    velFreqBoost: 820,
    q: 1.35,
    gain: 0.25,
    gritClicks: false,
    isSpray: false
  },
  spray_fine: {
    filterType: "bandpass",
    baseFreq: 4200,
    velFreqBoost: 900,
    q: 1.45,
    gain: 0.22,
    gritClicks: false,
    isSpray: true
  },
  spray_mist: {
    filterType: "bandpass",
    baseFreq: 2350,
    velFreqBoost: 650,
    q: 0.72,
    gain: 0.25,
    gritClicks: false,
    isSpray: true
  },
  spray_fat: {
    filterType: "bandpass",
    baseFreq: 1650,
    velFreqBoost: 1100,
    q: 0.55,
    gain: 0.32,
    gritClicks: false,
    isSpray: true
  }
};

export class StudioSoundEngine {
  constructor() {
    this.enabled = false;
    this.volume = 0.65;
    this.ctx = null;
    this.masterGain = null;
    this.noiseBuffer = null;

    // Single persistent stereo voice (zero allocations per stroke!)
    this.voice = null;
    this.strokeActive = false;
    this.currentProfile = MEDIUM_PROFILES.graphite_pencil;
    this.widthShift = 0;

    this.idleTimer = null;
    this.lastMoveMs = 0;
    this.lastParamUpdateMs = 0;
    this.lastGritMs = 0;
    this.lastScreenX = 0;
    this.lastScreenY = 0;
  }

  setEnabled(enabled) {
    this.enabled = Boolean(enabled);
    if (!this.enabled) {
      this.endStroke();
      if (this.ctx && this.ctx.state === "running") {
        this.ctx.suspend().catch(() => {});
      }
    } else {
      this._ensureContext();
    }
    this._syncMasterGain();
  }

  suspend() {
    this.endStroke();
    if (this.ctx && this.ctx.state === "running") {
      this.ctx.suspend().catch(() => {});
    }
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
      this.ctx = new AudioCtx({ latencyHint: "interactive" });
      this.masterGain = this.ctx.createGain();
      this.masterGain.gain.value = this.enabled ? this.volume * 0.72 : 0;

      const warmth = this.ctx.createBiquadFilter();
      warmth.type = "lowpass";
      warmth.frequency.value = 9200;
      warmth.Q.value = 0.5;

      this.masterGain.connect(warmth);
      warmth.connect(this.ctx.destination);
      this.noiseBuffer = this._createDecorrelatedStereoNoise(this.ctx, 2.2);

      // Build ONE persistent stereo voice graph reused across every stroke
      const src = this.ctx.createBufferSource();
      src.buffer = this.noiseBuffer;
      src.loop = true;

      const filter = this.ctx.createBiquadFilter();
      filter.type = "bandpass";
      filter.frequency.value = 1750;
      filter.Q.value = 1.65;

      const voiceGain = this.ctx.createGain();
      voiceGain.gain.value = 0.0001;

      const panner = typeof this.ctx.createStereoPanner === "function" ? this.ctx.createStereoPanner() : null;
      src.connect(filter);
      filter.connect(voiceGain);
      if (panner) {
        voiceGain.connect(panner);
        panner.connect(this.masterGain);
      } else {
        voiceGain.connect(this.masterGain);
      }
      src.start();
      this.voice = { src, filter, voiceGain, panner };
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
        data[i] = Math.max(-1, Math.min(1, pink * 0.62 + white * 0.32));
      }
      const fadeSamples = Math.min(512, Math.floor(length * 0.05));
      for (let i = 0; i < fadeSamples; i++) {
        const t = i / fadeSamples;
        data[length - fadeSamples + i] = data[length - fadeSamples + i] * (1 - t) + data[i] * t;
      }
    }

    // Bake subtle 7.5ms Haas binaural width directly into Right channel (zero runtime DelayNode cost!)
    const right = buffer.getChannelData(1);
    const copyR = new Float32Array(right);
    const shift = Math.min(length - 1, Math.floor(sr * 0.0075));
    for (let i = 0; i < length; i++) {
      const srcIdx = i >= shift ? i - shift : length + i - shift;
      right[i] = copyR[i] * 0.62 + copyR[srcIdx] * 0.38;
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
    if (!ctx || !this.voice) return;

    const id = toolId || "graphite_pencil";
    const profile = MEDIUM_PROFILES[id] || MEDIUM_PROFILES.graphite_pencil;
    this.currentProfile = profile;
    this.widthShift = Math.max(-220, Math.min(220, (8 - Number(strokeWidth || 6)) * 22));
    this.strokeActive = true;

    const nowPerf = performance.now();
    this.lastScreenX = screenX;
    this.lastScreenY = screenY;
    this.lastMoveMs = nowPerf;
    this.lastParamUpdateMs = nowPerf;
    this.lastGritMs = nowPerf;

    const { filter, voiceGain, panner } = this.voice;
    const now = ctx.currentTime;
    const pan = this._computePan(screenX, viewW);

    if (filter.type !== profile.filterType) {
      filter.type = profile.filterType;
    }
    filter.Q.setTargetAtTime(profile.q, now, 0.015);
    filter.frequency.setTargetAtTime(Math.max(180, profile.baseFreq + this.widthShift), now, 0.015);
    if (panner) {
      panner.pan.setTargetAtTime(pan, now, 0.015);
    }

    if (profile.isSpray) {
      voiceGain.gain.setTargetAtTime(profile.gain * 0.78, now, 0.032);
    } else if (id === "sumi_brush" || id === "gouache_paint") {
      voiceGain.gain.setTargetAtTime(profile.gain * 0.28, now, 0.02);
    } else if (id === "stone_scratch") {
      this._playGritTick(pan, 0.65);
      voiceGain.gain.setTargetAtTime(profile.gain * 0.2, now, 0.015);
    } else {
      voiceGain.gain.setTargetAtTime(profile.gain * 0.14, now, 0.018);
    }

    if (profile.isSpray) {
      if (this.idleTimer) {
        clearInterval(this.idleTimer);
        this.idleTimer = null;
      }
    } else if (!this.idleTimer) {
      this.idleTimer = setInterval(() => {
        if (!this.strokeActive || !this.voice || !this.ctx || this.currentProfile.isSpray) return;
        if (performance.now() - this.lastMoveMs > 75) {
          this.voice.voiceGain.gain.setTargetAtTime(0.0001, this.ctx.currentTime, 0.03);
        }
      }, 65);
    }
  }

  updateStroke(screenX, screenY, viewW) {
    if (!this.enabled || !this.strokeActive || !this.voice || !this.ctx) return;
    const nowPerf = performance.now();
    // Throttle AudioParam updates to ~40Hz so 120-240Hz pointer streams never bloat the Web Audio queue
    if (nowPerf - this.lastParamUpdateMs < 24) return;

    const dtMs = Math.max(16, nowPerf - this.lastMoveMs);
    const dist = Math.hypot(screenX - this.lastScreenX, screenY - this.lastScreenY);
    this.lastScreenX = screenX;
    this.lastScreenY = screenY;
    this.lastMoveMs = nowPerf;
    this.lastParamUpdateMs = nowPerf;

    const { filter, voiceGain, panner } = this.voice;
    const profile = this.currentProfile;
    const now = this.ctx.currentTime;
    const pan = this._computePan(screenX, viewW);
    if (panner) {
      panner.pan.setTargetAtTime(pan, now, 0.035);
    }

    const pxPerSec = (dist / dtMs) * 1000;
    const speedNorm = Math.max(0, Math.min(1, pxPerSec / 950));
    const targetFreq = Math.max(180, profile.baseFreq + this.widthShift + profile.velFreqBoost * speedNorm);
    filter.frequency.setTargetAtTime(targetFreq, now, 0.035);

    if (profile.isSpray) {
      const targetGain = profile.gain * (0.76 + speedNorm * 0.24);
      voiceGain.gain.setTargetAtTime(targetGain, now, 0.04);
    } else {
      const curve = Math.pow(speedNorm, 0.62);
      const targetGain = dist < 0.4 ? 0.0001 : profile.gain * (0.16 + curve * 0.84);
      voiceGain.gain.setTargetAtTime(targetGain, now, 0.028);

      if (profile.gritClicks && dist > 4 && nowPerf - this.lastGritMs > (55 - speedNorm * 25)) {
        if (Math.random() < 0.30 + speedNorm * 0.24) {
          this._playGritTick(pan, 0.35 + speedNorm * 0.45);
          this.lastGritMs = nowPerf;
        }
      }
    }
  }

  endStroke() {
    this.strokeActive = false;
    if (this.idleTimer) {
      clearInterval(this.idleTimer);
      this.idleTimer = null;
    }
    if (!this.voice || !this.ctx) return;
    try {
      this.voice.voiceGain.gain.setTargetAtTime(0.0001, this.ctx.currentTime, 0.025);
    } catch {
      // Ignore cleanup races on tab close
    }
  }

  _playGritTick(pan, intensity = 0.5) {
    if (!this.enabled || !this.ctx || !this.masterGain || this.ctx.state === "closed") return;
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
    let panner = null;
    if (typeof ctx.createStereoPanner === "function") {
      panner = ctx.createStereoPanner();
      panner.pan.value = pan;
      g.connect(panner);
      panner.connect(this.masterGain);
    } else {
      g.connect(this.masterGain);
    }
    osc.onended = () => {
      try { osc.disconnect(); } catch {}
      try { g.disconnect(); } catch {}
      if (panner) { try { panner.disconnect(); } catch {} }
    };
    osc.start(now);
    osc.stop(now + 0.024);
  }

  /** Realistic 3-clink metallic ball-bearing rattle when picking up a Street Kit spray can */
  playCanRattle() {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.masterGain || ctx.state === "closed") return;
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
      let panner = null;
      if (typeof ctx.createStereoPanner === "function") {
        panner = ctx.createStereoPanner();
        panner.pan.value = pans[idx];
        g.connect(panner);
        panner.connect(this.masterGain);
      } else {
        g.connect(this.masterGain);
      }
      osc1.onended = () => {
        try { osc1.disconnect(); } catch {}
        try { osc2.disconnect(); } catch {}
        try { g.disconnect(); } catch {}
        if (panner) { try { panner.disconnect(); } catch {} }
      };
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
    if (!ctx || !this.masterGain || ctx.state === "closed") return;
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
    osc.onended = () => {
      try { osc.disconnect(); } catch {}
      try { g.disconnect(); } catch {}
    };
    osc.start(now);
    osc.stop(now + 0.06);
  }

  /** Delicate wooden-atelier click when toggling Studio Sound on or switching an Atelier brush */
  playStudioTick() {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.masterGain || ctx.state === "closed") return;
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
    osc.onended = () => {
      try { osc.disconnect(); } catch {}
      try { g.disconnect(); } catch {}
    };
    osc.start(now);
    osc.stop(now + 0.036);
  }

  /** Crisp watchmaker brass-detent tick when rotating a ruler, protractor, or compass */
  playBrassRatchetTick(pan = 0) {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.masterGain || ctx.state === "closed") return;
    const now = ctx.currentTime;
    const osc = ctx.createOscillator();
    const g = ctx.createGain();
    osc.type = "triangle";
    osc.frequency.setValueAtTime(1920 + Math.random() * 140, now);
    osc.frequency.exponentialRampToValueAtTime(860, now + 0.015);

    g.gain.setValueAtTime(0.0001, now);
    g.gain.linearRampToValueAtTime(0.048, now + 0.002);
    g.gain.exponentialRampToValueAtTime(0.0001, now + 0.018);

    osc.connect(g);
    let panner = null;
    if (typeof ctx.createStereoPanner === "function") {
      panner = ctx.createStereoPanner();
      panner.pan.value = Math.max(-0.75, Math.min(0.75, Number(pan) || 0));
      g.connect(panner);
      panner.connect(this.masterGain);
    } else {
      g.connect(this.masterGain);
    }
    osc.onended = () => {
      try { osc.disconnect(); } catch {}
      try { g.disconnect(); } catch {}
      if (panner) { try { panner.disconnect(); } catch {} }
    };
    osc.start(now);
    osc.stop(now + 0.022);
  }

  /** Playful double-rattle when aggressively shaking the cursor with a Street Kit spray can */
  playHardCanShake() {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.masterGain || ctx.state === "closed") return;
    const baseNow = ctx.currentTime;
    const offsets = [0, 0.052, 0.108, 0.172, 0.228];
    const pans = [-0.26, 0.28, -0.22, 0.24, -0.1];

    offsets.forEach((off, idx) => {
      const t = baseNow + off;
      const osc1 = ctx.createOscillator();
      const osc2 = ctx.createOscillator();
      const g = ctx.createGain();
      osc1.type = "sine";
      osc2.type = "triangle";
      const baseHz = 2480 + (idx % 2) * 260 + Math.random() * 140;
      osc1.frequency.setValueAtTime(baseHz, t);
      osc2.frequency.setValueAtTime(baseHz * 1.61, t);

      g.gain.setValueAtTime(0.0001, t);
      g.gain.linearRampToValueAtTime(idx === 1 || idx === 3 ? 0.105 : 0.075, t + 0.003);
      g.gain.exponentialRampToValueAtTime(0.0001, t + 0.048);

      osc1.connect(g);
      osc2.connect(g);
      let panner = null;
      if (typeof ctx.createStereoPanner === "function") {
        panner = ctx.createStereoPanner();
        panner.pan.value = pans[idx];
        g.connect(panner);
        panner.connect(this.masterGain);
      } else {
        g.connect(this.masterGain);
      }
      osc1.onended = () => {
        try { osc1.disconnect(); } catch {}
        try { osc2.disconnect(); } catch {}
        try { g.disconnect(); } catch {}
        if (panner) { try { panner.disconnect(); } catch {} }
      };
      osc1.start(t);
      osc2.start(t);
      osc1.stop(t + 0.054);
      osc2.stop(t + 0.054);
    });
  }

  /** Delicate brass-and-glass harmonic chime for a near-perfect freehand circle or steady line */
  playPerfectCircleChime() {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.masterGain || ctx.state === "closed") return;
    const baseNow = ctx.currentTime;
    const notes = [
      { hz: 783.99, delay: 0, peak: 0.055, dur: 0.85 },
      { hz: 1174.66, delay: 0.055, peak: 0.045, dur: 0.95 },
      { hz: 1567.98, delay: 0.11, peak: 0.032, dur: 1.05 }
    ];
    notes.forEach((n) => {
      const t = baseNow + n.delay;
      const osc = ctx.createOscillator();
      const g = ctx.createGain();
      osc.type = "sine";
      osc.frequency.setValueAtTime(n.hz, t);

      g.gain.setValueAtTime(0.0001, t);
      g.gain.linearRampToValueAtTime(n.peak, t + 0.018);
      g.gain.exponentialRampToValueAtTime(0.0001, t + n.dur);

      osc.connect(g);
      g.connect(this.masterGain);
      osc.onended = () => {
        try { osc.disconnect(); } catch {}
        try { g.disconnect(); } catch {}
      };
      osc.start(t);
      osc.stop(t + n.dur + 0.04);
    });
  }

  /** Warm distant bronze courtyard bell at the top of the hour */
  playCourtyardBell() {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.masterGain || ctx.state === "closed") return;
    const now = ctx.currentTime;
    // Classic muted bronze bell partials (fundamental, minor-tenth hum, fifth shimmer)
    const partials = [
      { hz: 293.66, peak: 0.042, dur: 2.8 },
      { hz: 587.33, peak: 0.022, dur: 2.1 },
      { hz: 880.0, peak: 0.011, dur: 1.55 },
      { hz: 704.0, peak: 0.014, dur: 1.75 }
    ];
    partials.forEach((p) => {
      const osc = ctx.createOscillator();
      const g = ctx.createGain();
      osc.type = "sine";
      osc.frequency.setValueAtTime(p.hz, now);

      g.gain.setValueAtTime(0.0001, now);
      g.gain.linearRampToValueAtTime(p.peak, now + 0.025);
      g.gain.exponentialRampToValueAtTime(0.0001, now + p.dur);

      osc.connect(g);
      g.connect(this.masterGain);
      osc.onended = () => {
        try { osc.disconnect(); } catch {}
        try { g.disconnect(); } catch {}
      };
      osc.start(now);
      osc.stop(now + p.dur + 0.05);
    });
  }

  /** Ultra-soft breeze sigh across courtyard limestone during quiet stillness */
  playCourtyardBreeze() {
    if (!this.enabled) return;
    const ctx = this._ensureContext();
    if (!ctx || !this.masterGain || !this.noiseBuffer || ctx.state === "closed") return;
    const now = ctx.currentTime;
    const src = ctx.createBufferSource();
    src.buffer = this.noiseBuffer;
    src.loop = true;

    const filter = ctx.createBiquadFilter();
    filter.type = "bandpass";
    filter.Q.value = 1.8;
    filter.frequency.setValueAtTime(340, now);
    filter.frequency.linearRampToValueAtTime(620, now + 0.75);
    filter.frequency.linearRampToValueAtTime(290, now + 1.85);

    const g = ctx.createGain();
    g.gain.setValueAtTime(0.0001, now);
    g.gain.linearRampToValueAtTime(0.036, now + 0.65);
    g.gain.exponentialRampToValueAtTime(0.0001, now + 1.9);

    src.connect(filter);
    filter.connect(g);
    g.connect(this.masterGain);
    src.onended = () => {
      try { src.disconnect(); } catch {}
      try { filter.disconnect(); } catch {}
      try { g.disconnect(); } catch {}
    };
    src.start(now, Math.random() * 0.8);
    src.stop(now + 1.95);
  }
}
