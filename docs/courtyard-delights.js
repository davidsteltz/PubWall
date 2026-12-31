/**
 * PubWall Courtyard Delights — ultra-low-overhead artisan easter eggs.
 *
 * Zero Firestore reads/writes, zero background RAF loops when idle, and zero
 * impact on stroke rendering or PNG/SVG exports.
 */

import { ALL_PIGMENTS, WALL_SECTOR_SIZE, findFossilInSector } from "./renderer.js?v=55";

const LANDMARK_PLAQUES = [
  {
    id: "pi_alcove",
    x: 314,
    y: 159,
    radius: 115,
    text: "Archimedes’ Alcove (314, 159) — an irrational corner of the courtyard."
  },
  {
    id: "golden_arch",
    x: 1618,
    y: 1000,
    radius: 125,
    text: "The Golden Arch (1618, 1000) — proportioned in quiet harmony."
  },
  {
    id: "prime_terrace",
    x: 2357,
    y: 1113,
    radius: 125,
    text: "Prime Terrace — indivisible limestone, untouched by common factors."
  },
  {
    id: "euler_gallery",
    x: -2718,
    y: 281,
    radius: 130,
    text: "Euler’s Loggia (-2718, 281) — where natural curves gather."
  }
];

const FOSSIL_WHISPERS = {
  ammonite: "Faintly carved in the limestone… a fossilized ammonite spiral.",
  mason_mark: "A weathered medieval stonemason’s mark rests beneath the grain.",
  fern: "A quiet botanical fern impression sleeps inside this block of stone.",
  sundial: "An old courtyard sundial arc is etched faintly into the limestone."
};

function clamp(v, lo, hi) {
  return Math.max(lo, Math.min(hi, v));
}

function easeOutCubic(t) {
  const inv = 1 - clamp(t, 0, 1);
  return 1 - inv * inv * inv;
}

function argbToHex(argb) {
  const n = (Number(argb) >>> 0) & 0xffffff;
  return `#${n.toString(16).padStart(6, "0")}`;
}

function pigmentNameForArgb(argb) {
  const target = Number(argb) >>> 0;
  const found = ALL_PIGMENTS.find((p) => (Number(p.argb) >>> 0) === target);
  return found ? found.name : "Custom Pigment";
}

function formatDurationShort(ms) {
  const totalSec = Math.max(0, Math.floor(ms / 1000));
  const hrs = Math.floor(totalSec / 3600);
  const mins = Math.floor((totalSec % 3600) / 60);
  const secs = totalSec % 60;
  if (hrs > 0) return `${hrs}h ${mins}m`;
  if (mins > 0) return `${mins}m ${secs}s`;
  return `${secs}s`;
}

function formatMeters(worldUnits) {
  const meters = Math.max(0, Number(worldUnits) || 0) / 100;
  if (meters >= 100) return `${Math.round(meters).toLocaleString()} m`;
  if (meters >= 10) return `${meters.toFixed(1)} m`;
  if (meters >= 1) return `${meters.toFixed(2)} m`;
  return `${Math.round(meters * 100)} cm`;
}

function prefersReducedMotion() {
  try {
    return Boolean(window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches);
  } catch {
    return false;
  }
}

/**
 * Computes the current courtyard ambient lighting phase from local clock.
 * Only affects a subtle peripheral CSS veil — never touches canvas pigments or exports.
 */
export function computeCourtyardLightPeriod(date = new Date()) {
  const h = date.getHours();
  if (h >= 6 && h < 9) return "dawn";
  if (h >= 17 && h < 20) return "golden";
  if (h >= 22 || h < 5) return "candlelight";
  return "day";
}

export class CourtyardDelightsController {
  constructor(hooks) {
    this.hooks = hooks || {};
    this.sessionStartedMs = Date.now();
    this.lastActivityMs = this.sessionStartedMs;
    this.lastBreezeMs = 0;
    this.lastMoteSpawnMs = 0;
    this.lastSteadyHandMs = 0;

    // Session Atelier Ledger stats (purely local memory, zero network)
    this.stats = {
      strokes: 0,
      worldLength: 0,
      pigmentCounts: new Map(),
      farthestFromOrigin: 0,
      wanderedAwayFromOrigin: false,
      fossilsSpotted: new Set(),
      perfectCircles: 0,
      bestCirclePct: 0,
      landmarksFound: new Set()
    };

    // Landmark discovery memory
    this.shownWhispers = new Set();
    this.fossilWhisperShown = false;
    this.shakeWhisperShown = false;

    // Spray can hard-shake detector state
    this.shakeState = {
      lastX: null,
      lastY: null,
      lastDirX: 0,
      lastDirY: 0,
      reversals: 0,
      windowStartMs: 0,
      cooldownUntilMs: 0
    };

    // Drafting guide brass ratchet state
    this.lastGuideDetent = null;
    this.lastGuideTickMs = 0;

    // Lightweight visual effects painted on #presence-canvas (0 FPS when empty!)
    this.glints = []; // Brass compass glints & mist puffs
    this.mote = null; // Single courtyard firefly or sunlit dust mote
    this.pointerX = -9999;
    this.pointerY = -9999;
    this.hasDrawnAnything = false;

    // Atelier Ledger popover state
    this.colophonClickTimes = [];
    this.ledgerEl = null;
    this.ledgerOpen = false;
    this._onDocPointerDown = null;
    this._onDocKeyDown = null;
  }

