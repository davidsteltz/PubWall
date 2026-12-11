/**
 * Zero-cost stroke-driven nearby presence ("Floating Nibs") for PubWall Web.
 *
 * Piggybacks 100% on live remote strokes already received by the existing
 * Firestore delta stream — zero extra reads, zero extra writes, and zero
 * wall tile rebaking. Runs on a dedicated transparent overlay canvas and
 * drops to 0 FPS the moment the last floating nib fades out.
 */

const MAX_ACTIVE_NIBS = 8;
const MAX_EDGE_HINTS = 3;
const NIB_TTL_MS = 18_000;
const GLIDE_IN_MS = 160;
const FADE_IN_MS = 180;
const FADE_OUT_MS = 2_600;
const RIPPLE_MS = 1_150;
const MAX_PATH_SAMPLES = 16;

function argbToCssRgb(argb) {
  const raw = Number(argb);
  if (!Number.isFinite(raw)) return "rgb(184, 74, 50)";
  const n = raw >>> 0;
  const r = (n >>> 16) & 255;
  const g = (n >>> 8) & 255;
  const b = n & 255;
  return `rgb(${r}, ${g}, ${b})`;
}

function argbToCssRgba(argb, alpha) {
  const raw = Number(argb);
  const a = Math.max(0, Math.min(1, alpha));
  if (!Number.isFinite(raw)) return `rgba(184, 74, 50, ${a.toFixed(3)})`;
  const n = raw >>> 0;
  const r = (n >>> 16) & 255;
  const g = (n >>> 8) & 255;
  const b = n & 255;
  return `rgba(${r}, ${g}, ${b}, ${a.toFixed(3)})`;
}

function clamp(v, lo, hi) {
  return Math.max(lo, Math.min(hi, v));
}

function easeOutCubic(t) {
  const inv = 1 - clamp(t, 0, 1);
  return 1 - inv * inv * inv;
}

function sampleStrokePolyline(stroke) {
  const xs = Array.isArray(stroke?.pointsX) ? stroke.pointsX : (Array.isArray(stroke?.xs) ? stroke.xs : []);
  const ys = Array.isArray(stroke?.pointsY) ? stroke.pointsY : (Array.isArray(stroke?.ys) ? stroke.ys : []);
  const count = Math.min(xs.length, ys.length);
  if (count === 0) {
    const cx = ((Number(stroke?.minX) || 0) + (Number(stroke?.maxX) || 0)) * 0.5;
    const cy = ((Number(stroke?.minY) || 0) + (Number(stroke?.maxY) || 0)) * 0.5;
    return { points: [{ x: cx, y: cy }], cumLens: [0], totalLen: 0 };
  }
  const points = [];
  if (count <= MAX_PATH_SAMPLES) {
    for (let i = 0; i < count; i++) {
      points.push({ x: Number(xs[i]) || 0, y: Number(ys[i]) || 0 });
    }
  } else {
    const step = (count - 1) / (MAX_PATH_SAMPLES - 1);
    for (let i = 0; i < MAX_PATH_SAMPLES; i++) {
      const idx = Math.min(count - 1, Math.round(i * step));
      points.push({ x: Number(xs[idx]) || 0, y: Number(ys[idx]) || 0 });
    }
  }
  const cumLens = [0];
  let totalLen = 0;
  for (let i = 1; i < points.length; i++) {
    const d = Math.hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y);
    totalLen += d;
    cumLens.push(totalLen);
  }
  return { points, cumLens, totalLen };
}

function pointAtFraction(points, cumLens, totalLen, frac) {
  if (points.length <= 1 || totalLen <= 0.001) {
    const p = points[points.length - 1] || { x: 0, y: 0 };
    return { x: p.x, y: p.y, dx: 1, dy: 0 };
  }
  const target = clamp(frac, 0, 1) * totalLen;
  for (let i = 1; i < points.length; i++) {
    if (cumLens[i] >= target || i === points.length - 1) {
      const segLen = Math.max(0.0001, cumLens[i] - cumLens[i - 1]);
      const t = clamp((target - cumLens[i - 1]) / segLen, 0, 1);
      const a = points[i - 1];
      const b = points[i];
      return {
        x: a.x + (b.x - a.x) * t,
        y: a.y + (b.y - a.y) * t,
        dx: b.x - a.x,
        dy: b.y - a.y
      };
    }
  }
  const last = points[points.length - 1];
  return { x: last.x, y: last.y, dx: 1, dy: 0 };
}

