// Context-aware mouse wheel & trackpad gesture engine for PubWall™ Web.
// Pure, zero-dependency module reused by app.js and unit-tested directly in Node.

export const MIN_BRUSH_OPACITY = 0.15;
export const MAX_BRUSH_OPACITY = 1.0;
export const OPACITY_WHEEL_STEP = 0.05;

const LINE_HEIGHT_PX = 16;
const GESTURE_IDLE_RESET_MS = 180;
const SIZE_ACCUM_THRESHOLD_PX = 44;
const OPACITY_ACCUM_THRESHOLD_PX = 48;
const MAX_STEPS_PER_EVENT = 2;

/**
 * Normalize DOM WheelEvent deltas across deltaMode (pixel / line / page)
 * into CSS pixel units so hardware and browsers behave consistently.
 */
export function normalizeWheelDeltas(event, viewportHeight = 800) {
  let dx = Number(event?.deltaX) || 0;
  let dy = Number(event?.deltaY) || 0;
  const mode = Number(event?.deltaMode) || 0;
  if (mode === 1) {
    dx *= LINE_HEIGHT_PX;
    dy *= LINE_HEIGHT_PX;
  } else if (mode === 2) {
    const pagePx = Math.max(300, (Number(viewportHeight) || 800) * 0.85);
    dx *= pagePx;
    dy *= pagePx;
  }
  return { dx, dy };
}

/**
 * Proportional brush-size stepping:
 * - Fine precision at small sizes (0.2pt below 4pt, 0.5pt from 4–10pt)
 * - Crisp 1pt steps in mid-range (10–20pt)
 * - Fast 2pt / 3pt steps at large mural / spray sizes (20–58pt)
 * Symmetrical when reversing direction across thresholds.
 */
export function computeProportionalBrushSize(currentWidth, direction, minWidth, maxWidth) {
  const minW = Number.isFinite(Number(minWidth)) ? Number(minWidth) : 1;
  const maxW = Math.max(minW, Number.isFinite(Number(maxWidth)) ? Number(maxWidth) : 32);
  const cur = Math.max(minW, Math.min(maxW, Number.isFinite(Number(currentWidth)) ? Number(currentWidth) : minW));
  const dir = direction > 0 ? 1 : direction < 0 ? -1 : 0;
  if (dir === 0) return cur;

  let step;
  if (dir > 0) {
    if (cur < 4) step = 0.2;
    else if (cur < 10) step = 0.5;
    else if (cur < 20) step = 1.0;
    else if (cur < 36) step = 2.0;
    else step = 3.0;
  } else {
    if (cur <= 4) step = 0.2;
    else if (cur <= 10) step = 0.5;
    else if (cur <= 20) step = 1.0;
    else if (cur <= 36) step = 2.0;
    else step = 3.0;
  }

  const raw = cur + dir * step;
  const snapped = step < 1 ? Math.round(raw / step) * step : Math.round(raw);
  const clamped = Math.max(minW, Math.min(maxW, Number(snapped.toFixed(2))));
  return clamped;
}

/**
 * Apply multiple proportional brush size steps (direction * count).
 */
export function stepBrushSizeByNotches(currentWidth, signedSteps, minWidth, maxWidth) {
  const count = Math.min(8, Math.abs(Math.trunc(signedSteps || 0)));
  const dir = signedSteps > 0 ? 1 : signedSteps < 0 ? -1 : 0;
  let next = Number(currentWidth);
  for (let i = 0; i < count; i++) {
    next = computeProportionalBrushSize(next, dir, minWidth, maxWidth);
  }
  return next;
}

/**
 * Adjust brush opacity in clean 5% increments within [15%, 100%].
 */