  // ---------------------------------------------------------------------------
  // 1. Golden Hour / Candlelight Ambient Veil (pure CSS attribute)
  // ---------------------------------------------------------------------------
  syncCourtyardLight(surfaceTone = "limestone") {
    if (typeof document === "undefined" || !document.body) return;
    const isDarkSurface = surfaceTone === "slate" || surfaceTone === "obsidian" || surfaceTone === "chalkboard";
    const phase = isDarkSurface ? "day" : computeCourtyardLightPeriod();
    if (document.body.dataset.courtyardLight !== phase) {
      document.body.dataset.courtyardLight = phase;
    }
  }

  // ---------------------------------------------------------------------------
  // 2. Landmark Coordinates & Limestone Fossil Discovery (on camera settle)
  // ---------------------------------------------------------------------------
  onCameraSettled(camera, viewW, viewH, opts) {
    const options = opts || {};
    if (!camera || options.inPrivateStudio || options.hasModal) return;
    const cx = Number(camera.centerX) || 0;
    const cy = Number(camera.centerY) || 0;
    const zoom = Number(camera.zoom) || 1;
    const distOrigin = Math.hypot(cx, cy);

    if (distOrigin > this.stats.farthestFromOrigin) {
      this.stats.farthestFromOrigin = distOrigin;
    }
    if (distOrigin > 650) {
      this.stats.wanderedAwayFromOrigin = true;
    }

    // Track visible limestone fossils & whisper on first close-up discovery
    if (zoom >= 0.55 && viewW > 0 && viewH > 0) {
      const halfW = (viewW * 0.5) / zoom;
      const halfH = (viewH * 0.5) / zoom;
      const minSx = Math.floor((cx - halfW) / WALL_SECTOR_SIZE);
      const maxSx = Math.floor((cx + halfW) / WALL_SECTOR_SIZE);
      const minSy = Math.floor((cy - halfH) / WALL_SECTOR_SIZE);
      const maxSy = Math.floor((cy + halfH) / WALL_SECTOR_SIZE);
      if ((maxSx - minSx + 1) * (maxSy - minSy + 1) <= 16) {
        for (let sx = minSx; sx <= maxSx; sx++) {
          for (let sy = minSy; sy <= maxSy; sy++) {
            const fossil = findFossilInSector(sx, sy);
            if (!fossil) continue;
            const inView =
              Math.abs(fossil.worldX - cx) <= halfW * 0.85 &&
              Math.abs(fossil.worldY - cy) <= halfH * 0.85;
            if (!inView) continue;
            this.stats.fossilsSpotted.add(fossil.key);
            if (!this.fossilWhisperShown && zoom >= 0.68 && Math.hypot(fossil.worldX - cx, fossil.worldY - cy) < 280 / zoom) {
              this.fossilWhisperShown = true;
              this._whisper(FOSSIL_WHISPERS[fossil.kind] || FOSSIL_WHISPERS.mason_mark);
              return;
            }
          }
        }
      }
    }

    // Cornerstone (0, 0) return whisper
    if (this.stats.wanderedAwayFromOrigin && distOrigin <= 65 && zoom >= 0.5 && !this.shownWhispers.has("cornerstone")) {
      this.shownWhispers.add("cornerstone");
      this.stats.landmarksFound.add("cornerstone");
      this._whisper("Cornerstone (0, 0) — where the first stone of the courtyard was laid.");
      return;
    }

    // Named poetic coordinate landmarks
    for (const lm of LANDMARK_PLAQUES) {
      if (this.shownWhispers.has(lm.id)) continue;
      if (Math.hypot(cx - lm.x, cy - lm.y) <= lm.radius && zoom >= 0.35) {
        this.shownWhispers.add(lm.id);
        this.stats.landmarksFound.add(lm.id);
        this._whisper(lm.text);
        return;
      }
    }

    // Distance frontier whispers
    if (distOrigin >= 25000 && !this.shownWhispers.has("quiet_horizon")) {
      this.shownWhispers.add("quiet_horizon");
      this.stats.landmarksFound.add("quiet_horizon");
      this._whisper("The Quiet Horizon — out where only the limestone wind travels.");
      return;
    }
    if (distOrigin >= 10000 && !this.shownWhispers.has("far_cloister")) {
      this.shownWhispers.add("far_cloister");
      this.stats.landmarksFound.add("far_cloister");
      this._whisper("The Far Cloister — ten thousand paces from the courtyard center.");
    }
  }

