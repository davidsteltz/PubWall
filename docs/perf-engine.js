/**
 * PubWall Performance & Immersion Engine (zero-dependency ES module)
 *
 * 1. AdaptiveFidelityController:
 *    - Measures real frame times (rolling EMA + circular buffer percentiles)
 *      with strict hysteresis so quality tiers never oscillate.
 *    - Adapts nonessential rendering fidelity (bake budget, prewarm count,
 *      backdrop blur mode, rich grain during rapid motion/strain) without
 *      ever modifying saved stroke geometry, pigments, or cursor precision.
 *    - Respects interaction phases: drawing | navigating | gazing | idle | hidden.
 *
 * 2. PerfDiagnostics:
 *    - Disabled by default; imposes negligible overhead when inactive
 *      (no PerformanceObserver, no RAF loop, no DOM elements created until toggled).
 *    - Toggled via Alt+Shift+P. Displays only real, measurable browser data.
 */

const FRAME_BUF_SIZE = 120;
const SPARK_SIZE = 60;

export const FIDELITY_TIERS = ["full", "balanced", "responsive"];

export function detectHardwareProfile() {
  const nav = typeof navigator !== "undefined" ? navigator : null;
  const memGb = nav && typeof nav.deviceMemory === "number" && nav.deviceMemory > 0 ? nav.deviceMemory : null;
  const cores = nav && typeof nav.hardwareConcurrency === "number" && nav.hardwareConcurrency > 0 ? nav.hardwareConcurrency : null;
  const isCoarse = typeof window !== "undefined" && typeof window.matchMedia === "function"
    ? window.matchMedia("(pointer: coarse)").matches
    : false;
  const lowEnd = (memGb !== null && memGb <= 4) || (cores !== null && cores <= 4 && isCoarse);
  const maxTileBytes = memGb !== null && memGb <= 2
    ? 28 * 1024 * 1024
    : (lowEnd || isCoarse)
      ? 48 * 1024 * 1024
      : 96 * 1024 * 1024;
  const maxTiles = memGb !== null && memGb <= 2 ? 24 : (lowEnd ? 36 : 56);
  return {
    deviceMemoryGb: memGb,
    hardwareConcurrency: cores,
    isCoarse,
    lowEnd,
    maxTileBytes,
    maxTiles
  };
}

export class AdaptiveFidelityController {
  constructor(options = null) {
    this.hardware = options?.hardware || detectHardwareProfile();
    this.tier = this.hardware.lowEnd ? "balanced" : "full";
    this.phase = "idle"; // "drawing" | "navigating" | "gazing" | "idle" | "hidden"

    // Rolling frame-time circular buffer (ms)
    this.samples = new Float64Array(FRAME_BUF_SIZE);
    this.sampleHead = 0;
    this.sampleCount = 0;
    this.emaFrameMs = 8.0;
    this.lastFrameMs = 0;
    this.lastFrameTs = 0;
    this.lastInputLatencyMs = null;
    this.latencySamples = new Float64Array(32);
    this.latencyHead = 0;
    this.latencyCount = 0;

    // Hysteresis counters
    this.slowStreak = 0;
    this.verySlowStreak = 0;
    this.fastStreak = 0;
    this.lastTierChangeMs = 0;
    this.tierChanges = 0;

    // Navigation velocity (world px/sec) for predictive tile prefetching
    this.velX = 0;
    this.velY = 0;
    this.lastCamX = NaN;
    this.lastCamY = NaN;
    this.lastCamTs = 0;

    // Sorted scratch buffer reused only when computing percentiles
    this._sortScratch = new Float64Array(FRAME_BUF_SIZE);
  }

  setPhase(nextPhase) {
    if (!nextPhase || nextPhase === this.phase) return;
    this.phase = nextPhase;
  }