function toolCategory(toolId) {
  const id = String(toolId || "");
  if (id.startsWith("spray_")) return "spray";
  if (id === "gouache_paint" || id === "sumi_brush" || id === "chalk_pastel" || id === "stone_scratch") return "brush";
  return "nib";
}

function truncateName(name, maxLen = 16) {
  const clean = String(name || "Artist").trim() || "Artist";
  return clean.length > maxLen ? `${clean.slice(0, maxLen - 1)}…` : clean;
}

function drawRoundedRectPath(ctx, x, y, w, h, r) {
  const rad = Math.min(r, w * 0.5, h * 0.5);
  ctx.beginPath();
  ctx.moveTo(x + rad, y);
  ctx.arcTo(x + w, y, x + w, y + h, rad);
  ctx.arcTo(x + w, y + h, x, y + h, rad);
  ctx.arcTo(x, y + h, x, y, rad);
  ctx.arcTo(x, y, x + w, y, rad);
  ctx.closePath();
}

function drawFloatingNibVector(ctx, sx, sy, category, colorArgb, swayRad, alpha, bobY) {
  const cssColor = argbToCssRgb(colorArgb);
  ctx.save();
  ctx.globalAlpha = alpha;
  ctx.translate(sx, sy + bobY);

  // Tiny soft drop shadow under tip
  ctx.fillStyle = "rgba(35, 29, 25, 0.16)";
  ctx.beginPath();
  ctx.ellipse(2, 3, 5.5, 2.6, 0, 0, Math.PI * 2);
  ctx.fill();

  // Pigment bead right on the active contact tip
  ctx.fillStyle = cssColor;
  ctx.beginPath();
  ctx.arc(0, 0, category === "spray" ? 3.5 : 2.8, 0, Math.PI * 2);
  ctx.fill();

  // Tilt tool body naturally like an artist's hand (-36 deg + subtle motion sway)
  ctx.rotate(-0.64 + swayRad);

  if (category === "spray") {
    // Minimalist spray mist halo + artisanal nozzle cap
    ctx.fillStyle = argbToCssRgba(colorArgb, 0.24);
    ctx.beginPath();
    ctx.arc(0, -1, 8.5, 0, Math.PI * 2);
    ctx.fill();

    // Nozzle body
    drawRoundedRectPath(ctx, -4.5, -16, 9, 12, 3);
    ctx.fillStyle = "#FAF6F0";
    ctx.fill();
    ctx.lineWidth = 1.4;
    ctx.strokeStyle = "#2E241F";
    ctx.stroke();

    // Colored nozzle dot
    ctx.fillStyle = cssColor;
    ctx.beginPath();
    ctx.arc(0, -10, 2.3, 0, Math.PI * 2);
    ctx.fill();
  } else if (category === "brush") {
    // Sculpted pigment-dipped bristles + brass ferrule + warm wood shaft
    ctx.beginPath();
    ctx.moveTo(0, 0);
    ctx.quadraticCurveTo(-4.8, -5.5, -3.6, -10.5);
    ctx.lineTo(3.6, -10.5);
    ctx.quadraticCurveTo(4.8, -5.5, 0, 0);
    ctx.closePath();
    ctx.fillStyle = cssColor;
    ctx.fill();
    ctx.lineWidth = 1.25;
    ctx.strokeStyle = "#2E241F";
    ctx.stroke();

    // Brass ferrule
    ctx.fillStyle = "#D4A14E";
    ctx.fillRect(-3.6, -15.5, 7.2, 5.2);
    ctx.strokeRect(-3.6, -15.5, 7.2, 5.2);

    // Warm espresso handle stub
    drawRoundedRectPath(ctx, -2.9, -24, 5.8, 9, 2);
    ctx.fillStyle = "#4A3B33";
    ctx.fill();
    ctx.stroke();
  } else {
    // Artisanal fountain-pen / calligraphy nib
    ctx.beginPath();
    ctx.moveTo(0, 0);
    ctx.lineTo(-5.2, -10.5);
    ctx.lineTo(-3.2, -19.5);
    ctx.lineTo(3.2, -19.5);
    ctx.lineTo(5.2, -10.5);
    ctx.closePath();
    ctx.fillStyle = "#FAF6F0";
    ctx.fill();
    ctx.lineWidth = 1.35;
    ctx.strokeStyle = "#2E241F";
    ctx.stroke();

    // Center ink slit + breather hole tinted in artist's active pigment
    ctx.beginPath();
    ctx.moveTo(0, -1.5);
    ctx.lineTo(0, -11.5);
    ctx.strokeStyle = cssColor;
    ctx.lineWidth = 1.4;
    ctx.stroke();

    ctx.fillStyle = cssColor;
    ctx.beginPath();
    ctx.arc(0, -12, 1.8, 0, Math.PI * 2);
    ctx.fill();

    // Brass collar band
    ctx.fillStyle = "#C98E34";
    ctx.fillRect(-3.5, -21.5, 7, 2.8);
  }

  ctx.restore();
}