export function computeOpacityStep(currentOpacity, signedSteps, minOpacity = MIN_BRUSH_OPACITY, maxOpacity = MAX_BRUSH_OPACITY) {
  const cur = Math.max(minOpacity, Math.min(maxOpacity, Number.isFinite(Number(currentOpacity)) ? Number(currentOpacity) : maxOpacity));
  const steps = Math.trunc(signedSteps || 0);
  if (steps === 0) return cur;
  const currentPct = Math.round(cur * 100);
  const stepPct = Math.round(OPACITY_WHEEL_STEP * 100);
  let targetPct;
  if (steps > 0) {
    const snappedBase = Math.floor(currentPct / stepPct) * stepPct;
    targetPct = snappedBase + steps * stepPct;
    if (targetPct <= currentPct) targetPct = currentPct + stepPct;
  } else {
    const snappedBase = Math.ceil(currentPct / stepPct) * stepPct;
    targetPct = snappedBase + steps * stepPct;
    if (targetPct >= currentPct) targetPct = currentPct - stepPct;
  }
  const clampedPct = Math.max(Math.round(minOpacity * 100), Math.min(Math.round(maxOpacity * 100), targetPct));
  return Number((clampedPct / 100).toFixed(2));
}

export function formatBrushSizeValue(width) {
  const w = Number(width) || 1;
  if (w >= 10 || Math.abs(w - Math.round(w)) < 0.05) {
    return `${Math.round(w)} pt`;
  }
  return `${Number(w.toFixed(1))} pt`;
}

export function formatOpacityValue(opacity) {
  return `${Math.round((Number(opacity) || 1) * 100)}%`;
}

/**
 * Heuristic check for conventional notched mouse wheel clicks vs smooth trackpad streams.
 */
function isNotchedMouseEvent(event, dx, dy) {
  const mode = Number(event?.deltaMode) || 0;
  if (mode === 1 || mode === 2) return true;
  if (Math.abs(dx) > 0.5) return false;
  const absY = Math.abs(dy);
  // Windows/Linux/macOS notched wheels typically emit 100, 120, or >= 50px integer ticks
  if (absY >= 48 && (absY % 100 === 0 || absY % 120 === 0 || absY >= 80)) {
    return true;
  }
  return false;
}

/**
 * Stateful wheel & trackpad gesture classifier + high-resolution delta accumulator.
 * Keeps notched mouse wheels crisp (1 tick = 1 step) while preventing oversensitivity
 * on high-resolution trackpads and free-spin mice.
 */