  // ---------------------------------------------------------------------------
  // 3. Courtyard Hourly Bell & Long-Stillness Breeze + Firefly Awakening
  // ---------------------------------------------------------------------------
  onHourChanged() {
    const sessionMs = Date.now() - this.sessionStartedMs;
    if (sessionMs >= 5 * 60 * 1000 && typeof this.hooks.playCourtyardBell === "function") {
      this.hooks.playCourtyardBell();
    }
  }

  tickQuietMoments(opts) {
    const { isDrawing, hasModal, isStrolling, animationsEnabled, viewW, viewH } = opts || {};
    if (typeof document !== "undefined" && document.hidden) return;
    if (isDrawing || hasModal) return;

    const now = Date.now();
    const sessionMs = now - this.sessionStartedMs;
    const idleMs = now - this.lastActivityMs;
    const light = computeCourtyardLightPeriod();

    // Soft courtyard breeze sigh during quiet pauses after 10+ minutes (or during Gallery Stroll)
    const breezeEligible = (sessionMs >= 10 * 60 * 1000 && idleMs >= 35_000) || (isStrolling && sessionMs >= 2 * 60 * 1000);
    if (breezeEligible && now - this.lastBreezeMs >= 12 * 60 * 1000) {
      this.lastBreezeMs = now;
      if (typeof this.hooks.playCourtyardBreeze === "function") {
        this.hooks.playCourtyardBreeze();
      }
    }

    // Tiny courtyard firefly (golden/candlelight) or sunlit dust mote (day) on extended visits
    if (animationsEnabled && !prefersReducedMotion() && !this.mote && viewW > 200 && viewH > 200) {
      const firstDelayMs = light === "candlelight" || light === "golden" ? 3 * 60 * 1000 : 12 * 60 * 1000;
      const cooldownMs = light === "candlelight" || light === "golden" ? 6 * 60 * 1000 : 9 * 60 * 1000;
      if (sessionMs >= firstDelayMs && now - this.lastMoteSpawnMs >= cooldownMs) {
        this.spawnCourtyardMote(viewW, viewH, light);
      }
    }
  }

  // ---------------------------------------------------------------------------
  // 4. Hidden Craft Micro-Interactions (Spray Shake + Brass Ratchet + Ledger)
  // ---------------------------------------------------------------------------
  onPointerHover(clientX, clientY, opts) {
    const { isSprayTool, isDrawing, isPanning, hasModal, animationsEnabled } = opts || {};
    this.pointerX = clientX;
    this.pointerY = clientY;
    this.lastActivityMs = Date.now();

    if (!isSprayTool || isDrawing || isPanning || hasModal) {
      this.shakeState.reversals = 0;
      this.shakeState.lastX = clientX;
      this.shakeState.lastY = clientY;
      return;
    }

    const now = performance.now();
    const st = this.shakeState;
    if (now < st.cooldownUntilMs) {
      st.lastX = clientX;
      st.lastY = clientY;
      return;
    }

    if (st.lastX === null || st.lastY === null) {
      st.lastX = clientX;
      st.lastY = clientY;
      return;
    }

    const dx = clientX - st.lastX;
    const dy = clientY - st.lastY;
    const dist = Math.hypot(dx, dy);
    if (dist < 22) return;

    st.lastX = clientX;
    st.lastY = clientY;

    const dirX = Math.abs(dx) >= Math.abs(dy) ? Math.sign(dx) : 0;
    const dirY = Math.abs(dy) > Math.abs(dx) ? Math.sign(dy) : 0;
    const reversedX = dirX !== 0 && st.lastDirX !== 0 && dirX !== st.lastDirX;
    const reversedY = dirY !== 0 && st.lastDirY !== 0 && dirY !== st.lastDirY;

    if (now - st.windowStartMs > 460) {
      st.reversals = 0;
      st.windowStartMs = now;
    }

    if (reversedX || reversedY) {
      st.reversals += 1;
      if (st.reversals === 1) st.windowStartMs = now;
    }

    if (dirX !== 0) st.lastDirX = dirX;
    if (dirY !== 0) st.lastDirY = dirY;

    if (st.reversals >= 4) {
      st.reversals = 0;
      st.cooldownUntilMs = now + 2600;
      if (typeof this.hooks.playHardCanShake === "function") {
        this.hooks.playHardCanShake();
      }
      if (animationsEnabled && !prefersReducedMotion()) {
        this.spawnMistPuff(clientX, clientY);
      }
      if (!this.shakeWhisperShown) {
        this.shakeWhisperShown = true;
        this._whisper("Freshly shaken — pigment mixed & ready.");
      }
    }
  }