function drawArtistNamePill(ctx, sx, sy, authorName, colorArgb, alpha, bobY) {
  ctx.save();
  ctx.globalAlpha = alpha * 0.96;
  ctx.font = '600 11px -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif';
  const label = truncateName(authorName, 16);
  const textW = ctx.measureText(label).width;
  const padL = 17;
  const padR = 8;
  const pillW = Math.ceil(textW + padL + padR);
  const pillH = 21;
  const px = Math.round(sx + 12);
  const py = Math.round(sy + 7 + bobY);

  // Subtle drop shadow
  ctx.shadowColor = "rgba(35, 29, 25, 0.16)";
  ctx.shadowBlur = 6;
  ctx.shadowOffsetY = 2;

  drawRoundedRectPath(ctx, px, py, pillW, pillH, 999);
  ctx.fillStyle = "rgba(250, 246, 240, 0.94)";
  ctx.fill();

  ctx.shadowColor = "transparent";
  ctx.lineWidth = 1;
  ctx.strokeStyle = "rgba(46, 36, 31, 0.16)";
  ctx.stroke();

  // Pigment dot
  ctx.fillStyle = argbToCssRgb(colorArgb);
  ctx.beginPath();
  ctx.arc(px + 9, py + pillH * 0.5, 3.2, 0, Math.PI * 2);
  ctx.fill();

  // Name
  ctx.fillStyle = "#2E241F";
  ctx.textBaseline = "middle";
  ctx.fillText(label, px + padL, py + pillH * 0.5 + 0.5);
  ctx.restore();
}

export class PresenceNibOverlay {
  constructor() {
    this.nibs = new Map(); // artistKey -> nib record
    this.edgeButtons = new Map(); // artistKey -> HTMLButtonElement
    this.hasDrawnAnything = false;
  }

  hasActiveNibs() {
    return this.nibs.size > 0;
  }

  clear(ctx = null, viewW = 0, viewH = 0, edgeLayerEl = null) {
    this.nibs.clear();
    if (ctx && this.hasDrawnAnything && viewW > 0 && viewH > 0) {
      ctx.clearRect(0, 0, viewW, viewH);
    }
    this.hasDrawnAnything = false;
    if (edgeLayerEl) {
      this._syncEdgeHints(edgeLayerEl, [], null);
    }
  }

  ingestStrokes(strokes, nowMs = Date.now(), sanitizeName = null) {
    if (!Array.isArray(strokes) || strokes.length === 0) return false;
    this.prune(nowMs);
    let addedAny = false;

    for (const s of strokes) {
      if (!s || !s.id) continue;
      const artistKey = String(s.userId || s.authorName || s.id);
      const authorName = typeof sanitizeName === "function"
        ? sanitizeName(s.authorName, "Artist")
        : String(s.authorName || "Artist").trim() || "Artist";
      const { points, cumLens, totalLen } = sampleStrokePolyline(s);
      const startPt = points[0];
      const endPt = points[points.length - 1];
      const existing = this.nibs.get(artistKey);

      let fromX = startPt.x;
      let fromY = startPt.y;
      let glideMs = 0;
      if (existing) {
        const cur = this.evaluateNib(existing, nowMs);
        const jumpDist = Math.hypot(startPt.x - cur.worldX, startPt.y - cur.worldY);
        if (jumpDist > 4 && jumpDist < 4200) {
          fromX = cur.worldX;
          fromY = cur.worldY;
          glideMs = GLIDE_IN_MS;
        }
      }

      const traceDurationMs = clamp(320 + totalLen * 0.42, 340, 760);
      this.nibs.set(artistKey, {
        artistKey,
        authorName,
        colorArgb: Number.isFinite(Number(s.colorArgb)) ? Number(s.colorArgb) : 0xffb84a32,
        category: toolCategory(s.toolId),
        points,
        cumLens,
        totalLen,
        fromX,
        fromY,
        endX: endPt.x,
        endY: endPt.y,
        startedAtMs: nowMs,
        glideMs,
        traceDurationMs
      });
      addedAny = true;
    }

    // Keep at most MAX_ACTIVE_NIBS most-recently-active artists
    if (this.nibs.size > MAX_ACTIVE_NIBS) {
      const sorted = [...this.nibs.values()].sort((a, b) => b.startedAtMs - a.startedAtMs);
      this.nibs.clear();
      for (let i = 0; i < MAX_ACTIVE_NIBS; i++) {
        this.nibs.set(sorted[i].artistKey, sorted[i]);
      }
    }
    return addedAny;
  }