export function createWheelGestureController() {
  let lastTs = 0;
  let gestureLock = null; // null | "trackpad-pan" | "brush-size" | "brush-opacity" | "zoom"
  let lastModeKey = "";
  let sizeAccum = 0;
  let opacityAccum = 0;

  function reset() {
    gestureLock = null;
    sizeAccum = 0;
    opacityAccum = 0;
  }

  function consumeAccumulatedSteps(accum, delta, thresholdPx, isNotched) {
    // Scroll UP (negative delta) => positive step (increase)
    if (isNotched) {
      const dir = delta < 0 ? 1 : delta > 0 ? -1 : 0;
      return { steps: dir, nextAccum: 0 };
    }
    const clampedDelta = Math.max(-140, Math.min(140, delta));
    // Reset accumulator immediately when scroll direction reverses for snappy response
    let next = accum;
    if (next !== 0 && Math.sign(next) !== Math.sign(-clampedDelta)) {
      next = 0;
    }
    next += -clampedDelta;
    let steps = 0;
    while (Math.abs(next) >= thresholdPx && Math.abs(steps) < MAX_STEPS_PER_EVENT) {
      const s = Math.sign(next);
      steps += s;
      next -= s * thresholdPx;
    }
    if (Math.abs(steps) >= MAX_STEPS_PER_EVENT) {
      next = Math.max(-thresholdPx * 0.5, Math.min(thresholdPx * 0.5, next));
    }
    return { steps, nextAccum: next };
  }

  /**
   * Resolve a DOM WheelEvent into a single high-level canvas action:
   *  - { action: "none" }
   *  - { action: "brushSize", steps: number }
   *  - { action: "brushOpacity", steps: number }
   *  - { action: "zoom", factor: number, isPinch: boolean }
   *  - { action: "pan", panDx: number, panDy: number }
   */
  function resolve(event, context) {
    const now = Number(context?.now ?? (typeof performance !== "undefined" ? performance.now() : Date.now()));
    const effectiveMode = context?.effectiveMode || "draw"; // "draw" | "pan" | "select" | "zoom" | "gazer"
    const isSpaceTempPan = Boolean(context?.isSpaceTempPan);
    const viewportHeight = Number(context?.viewportHeight) || 800;

    const { dx, dy } = normalizeWheelDeltas(event, viewportHeight);
    if (dx === 0 && dy === 0) return { action: "none" };

    const shiftKey = Boolean(event?.shiftKey);
    const ctrlKey = Boolean(event?.ctrlKey);
    const modeKey = `${effectiveMode}:${isSpaceTempPan ? 1 : 0}:${shiftKey ? 1 : 0}:${ctrlKey ? 1 : 0}`;
    if (now - lastTs > GESTURE_IDLE_RESET_MS || modeKey !== lastModeKey) {
      reset();
    }
    lastTs = now;
    lastModeKey = modeKey;

    // 1. Trackpad pinch-to-zoom (ctrlKey === true on wheel): always cursor-centered zoom in every mode
    if (ctrlKey) {
      gestureLock = "zoom";
      const clampedY = Math.max(-120, Math.min(120, dy));
      const factor = Math.exp(-clampedY * 0.0085);
      return { action: "zoom", factor, isPinch: true };
    }

    const deltaMode = Number(event?.deltaMode) || 0;
    const isDrawActive = effectiveMode === "draw" && !isSpaceTempPan;

    // 2. Draw Mode (not Space-panning)
    if (isDrawActive) {
      if (shiftKey) {
        gestureLock = "brush-opacity";
        // macOS converts Shift+vertical wheel into deltaX; pick dominant axis
        const primaryDelta = Math.abs(dy) >= Math.abs(dx) ? dy : dx;
        const notched = isNotchedMouseEvent(event, 0, primaryDelta);
        const res = consumeAccumulatedSteps(opacityAccum, primaryDelta, OPACITY_ACCUM_THRESHOLD_PX, notched);
        opacityAccum = res.nextAccum;
        return res.steps !== 0 ? { action: "brushOpacity", steps: res.steps } : { action: "none" };
      }

      // Preserve natural two-finger trackpad panning when gesture has clear horizontal/2D motion
      const isTrackpad2DPan =
        gestureLock === "trackpad-pan" ||
        (deltaMode === 0 && Math.abs(dx) >= 3 && Math.abs(dx) >= Math.abs(dy) * 0.75);
      if (isTrackpad2DPan) {
        gestureLock = "trackpad-pan";
        const panDx = -Math.max(-180, Math.min(180, dx));
        const panDy = -Math.max(-180, Math.min(180, dy));
        return { action: "pan", panDx, panDy };
      }

      gestureLock = "brush-size";
      const notched = isNotchedMouseEvent(event, dx, dy);
      const res = consumeAccumulatedSteps(sizeAccum, dy, SIZE_ACCUM_THRESHOLD_PX, notched);
      sizeAccum = res.nextAccum;
      return res.steps !== 0 ? { action: "brushSize", steps: res.steps } : { action: "none" };
    }

    // 3. Pan / Select / Zoom / Gazer / Temporary Space-Pan
    if (shiftKey) {
      gestureLock = "trackpad-pan";
      const panDx = -Math.max(-220, Math.min(220, dx));
      const panDy = -Math.max(-220, Math.min(220, dy));
      return { action: "pan", panDx, panDy };
    }

    // Trackpad two-finger directional pan when non-zero horizontal delta is present
    // (For Space + Scroll, bias toward Zoom unless clearly a horizontal swipe)
    const isNavTrackpadPan =
      gestureLock === "trackpad-pan" ||
      (deltaMode === 0 && (isSpaceTempPan ? Math.abs(dx) >= Math.abs(dy) * 1.25 && Math.abs(dx) >= 4 : Math.abs(dx) >= 1.5));
    if (isNavTrackpadPan) {
      gestureLock = "trackpad-pan";
      const panDx = -Math.max(-180, Math.min(180, dx));
      const panDy = -Math.max(-180, Math.min(180, dy));
      return { action: "pan", panDx, panDy };
    }

    // Cursor-centered zoom (scroll up increases zoom, scroll down decreases zoom)
    gestureLock = "zoom";
    const clampedY = Math.max(-160, Math.min(160, dy));
    const factor = Math.exp(-clampedY * 0.0018);
    return { action: "zoom", factor, isPinch: false };
  }

  return { resolve, reset };
}