  recordCameraSample(centerX, centerY, nowMs) {
    if (!Number.isFinite(centerX) || !Number.isFinite(centerY)) return;
    if (Number.isFinite(this.lastCamX) && Number.isFinite(this.lastCamY) && this.lastCamTs > 0) {
      const dt = (nowMs - this.lastCamTs) / 1000;
      if (dt > 0.004 && dt < 0.25) {
        const ivx = (centerX - this.lastCamX) / dt;
        const ivy = (centerY - this.lastCamY) / dt;
        this.velX = this.velX * 0.45 + ivx * 0.55;
        this.velY = this.velY * 0.45 + ivy * 0.55;
      } else if (dt >= 0.25) {
        this.velX = 0;
        this.velY = 0;
      }
    }
    this.lastCamX = centerX;
    this.lastCamY = centerY;
    this.lastCamTs = nowMs;
  }

  decayVelocity(nowMs) {
    if (this.lastCamTs > 0 && nowMs - this.lastCamTs > 180) {
      this.velX *= 0.25;
      this.velY *= 0.25;
      if (Math.hypot(this.velX, this.velY) < 40) {
        this.velX = 0;
        this.velY = 0;
      }
    }
  }

  recordInputLatency(ms) {
    if (!Number.isFinite(ms) || ms < 0 || ms > 2000) return;
    this.lastInputLatencyMs = ms;
    this.latencySamples[this.latencyHead] = ms;
    this.latencyHead = (this.latencyHead + 1) % this.latencySamples.length;
    if (this.latencyCount < this.latencySamples.length) this.latencyCount += 1;
  }

  recordFrame(durationMs, nowMs) {
    if (!Number.isFinite(durationMs) || durationMs < 0) return;
    const clamped = Math.min(250, durationMs);
    this.lastFrameMs = clamped;
    this.lastFrameTs = nowMs;
    this.samples[this.sampleHead] = clamped;
    this.sampleHead = (this.sampleHead + 1) % FRAME_BUF_SIZE;
    if (this.sampleCount < FRAME_BUF_SIZE) this.sampleCount += 1;
    this.emaFrameMs = this.emaFrameMs * 0.88 + clamped * 0.12;

    if (this.phase === "hidden") return;

    // Hysteresis thresholds (prevent rapid oscillation between tiers)
    const cooldownOk = nowMs - this.lastTierChangeMs >= 2400;
    if (clamped > 32) {
      this.verySlowStreak += 1;
      this.slowStreak += 1;
      this.fastStreak = 0;
    } else if (clamped > 17.5 || this.emaFrameMs > 16.0) {
      this.slowStreak += 1;
      this.verySlowStreak = 0;
      this.fastStreak = 0;
    } else if (clamped < 11.0 && this.emaFrameMs < 11.5) {
      this.fastStreak += 1;
      this.slowStreak = Math.max(0, this.slowStreak - 1);
      this.verySlowStreak = 0;
    } else {
      this.slowStreak = Math.max(0, this.slowStreak - 1);
      this.verySlowStreak = 0;
    }

    if (cooldownOk && (this.verySlowStreak >= 5 || this.slowStreak >= 18)) {
      if (this.tier === "full") {
        this._setTier("balanced", nowMs);
      } else if (this.tier === "balanced" && (this.emaFrameMs > 22 || this.verySlowStreak >= 8)) {
        this._setTier("responsive", nowMs);
      }
    } else if (cooldownOk && this.fastStreak >= 90 && (nowMs - this.lastTierChangeMs >= 5000)) {
      if (this.tier === "responsive") {
        this._setTier("balanced", nowMs);
      } else if (this.tier === "balanced" && !this.hardware.lowEnd) {
        this._setTier("full", nowMs);
      }
    }
  }

  _setTier(nextTier, nowMs) {
    if (nextTier === this.tier) return;
    this.tier = nextTier;
    this.lastTierChangeMs = nowMs;
    this.tierChanges += 1;
    this.slowStreak = 0;
    this.verySlowStreak = 0;
    this.fastStreak = 0;
  }