  onGuideRotate(angleDeg, screenX, viewW) {
    const detent = Math.floor((((Number(angleDeg) || 0) % 360) + 360) % 360 / 15);
    const now = performance.now();
    if (this.lastGuideDetent !== null && detent !== this.lastGuideDetent && now - this.lastGuideTickMs >= 38) {
      this.lastGuideTickMs = now;
      const pan = viewW > 1 ? clamp((screenX / viewW) * 2 - 1, -0.75, 0.75) : 0;
      if (typeof this.hooks.playBrassRatchetTick === "function") {
        this.hooks.playBrassRatchetTick(pan);
      }
    }
    this.lastGuideDetent = detent;
  }

  resetGuideRatchet() {
    this.lastGuideDetent = null;
  }

  // ---------------------------------------------------------------------------
  // 5. Perfect Circle & Steady Hand Geometry Check (runs ONCE on stroke finish)
  // ---------------------------------------------------------------------------
  onStrokeFinished(opts) {
    const { xs, ys, colorArgb, usedGuide, usedStencil, animationsEnabled } = opts || {};
    this.lastActivityMs = Date.now();
    if (!Array.isArray(xs) || !Array.isArray(ys) || xs.length < 2) return;

    const count = Math.min(xs.length, ys.length);
    let totalLen = 0;
    for (let i = 1; i < count; i++) {
      totalLen += Math.hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]);
    }

    // Update session Atelier Ledger
    this.stats.strokes += 1;
    this.stats.worldLength += totalLen;
    if (Number.isFinite(Number(colorArgb))) {
      const key = Number(colorArgb) >>> 0;
      this.stats.pigmentCounts.set(key, (this.stats.pigmentCounts.get(key) || 0) + 1);
    }
    if (this.ledgerOpen) {
      this._renderLedgerContents();
    }

    // Only award freehand craft nods when no drafting guide or stencil assisted the stroke
    if (usedGuide || usedStencil) return;

    // A) Freehand Perfect Circle check
    if (count >= 18 && totalLen >= 130) {
      const closeGap = Math.hypot(xs[count - 1] - xs[0], ys[count - 1] - ys[0]);
      // Arc-length weighted centroid so uneven drawing speed doesn't skew center
      let sumW = 0;
      let cx = 0;
      let cy = 0;
      for (let i = 1; i < count; i++) {
        const seg = Math.hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]);
        if (seg <= 0.0001) continue;
        cx += ((xs[i] + xs[i - 1]) * 0.5) * seg;
        cy += ((ys[i] + ys[i - 1]) * 0.5) * seg;
        sumW += seg;
      }
      if (sumW > 1) {
        cx /= sumW;
        cy /= sumW;
        let meanR = 0;
        let totalAngle = 0;
        let prevA = Math.atan2(ys[0] - cy, xs[0] - cx);
        for (let i = 0; i < count; i++) {
          const dx = xs[i] - cx;
          const dy = ys[i] - cy;
          meanR += Math.hypot(dx, dy);
          if (i > 0) {
            let da = Math.atan2(dy, dx) - prevA;
            while (da > Math.PI) da -= Math.PI * 2;
            while (da < -Math.PI) da += Math.PI * 2;
            totalAngle += da;
            prevA = Math.atan2(dy, dx);
          }
        }
        meanR /= count;

        const absTurns = Math.abs(totalAngle) / (Math.PI * 2);
        const closedEnough = closeGap <= Math.max(22, meanR * 0.44);
        const singleLoop = absTurns >= 0.84 && absTurns <= 1.32;

        if (meanR >= 22 && closedEnough && singleLoop) {
          let sqErr = 0;
          for (let i = 0; i < count; i++) {
            const dr = Math.hypot(xs[i] - cx, ys[i] - cy) - meanR;
            sqErr += dr * dr;
          }
          const rmse = Math.sqrt(sqErr / count);
          const circularity = Math.max(0, Math.min(99.9, (1 - rmse / meanR) * 100));
          if (circularity >= 93.5) {
            this.stats.perfectCircles += 1;
            if (circularity > this.stats.bestCirclePct) {
              this.stats.bestCirclePct = circularity;
            }
            if (animationsEnabled && !prefersReducedMotion()) {
              this.spawnBrassGlint(xs[count - 1], ys[count - 1], cx, cy, meanR);
            }
            if (typeof this.hooks.playPerfectCircleChime === "function") {
              this.hooks.playPerfectCircleChime();
            }
            this._whisper(`Steady hand — ${circularity.toFixed(1)}% freehand circle.`);
            if (this.ledgerOpen) this._renderLedgerContents();
            return;
          }
        }
      }
    }

    // B) Unbroken Continuous Line nod (rare, at most once every 5 minutes)
    const now = Date.now();
    if (totalLen >= 1800 && now - this.lastSteadyHandMs >= 5 * 60 * 1000) {
      this.lastSteadyHandMs = now;
      if (animationsEnabled && !prefersReducedMotion()) {
        this.spawnBrassGlint(xs[count - 1], ys[count - 1], null, null, 0);
      }
      if (typeof this.hooks.playPerfectCircleChime === "function") {
        this.hooks.playPerfectCircleChime();
      }
      this._whisper(`Unbroken line — ${formatMeters(totalLen)} in a single breath.`);
    }
  }

  // ---------------------------------------------------------------------------
  // 6. Visual Effects on #presence-canvas (Brass Glint, Mist Puff, Firefly/Mote)
  // ---------------------------------------------------------------------------
  spawnBrassGlint(worldX, worldY, centerX = null, centerY = null, radius = 0) {
    this.glints.push({
      kind: "brass_glint",
      worldX,
      worldY,
      centerX,
      centerY,
      radius,
      startedAtMs: Date.now(),
      durationMs: 1350
    });
    if (this.glints.length > 4) this.glints.shift();
    if (typeof this.hooks.requestOverlayFrame === "function") {
      this.hooks.requestOverlayFrame();
    }
  }

  spawnMistPuff(screenX, screenY) {
    const droplets = [];
    for (let i = 0; i < 8; i++) {
      const a = (i / 8) * Math.PI * 2 + Math.random() * 0.5;
      const spd = 16 + Math.random() * 24;
      droplets.push({ dx: Math.cos(a) * spd, dy: Math.sin(a) * spd, r: 1.1 + Math.random() * 1.4 });
    }
    this.glints.push({
      kind: "mist_puff",
      screenX,
      screenY,
      droplets,
      startedAtMs: Date.now(),
      durationMs: 520
    });
    if (this.glints.length > 4) this.glints.shift();
    if (typeof this.hooks.requestOverlayFrame === "function") {
      this.hooks.requestOverlayFrame();
    }
  }

  spawnCourtyardMote(viewW, viewH, lightPhase = null) {
    const phase = lightPhase || computeCourtyardLightPeriod();
    const isFirefly = phase === "candlelight" || phase === "golden";
    const fromLeft = Math.random() < 0.5;
    const startX = fromLeft ? -14 : viewW + 14;
    const startY = viewH * (0.2 + Math.random() * 0.55);
    const vx = (fromLeft ? 1 : -1) * (26 + Math.random() * 18);
    const vy = (Math.random() - 0.5) * 14;
    const now = Date.now();
    this.lastMoteSpawnMs = now;
    this.mote = {
      isFirefly,
      x: startX,
      y: startY,
      vx,
      vy,
      wobblePhase: Math.random() * Math.PI * 2,
      startedAtMs: now,
      lastTickMs: now,
      durationMs: 6800,
      dartCooldownUntilMs: 0
    };
    if (typeof this.hooks.requestOverlayFrame === "function") {
      this.hooks.requestOverlayFrame();
    }
  }

  hasActiveVisuals(nowMs = Date.now()) {
    this._pruneVisuals(nowMs);
    return this.glints.length > 0 || this.mote !== null;
  }

  _pruneVisuals(nowMs) {
    if (this.glints.length > 0) {
      this.glints = this.glints.filter((g) => nowMs - g.startedAtMs < g.durationMs);
    }
    if (this.mote && nowMs - this.mote.startedAtMs >= this.mote.durationMs) {
      this.mote = null;
    }
  }

  clearVisuals() {
    this.glints = [];
    this.mote = null;
    this.hasDrawnAnything = false;
  }

  renderVisuals(ctx, camera, viewW, viewH, nowMs = Date.now()) {
    this._pruneVisuals(nowMs);
    if (!ctx || (this.glints.length === 0 && !this.mote)) {
      this.hasDrawnAnything = false;
      return false;
    }

    const halfW = viewW * 0.5;
    const halfH = viewH * 0.5;

    // 1. Render Brass Compass Glints & Spray Mist Puffs
    for (const g of this.glints) {
      const t = clamp((nowMs - g.startedAtMs) / g.durationMs, 0, 1);
      if (g.kind === "brass_glint") {
        const sx = halfW + (g.worldX - camera.centerX) * camera.zoom;
        const sy = halfH + (g.worldY - camera.centerY) * camera.zoom;
        const alpha = t < 0.2 ? t / 0.2 : Math.pow(1 - (t - 0.2) / 0.8, 1.5);

        ctx.save();
        // Expanding gossamer brass ring at stroke endpoint
        const ringR = 5 + easeOutCubic(t) * 28;
        ctx.strokeStyle = `rgba(182, 141, 64, ${(alpha * 0.62).toFixed(3)})`;
        ctx.lineWidth = 1.4;
        ctx.beginPath();
        ctx.arc(sx, sy, ringR, 0, Math.PI * 2);
        ctx.stroke();

        // Subtle dashed ideal-circle echo when awarded for a freehand circle
        if (g.centerX !== null && g.centerY !== null && g.radius > 10) {
          const csx = halfW + (g.centerX - camera.centerX) * camera.zoom;
          const csy = halfH + (g.centerY - camera.centerY) * camera.zoom;
          const screenR = g.radius * camera.zoom;
          ctx.setLineDash([4, 5]);
          ctx.strokeStyle = `rgba(182, 141, 64, ${(alpha * 0.34).toFixed(3)})`;
          ctx.lineWidth = 1.15;
          ctx.beginPath();
          ctx.arc(csx, csy, screenR, 0, Math.PI * 2);
          ctx.stroke();
          ctx.setLineDash([]);
        }

        // Crisp 4-point antique brass star glint
        const starR = 11 * (0.45 + Math.sin(Math.min(1, t * 1.4) * Math.PI) * 0.85);
        ctx.translate(sx, sy);
        ctx.rotate(t * 0.55);
        ctx.fillStyle = `rgba(246, 241, 230, ${(alpha * 0.92).toFixed(3)})`;
        ctx.strokeStyle = `rgba(182, 141, 64, ${(alpha * 0.95).toFixed(3)})`;
        ctx.lineWidth = 1.1;
        ctx.beginPath();
        for (let i = 0; i < 8; i++) {
          const a = (i * Math.PI) / 4;
          const r = i % 2 === 0 ? starR : starR * 0.24;
          const px = Math.cos(a) * r;
          const py = Math.sin(a) * r;
          if (i === 0) ctx.moveTo(px, py);
          else ctx.lineTo(px, py);
        }
        ctx.closePath();
        ctx.fill();
        ctx.stroke();
        ctx.restore();
      } else if (g.kind === "mist_puff") {
        const ease = easeOutCubic(t);
        const alpha = (1 - t) * 0.52;
        ctx.save();
        for (const d of g.droplets) {
          const px = g.screenX + d.dx * ease;
          const py = g.screenY + d.dy * ease;
          ctx.fillStyle = `rgba(182, 141, 64, ${alpha.toFixed(3)})`;
          ctx.beginPath();
          ctx.arc(px, py, d.r * (1 - t * 0.35), 0, Math.PI * 2);
          ctx.fill();
        }
        ctx.restore();
      }
    }

    // 2. Render Courtyard Firefly / Sunlit Dust Mote
    if (this.mote) {
      const m = this.mote;
      const dtSec = Math.min(0.08, Math.max(0.004, (nowMs - m.lastTickMs) / 1000));
      m.lastTickMs = nowMs;

      // Gently dart away if pointer approaches
      const distPtr = Math.hypot(m.x - this.pointerX, m.y - this.pointerY);
      if (distPtr < 92 && distPtr > 1 && nowMs > m.dartCooldownUntilMs) {
        const push = 95;
        m.vx = ((m.x - this.pointerX) / distPtr) * push;
        m.vy = ((m.y - this.pointerY) / distPtr) * push - 20;
        m.dartCooldownUntilMs = nowMs + 420;
      }

      // Soft aerodynamic damping back toward gentle drift
      m.vx *= Math.pow(0.86, dtSec * 10);
      m.vy *= Math.pow(0.86, dtSec * 10);
      if (Math.abs(m.vx) < 18) m.vx += (m.vx >= 0 ? 1 : -1) * 14 * dtSec;

      const ageSec = (nowMs - m.startedAtMs) / 1000;
      m.x += m.vx * dtSec;
      m.y += (m.vy + Math.sin(ageSec * 2.4 + m.wobblePhase) * 18) * dtSec;

      const lifeT = clamp((nowMs - m.startedAtMs) / m.durationMs, 0, 1);
      const fadeIn = clamp(lifeT / 0.14, 0, 1);
      const fadeOut = lifeT > 0.78 ? clamp((1 - lifeT) / 0.22, 0, 1) : 1;
      const pulse = 0.65 + 0.35 * Math.sin(ageSec * (m.isFirefly ? 4.4 : 2.6) + m.wobblePhase);
      const alpha = fadeIn * fadeOut * pulse;

      if (alpha > 0.01) {
        ctx.save();
        if (m.isFirefly) {
          // Warm golden courtyard firefly glow
          const glow = ctx.createRadialGradient(m.x, m.y, 0.5, m.x, m.y, 13);
          glow.addColorStop(0, `rgba(255, 236, 158, ${(alpha * 0.92).toFixed(3)})`);
          glow.addColorStop(0.4, `rgba(218, 169, 72, ${(alpha * 0.38).toFixed(3)})`);
          glow.addColorStop(1, "rgba(218, 169, 72, 0)");
          ctx.fillStyle = glow;
          ctx.beginPath();
          ctx.arc(m.x, m.y, 13, 0, Math.PI * 2);
          ctx.fill();

          ctx.fillStyle = `rgba(255, 250, 224, ${(alpha * 0.95).toFixed(3)})`;
          ctx.beginPath();
          ctx.arc(m.x, m.y, 2.0, 0, Math.PI * 2);
          ctx.fill();
        } else {
          // Sunlit pearlescent limestone dust mote
          const glow = ctx.createRadialGradient(m.x, m.y, 0.4, m.x, m.y, 9);
          glow.addColorStop(0, `rgba(255, 251, 240, ${(alpha * 0.86).toFixed(3)})`);
          glow.addColorStop(0.55, `rgba(208, 174, 108, ${(alpha * 0.28).toFixed(3)})`);
          glow.addColorStop(1, "rgba(208, 174, 108, 0)");
          ctx.fillStyle = glow;
          ctx.beginPath();
          ctx.arc(m.x, m.y, 9, 0, Math.PI * 2);
          ctx.fill();

          ctx.fillStyle = `rgba(255, 253, 246, ${(alpha * 0.9).toFixed(3)})`;
          ctx.beginPath();
          ctx.arc(m.x, m.y, 1.45, 0, Math.PI * 2);
          ctx.fill();
        }
        ctx.restore();
      }
    }

    this.hasDrawnAnything = true;
    return true;
  }

  // ---------------------------------------------------------------------------
  // 7. Colophon Secret — 5 Clicks Reveals "The Atelier Ledger"
  // ---------------------------------------------------------------------------
  bindColophonLedger(colophonEl) {
    if (!colophonEl || colophonEl.dataset.ledgerBound === "1") return;
    colophonEl.dataset.ledgerBound = "1";
    colophonEl.addEventListener("click", (e) => {
      // Never intercept clicks on the Steltz Design link
      if (e.target && e.target.closest && e.target.closest("a")) return;
      const now = Date.now();
      this.colophonClickTimes.push(now);
      this.colophonClickTimes = this.colophonClickTimes.filter((t) => now - t <= 3500);
      if (this.colophonClickTimes.length >= 5) {
        this.colophonClickTimes = [];
        this.toggleAtelierLedger(colophonEl);
      }
    });
  }

  toggleAtelierLedger(anchorEl) {
    if (this.ledgerOpen) {
      this.closeAtelierLedger();
      return;
    }
    this.openAtelierLedger(anchorEl);
  }

  openAtelierLedger(anchorEl) {
    if (typeof document === "undefined") return;
    if (!this.ledgerEl) {
      const card = document.createElement("aside");
      card.id = "atelier-ledger-popover";
      card.className = "atelier-ledger-popover";
      card.setAttribute("role", "dialog");
      card.setAttribute("aria-label", "Atelier Session Ledger");
      document.body.appendChild(card);
      this.ledgerEl = card;
    }
    this.ledgerOpen = true;
    this._renderLedgerContents();
    this.ledgerEl.classList.add("open");

    if (typeof this.hooks.playStudioTick === "function") {
      this.hooks.playStudioTick();
    }
    // Bonus subtle delight: wake a courtyard firefly/mote the first time the ledger is discovered!
    if (!this.mote && typeof this.hooks.getViewportSize === "function" && !prefersReducedMotion()) {
      const { w, h, animationsEnabled } = this.hooks.getViewportSize();
      if (animationsEnabled && w > 200 && h > 200) {
        this.spawnCourtyardMote(w, h);
      }
    }

    this._onDocPointerDown = (ev) => {
      if (!this.ledgerEl) return;
      if (this.ledgerEl.contains(ev.target) || (anchorEl && anchorEl.contains(ev.target))) return;
      this.closeAtelierLedger();
    };
    this._onDocKeyDown = (ev) => {
      if (ev.key === "Escape") this.closeAtelierLedger();
    };
    document.addEventListener("pointerdown", this._onDocPointerDown, true);
    document.addEventListener("keydown", this._onDocKeyDown, true);
  }

  closeAtelierLedger() {
    this.ledgerOpen = false;
    if (this.ledgerEl) {
      this.ledgerEl.classList.remove("open");
    }
    if (this._onDocPointerDown) {
      document.removeEventListener("pointerdown", this._onDocPointerDown, true);
      this._onDocPointerDown = null;
    }
    if (this._onDocKeyDown) {
      document.removeEventListener("keydown", this._onDocKeyDown, true);
      this._onDocKeyDown = null;
    }
  }

  _favoritePigment() {
    let bestArgb = null;
    let bestCount = 0;
    for (const [argb, count] of this.stats.pigmentCounts.entries()) {
      if (count > bestCount) {
        bestCount = count;
        bestArgb = argb;
      }
    }
    if (bestArgb === null) return null;
    return {
      hex: argbToHex(bestArgb),
      name: pigmentNameForArgb(bestArgb)
    };
  }

  _renderLedgerContents() {
    if (!this.ledgerEl) return;
    const elapsed = formatDurationShort(Date.now() - this.sessionStartedMs);
    const fav = this._favoritePigment();
    const light = computeCourtyardLightPeriod();
    const lightLabels = {
      dawn: "Dawn Light",
      day: "Sunlit Limestone",
      golden: "Golden Hour",
      candlelight: "Candlelight"
    };

    this.ledgerEl.replaceChildren();

    const header = document.createElement("div");
    header.className = "atelier-ledger-head";

    const titleWrap = document.createElement("div");
    const kicker = document.createElement("div");
    kicker.className = "atelier-ledger-kicker";
    kicker.textContent = "SECRET COURTYARD LEDGER";
    const title = document.createElement("div");
    title.className = "atelier-ledger-title";
    title.textContent = "Session Field Notes";
    titleWrap.append(kicker, title);

    const closeBtn = document.createElement("button");
    closeBtn.type = "button";
    closeBtn.className = "atelier-ledger-close";
    closeBtn.setAttribute("aria-label", "Close Atelier Ledger");
    closeBtn.textContent = "×";
    closeBtn.addEventListener("click", () => this.closeAtelierLedger());
    header.append(titleWrap, closeBtn);

    const list = document.createElement("dl");
    list.className = "atelier-ledger-rows";

    const addRow = (label, valueText, swatchHex = null) => {
      const row = document.createElement("div");
      row.className = "atelier-ledger-row";
      const dt = document.createElement("dt");
      dt.textContent = label;
      const dd = document.createElement("dd");
      if (swatchHex) {
        const dot = document.createElement("span");
        dot.className = "atelier-ledger-swatch";
        dot.style.background = swatchHex;
        dd.appendChild(dot);
      }
      const span = document.createElement("span");
      span.textContent = valueText;
      dd.appendChild(span);
      row.append(dt, dd);
      list.appendChild(row);
    };

    addRow("Time in courtyard", elapsed);
    addRow("Courtyard light", lightLabels[light] || "Sunlit Limestone");
    addRow("Strokes laid", `${this.stats.strokes} (${formatMeters(this.stats.worldLength)})`);
    addRow("Favorite pigment", fav ? fav.name : "None yet", fav ? fav.hex : null);
    addRow("Farthest wandered", `${Math.round(this.stats.farthestFromOrigin).toLocaleString()} paces`);
    addRow(
      "Stone fossils spotted",
      this.stats.fossilsSpotted.size > 0 ? `${this.stats.fossilsSpotted.size} relief${this.stats.fossilsSpotted.size === 1 ? "" : "s"}` : "Explore & zoom in"
    );
    if (this.stats.perfectCircles > 0) {
      addRow("Freehand circles", `${this.stats.perfectCircles} (best ${this.stats.bestCirclePct.toFixed(1)}%)`);
    }

    const foot = document.createElement("div");
    foot.className = "atelier-ledger-foot";
    foot.textContent = "Try shaking a spray can, spinning a compass, or wandering to (314, 159).";

    this.ledgerEl.append(header, list, foot);
  }

  _whisper(text) {
    if (typeof this.hooks.showWhisper === "function") {
      this.hooks.showWhisper(text);
    }
  }
}