  prune(nowMs = Date.now()) {
    for (const [key, nib] of this.nibs) {
      if (nowMs - nib.startedAtMs >= NIB_TTL_MS) {
        this.nibs.delete(key);
      }
    }
    return this.nibs.size > 0;
  }

  needsHighFps(nowMs = Date.now()) {
    for (const nib of this.nibs.values()) {
      const age = nowMs - nib.startedAtMs;
      const activeWindow = nib.glideMs + nib.traceDurationMs + RIPPLE_MS;
      if (age <= activeWindow || age >= NIB_TTL_MS - FADE_OUT_MS) {
        return true;
      }
    }
    return false;
  }

  evaluateNib(nib, nowMs) {
    const age = Math.max(0, nowMs - nib.startedAtMs);
    const fadeIn = clamp(age / FADE_IN_MS, 0, 1);
    const fadeOut = age > NIB_TTL_MS - FADE_OUT_MS
      ? clamp((NIB_TTL_MS - age) / FADE_OUT_MS, 0, 1)
      : 1;
    const alpha = fadeIn * fadeOut;

    let worldX = nib.endX;
    let worldY = nib.endY;
    let swayRad = 0;
    let rippleProgress = -1;
    let bobY = 0;

    if (nib.glideMs > 0 && age < nib.glideMs) {
      const t = easeOutCubic(age / nib.glideMs);
      const startPt = nib.points[0];
      worldX = nib.fromX + (startPt.x - nib.fromX) * t;
      worldY = nib.fromY + (startPt.y - nib.fromY) * t;
      swayRad = Math.sin(t * Math.PI) * 0.14;
    } else if (age < nib.glideMs + nib.traceDurationMs) {
      const t = (age - nib.glideMs) / nib.traceDurationMs;
      const sample = pointAtFraction(nib.points, nib.cumLens, nib.totalLen, easeOutCubic(t));
      worldX = sample.x;
      worldY = sample.y;
      swayRad = clamp(sample.dx * 0.008, -0.18, 0.18);
    } else {
      const restAge = age - (nib.glideMs + nib.traceDurationMs);
      if (restAge < RIPPLE_MS) {
        rippleProgress = restAge / RIPPLE_MS;
      }
      bobY = Math.sin(restAge * 0.0032) * 1.8;
    }

    return { worldX, worldY, swayRad, alpha, rippleProgress, bobY };
  }