  /**
   * Returns safe, non-destructive rendering parameters for the current frame.
   * Respects user-configured richSurfaceGrain / frostedOverlays toggles as ceilings.
   */
  getRenderProfile(userRichGrain = true, userFrosted = true) {
    const isDrawing = this.phase === "drawing";
    const isNavigating = this.phase === "navigating";
    const isHidden = this.phase === "hidden";

    let richGrain = Boolean(userRichGrain);
    let tileBakeBudgetMs = 7.0;
    let prewarmBudget = 2;
    let fastBackdropBlur = !userFrosted || isDrawing || isNavigating;
    let maxTilePx = 896;

    if (this.tier === "balanced") {
      tileBakeBudgetMs = isNavigating ? 4.0 : 5.5;
      prewarmBudget = isNavigating ? 1 : 2;
      fastBackdropBlur = true;
      maxTilePx = 768;
      if (isNavigating && this.emaFrameMs > 18) richGrain = false;
    } else if (this.tier === "responsive") {
      tileBakeBudgetMs = isNavigating ? 2.5 : 4.0;
      prewarmBudget = isNavigating ? 0 : 1;
      fastBackdropBlur = true;
      maxTilePx = 640;
      richGrain = false;
    }

    if (isDrawing) {
      // Protect foreground drawing immediacy: never stall mid-stroke for background tile baking
      tileBakeBudgetMs = 2.0;
      prewarmBudget = 0;
      fastBackdropBlur = true;
    } else if (isHidden) {
      tileBakeBudgetMs = 0;
      prewarmBudget = 0;
    }

    return {
      tier: this.tier,
      phase: this.phase,
      richGrain,
      tileBakeBudgetMs,
      prewarmBudget,
      fastBackdropBlur,
      maxTilePx
    };
  }

  getPercentiles() {
    const n = this.sampleCount;
    if (n === 0) return { avgMs: 0, p50Ms: 0, p95Ms: 0, p99Ms: 0, lastMs: 0 };
    let sum = 0;
    for (let i = 0; i < n; i++) {
      const v = this.samples[i];
      this._sortScratch[i] = v;
      sum += v;
    }
    const slice = this._sortScratch.subarray(0, n);
    slice.sort();
    const pick = (p) => slice[Math.min(n - 1, Math.max(0, Math.floor(p * (n - 1))))];
    return {
      avgMs: sum / n,
      p50Ms: pick(0.5),
      p95Ms: pick(0.95),
      p99Ms: pick(0.99),
      lastMs: this.lastFrameMs
    };
  }

  getAverageInputLatency() {
    if (this.latencyCount === 0) return null;
    let sum = 0;
    for (let i = 0; i < this.latencyCount; i++) sum += this.latencySamples[i];
    return sum / this.latencyCount;
  }

  getRecentSparkline(out) {
    const count = Math.min(SPARK_SIZE, this.sampleCount);
    out.length = count;
    for (let i = 0; i < count; i++) {
      const idx = (this.sampleHead - count + i + FRAME_BUF_SIZE) % FRAME_BUF_SIZE;
      out[i] = this.samples[idx];
    }
    return out;
  }
}

export class PerfDiagnostics {
  constructor(getMetrics) {
    this.getMetrics = getMetrics;
    this.enabled = false;
    this.rootEl = null;
    this.bodyEl = null;
    this.sparkCanvas = null;
    this.sparkCtx = null;
    this.rafId = null;
    this.lastDrawTs = 0;
    this.fpsEma = 0;
    this.lastRafTs = 0;
    this.longTaskCount = 0;
    this.longTaskSupported = false;
    this.longTaskObserver = null;
    this._sparkBuf = [];
    this.fpsSamples = new Float64Array(60);
    this.fpsHead = 0;
    this.fpsCount = 0;
  }

  toggle() {
    if (this.enabled) this.disable();
    else this.enable();
    return this.enabled;
  }

  enable() {
    if (this.enabled || typeof document === "undefined") return;
    this.enabled = true;
    this._ensureDom();
    this._attachLongTaskObserver();
    this.lastRafTs = 0;
    this.lastDrawTs = 0;
    this._startLoop();
  }

  disable() {
    if (!this.enabled) return;
    this.enabled = false;
    if (this.rafId !== null) {
      cancelAnimationFrame(this.rafId);
      this.rafId = null;
    }
    if (this.longTaskObserver) {
      try { this.longTaskObserver.disconnect(); } catch {}
      this.longTaskObserver = null;
    }
    if (this.rootEl && this.rootEl.parentNode) {
      this.rootEl.parentNode.removeChild(this.rootEl);
    }
    this.rootEl = null;
    this.bodyEl = null;
    this.sparkCanvas = null;
    this.sparkCtx = null;
  }

  onVisibilityChange(hidden) {
    if (!this.enabled) return;
    if (hidden) {
      if (this.rafId !== null) {
        cancelAnimationFrame(this.rafId);
        this.rafId = null;
      }
    } else if (this.rafId === null) {
      this.lastRafTs = 0;
      this._startLoop();
    }
  }

  _attachLongTaskObserver() {
    if (typeof PerformanceObserver === "undefined") {
      this.longTaskSupported = false;
      return;
    }
    try {
      const supported = Array.isArray(PerformanceObserver.supportedEntryTypes)
        && PerformanceObserver.supportedEntryTypes.includes("longtask");
      if (!supported) {
        this.longTaskSupported = false;
        return;
      }
      this.longTaskSupported = true;
      this.longTaskObserver = new PerformanceObserver((list) => {
        this.longTaskCount += list.getEntries().length;
      });
      this.longTaskObserver.observe({ entryTypes: ["longtask"] });
    } catch {
      this.longTaskSupported = false;
      this.longTaskObserver = null;
    }
  }

  _ensureDom() {
    if (this.rootEl) return;
    const el = document.createElement("aside");
    el.id = "pw-dev-perf";
    el.setAttribute("aria-label", "Developer performance diagnostics");
    el.style.cssText = [
      "position:fixed",
      "top:calc(54px + env(safe-area-inset-top, 0px))",
      "left:12px",
      "z-index:90",
      "width:248px",
      "padding:9px 11px",
      "border-radius:10px",
      "background:rgba(24,20,17,0.88)",
      "color:#F6F1E7",
      "border:1px solid rgba(251,248,242,0.16)",
      "box-shadow:0 8px 24px rgba(0,0,0,0.34)",
      "font:600 10.5px/1.45 ui-monospace,SFMono-Regular,Menlo,Monaco,monospace",
      "font-variant-numeric:tabular-nums",
      "pointer-events:auto",
      "user-select:text"
    ].join(";");

    const header = document.createElement("div");
    header.style.cssText = "display:flex;align-items:center;justify-content:space-between;margin-bottom:5px;border-bottom:1px solid rgba(251,248,242,0.14);padding-bottom:4px;";
    const title = document.createElement("span");
    title.textContent = "PUBWALL PERF (Alt+Shift+P)";
    title.style.cssText = "font-size:9.5px;letter-spacing:0.06em;color:#E7BA6A;font-weight:800;";
    const closeBtn = document.createElement("button");
    closeBtn.type = "button";
    closeBtn.textContent = "✕";
    closeBtn.setAttribute("aria-label", "Close diagnostics");
    closeBtn.style.cssText = "background:none;border:none;color:#F6F1E7;cursor:pointer;font-size:11px;padding:0 2px;line-height:1;";
    closeBtn.onclick = () => this.disable();
    header.appendChild(title);
    header.appendChild(closeBtn);

    const spark = document.createElement("canvas");
    spark.width = 224;
    spark.height = 38;
    spark.style.cssText = "display:block;width:224px;height:38px;margin-bottom:6px;border-radius:4px;background:rgba(255,255,255,0.05);";

    const body = document.createElement("pre");
    body.style.cssText = "margin:0;white-space:pre;font:inherit;color:#EAE3D5;";

    el.appendChild(header);
    el.appendChild(spark);
    el.appendChild(body);
    document.body.appendChild(el);
    this.rootEl = el;
    this.bodyEl = body;
    this.sparkCanvas = spark;
    this.sparkCtx = spark.getContext("2d");
  }