  render(ctx, edgeLayerEl, camera, viewW, viewH, nowMs, onJumpToWorld) {
    const alive = this.prune(nowMs);
    if (!alive) {
      if (this.hasDrawnAnything && ctx) {
        ctx.clearRect(0, 0, viewW, viewH);
        this.hasDrawnAnything = false;
      }
      if (edgeLayerEl) this._syncEdgeHints(edgeLayerEl, [], onJumpToWorld);
      return false;
    }

    if (ctx) {
      ctx.clearRect(0, 0, viewW, viewH);
    }

    const halfW = viewW * 0.5;
    const halfH = viewH * 0.5;
    const offscreenCandidates = [];
    const safeTop = 76;
    const safeBottom = Math.max(safeTop + 40, viewH - 122);
    const safeLeft = 18;
    const safeRight = Math.max(safeLeft + 40, viewW - 18);

    // Draw oldest first so newest artist appears cleanly on top
    const ordered = [...this.nibs.values()].sort((a, b) => a.startedAtMs - b.startedAtMs);
    for (const nib of ordered) {
      const ev = this.evaluateNib(nib, nowMs);
      if (ev.alpha <= 0.01) continue;

      const sx = halfW + (ev.worldX - camera.centerX) * camera.zoom;
      const sy = halfH + (ev.worldY - camera.centerY) * camera.zoom;
      const onScreen = sx >= -24 && sx <= viewW + 24 && sy >= -24 && sy <= viewH + 24;

      if (onScreen && ctx) {
        // Soft expanding arrival pigment ring when the nib finishes tracing
        if (ev.rippleProgress >= 0 && ev.rippleProgress < 1) {
          const r = 4 + easeOutCubic(ev.rippleProgress) * 18;
          const rAlpha = (1 - ev.rippleProgress) * 0.45 * ev.alpha;
          ctx.save();
          ctx.beginPath();
          ctx.arc(sx, sy, r, 0, Math.PI * 2);
          ctx.strokeStyle = argbToCssRgba(nib.colorArgb, rAlpha);
          ctx.lineWidth = 1.6;
          ctx.stroke();
          ctx.restore();
        }

        drawFloatingNibVector(ctx, sx, sy, nib.category, nib.colorArgb, ev.swayRad, ev.alpha, ev.bobY);
        drawArtistNamePill(ctx, sx, sy, nib.authorName, nib.colorArgb, ev.alpha, ev.bobY);
        this.hasDrawnAnything = true;
      } else if (!onScreen) {
        const dx = sx - halfW;
        const dy = sy - halfH;
        const angleRad = Math.atan2(dy, dx);
        // Project ray from viewport center onto safe inner box
        const maxDx = (safeRight - safeLeft) * 0.5;
        const maxDy = (safeBottom - safeTop) * 0.5;
        const centerX = (safeLeft + safeRight) * 0.5;
        const centerY = (safeTop + safeBottom) * 0.5;
        const scaleX = Math.abs(dx) > 0.001 ? maxDx / Math.abs(dx) : Infinity;
        const scaleY = Math.abs(dy) > 0.001 ? maxDy / Math.abs(dy) : Infinity;
        const scale = Math.min(scaleX, scaleY);
        const edgeX = clamp(centerX + dx * scale, safeLeft + 46, safeRight - 46);
        const edgeY = clamp(centerY + dy * scale, safeTop + 16, safeBottom - 16);

        offscreenCandidates.push({
          artistKey: nib.artistKey,
          authorName: truncateName(nib.authorName, 14),
          colorCss: argbToCssRgb(nib.colorArgb),
          edgeX,
          edgeY,
          angleDeg: Math.round((angleRad * 180) / Math.PI),
          alpha: ev.alpha,
          targetX: nib.endX,
          targetY: nib.endY,
          startedAtMs: nib.startedAtMs
        });
      }
    }

    if (edgeLayerEl) {
      offscreenCandidates.sort((a, b) => b.startedAtMs - a.startedAtMs);
      this._syncEdgeHints(edgeLayerEl, offscreenCandidates.slice(0, MAX_EDGE_HINTS), onJumpToWorld);
    }

    return true;
  }

  _syncEdgeHints(edgeLayerEl, hints, onJumpToWorld) {
    const wantedKeys = new Set(hints.map((h) => h.artistKey));

    // Remove buttons that are no longer offscreen/active
    for (const [key, btn] of this.edgeButtons) {
      if (!wantedKeys.has(key)) {
        btn.remove();
        this.edgeButtons.delete(key);
      }
    }

    for (const h of hints) {
      let btn = this.edgeButtons.get(h.artistKey);
      if (!btn) {
        btn = document.createElement("button");
        btn.type = "button";
        btn.className = "presence-edge-hint";
        btn.innerHTML =
          '<span class="presence-edge-arrow" aria-hidden="true">▸</span>' +
          '<span class="presence-edge-dot" aria-hidden="true"></span>' +
          '<span class="presence-edge-name"></span>';
        btn.addEventListener("click", (e) => {
          e.stopPropagation();
          const tx = Number(btn.dataset.tx);
          const ty = Number(btn.dataset.ty);
          if (typeof onJumpToWorld === "function" && Number.isFinite(tx) && Number.isFinite(ty)) {
            onJumpToWorld(tx, ty);
          }
        });
        edgeLayerEl.appendChild(btn);
        this.edgeButtons.set(h.artistKey, btn);
      }

      btn.dataset.tx = String(h.targetX);
      btn.dataset.ty = String(h.targetY);
      btn.style.transform = `translate3d(${Math.round(h.edgeX)}px, ${Math.round(h.edgeY)}px, 0) translate(-50%, -50%)`;
      btn.style.opacity = h.alpha.toFixed(2);
      btn.setAttribute("aria-label", `Jump to ${h.authorName} drawing nearby`);

      const arrow = btn.querySelector(".presence-edge-arrow");
      const dot = btn.querySelector(".presence-edge-dot");
      const label = btn.querySelector(".presence-edge-name");
      if (arrow) arrow.style.transform = `rotate(${h.angleDeg}deg)`;
      if (dot) dot.style.background = h.colorCss;
      if (label && label.textContent !== h.authorName) label.textContent = h.authorName;
    }
  }
}