  _startLoop() {
    const tick = (now) => {
      if (!this.enabled) return;
      if (this.lastRafTs > 0) {
        const dt = now - this.lastRafTs;
        if (dt > 0 && dt < 1000) {
          const fps = 1000 / dt;
          this.fpsEma = this.fpsEma === 0 ? fps : this.fpsEma * 0.85 + fps * 0.15;
          this.fpsSamples[this.fpsHead] = fps;
          this.fpsHead = (this.fpsHead + 1) % this.fpsSamples.length;
          if (this.fpsCount < this.fpsSamples.length) this.fpsCount += 1;
        }
      }
      this.lastRafTs = now;
      if (now - this.lastDrawTs >= 250) {
        this.lastDrawTs = now;
        this._paint();
      }
      this.rafId = requestAnimationFrame(tick);
    };
    this.rafId = requestAnimationFrame(tick);
  }

  _paint() {
    if (!this.bodyEl || typeof this.getMetrics !== "function") return;
    const m = this.getMetrics();
    let avgFps = 0;
    if (this.fpsCount > 0) {
      let s = 0;
      for (let i = 0; i < this.fpsCount; i++) s += this.fpsSamples[i];
      avgFps = s / this.fpsCount;
    }

    const memInfo = typeof performance !== "undefined" && performance.memory
      ? `${(performance.memory.usedJSHeapSize / (1024 * 1024)).toFixed(1)} MB`
      : "n/a";
    const latStr = m.inputLatencyMs !== null ? `${m.inputLatencyMs.toFixed(1)} ms` : "n/a";
    const ltStr = this.longTaskSupported ? String(this.longTaskCount) : "n/a";
    const totalReq = m.tileHits + m.tileMisses;
    const hitRate = totalReq > 0 ? `${Math.round((m.tileHits / totalReq) * 100)}%` : "n/a";

    const lines = [
      `FPS      ${Math.round(this.fpsEma)} cur | ${Math.round(avgFps)} avg`,
      `Frame    p50 ${m.p50Ms.toFixed(1)} | p95 ${m.p95Ms.toFixed(1)} | p99 ${m.p99Ms.toFixed(1)}ms`,
      `Input->R ${latStr} | LongT ${ltStr}`,
      `Fidelity ${m.tier} | ${m.phase}`,
      `Strokes  ${m.visibleStrokes} vis / ${m.totalStrokes} tot`,
      `Sectors  ${m.activeSectors} act | ${m.cachedTiles} tile (${hitRate})`,
      `Evicts   ${m.tileEvictions} | ${(m.tileBytes / (1024 * 1024)).toFixed(1)}/${(m.maxTileBytes / (1024 * 1024)).toFixed(0)}MB`,
      `Sync     ${m.pendingOps} pend | ${m.listeners} sub`,
      `DB Ops   ${m.dbReads}R / ${m.dbWrites}W / ${m.snapshots}snap`,
      `JS Heap  ${memInfo}`
    ];
    this.bodyEl.textContent = lines.join("\n");

    if (this.sparkCtx && this.sparkCanvas) {
      const sctx = this.sparkCtx;
      const w = this.sparkCanvas.width;
      const h = this.sparkCanvas.height;
      sctx.clearRect(0, 0, w, h);
      const maxMs = 36;
      // 16.7ms budget reference line
      const y16 = Math.round(h - (16.7 / maxMs) * h);
      sctx.fillStyle = "rgba(231,186,106,0.35)";
      sctx.fillRect(0, y16, w, 1);

      const vals = m.sparkline || [];
      if (vals.length > 0) {
        const bw = w / SPARK_SIZE;
        for (let i = 0; i < vals.length; i++) {
          const v = vals[i];
          const bh = Math.max(1, Math.min(h, (v / maxMs) * h));
          sctx.fillStyle = v > 24 ? "#E26A52" : v > 16.7 ? "#E7BA6A" : "#6FB394";
          sctx.fillRect(i * bw, h - bh, Math.max(1, bw - 1), bh);
        }
      }
    }
  }
}
