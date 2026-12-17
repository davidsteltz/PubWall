// TV Painters — Wet-on-Wet Studio + Gallery for PubWall™ Web.
// Self-contained zero-dependency ES module providing:
//  - Real pixel-sampling wet-on-wet oil brush engine (6 classic brushes, 5 mixing modes, 13 oil pigments)
//  - Classic masking tape / contact-paper system (Oval, Circle, Border Frame, Horizon Sky/Water, draggable Sun/Moon Disc) with live Peel/Apply
//  - Signed-in Personal Easel Studio + "Sign & Hang" publishing workflow
//  - Public Gallery Wall (browseable by everyone) with framed canvases, museum plaques, lightbox inspection, and admires

export const TV_ASPECT_RATIOS = [
  { id: "4:3", label: "4:3 Landscape", subtitle: "Classic 18×24″ studio easel", width: 960, height: 720 },
  { id: "16:9", label: "16:9 Vista", subtitle: "Wide panoramic horizon", width: 1024, height: 576 },
  { id: "3:4", label: "3:4 Portrait", subtitle: "Tall waterfall & alpine peaks", width: 720, height: 960 },
  { id: "1:1", label: "1:1 Square", subtitle: "Balanced compact study", width: 800, height: 800 }
];

export const TV_PRIMERS = [
  { id: "fluid_white", label: "Fluid White", subtitle: "Silky wet white base for effortless sky & water blends", hex: "#FAF7F0", isDark: false },
  { id: "black_gesso", label: "Black Gesso", subtitle: "Velvety dark ground for glowing sunsets & northern lights", hex: "#191B20", isDark: true },
  { id: "clear_medium", label: "Clear Medium", subtitle: "Warm raw linen canvas primed with clear wet medium", hex: "#EEE5D5", isDark: false }
];

export const TV_MASKS = [
  { id: "none", label: "No Tape", shortLabel: "None", subtitle: "Open edge-to-edge canvas" },
  { id: "sun_disc", label: "Sun / Moon Disc", shortLabel: "Sun Disc", subtitle: "Paint sunset right over the disc, then peel for a glowing orb (drag disc to place)" },
  { id: "horizon_sky", label: "Horizon (Mask Water)", shortLabel: "Horizon · Sky", subtitle: "Tape bottom 38% to sweep fiery skies right to a razor shoreline" },
  { id: "horizon_water", label: "Horizon (Mask Sky)", shortLabel: "Horizon · Water", subtitle: "Flip tape over sky to pull crisp water reflections below the horizon" },
  { id: "oval", label: "Oval Window", shortLabel: "Oval", subtitle: "Classic oval contact-paper vignette border" },
  { id: "circle", label: "Circle Medallion", shortLabel: "Circle", subtitle: "Centered round contact-paper frame" },
  { id: "frame", label: "Gallery Border", shortLabel: "Border", subtitle: "Crisp 1-inch painter's tape margin all around" }
];

export const TV_BRUSHES = [
  {
    id: "brush_2in",
    name: "2\" Background",
    shortName: "2\" Brush",
    minSize: 22,
    maxSize: 120,
    defaultSize: 64,
    tip: "Criss-cross strokes to lay down glowing skies, soft lakes, and broad horizon washes."
  },
  {
    id: "brush_1in",
    name: "1\" Landscape",
    shortName: "1\" Brush",
    minSize: 12,
    maxSize: 74,
    defaultSize: 34,
    tip: "Tap gently for leafy bushes, sunlit foliage clusters, and soft rolling clouds."
  },
  {
    id: "fan_brush",
    name: "Fan Brush",
    shortName: "Fan",
    minSize: 16,
    maxSize: 84,
    defaultSize: 44,
    tip: "Tap side-to-side widening downward for layered evergreens, or sweep for wispy clouds & waterfalls."
  },
  {
    id: "palette_knife",
    name: "Palette Knife",
    shortName: "Knife",
    minSize: 14,
    maxSize: 76,
    defaultSize: 38,
    tip: "Lightly drag white downward at an angle over dark peaks for broken rocky mountain snow."
  },
  {
    id: "filbert",
    name: "Filbert Brush",
    shortName: "Filbert",
    minSize: 8,
    maxSize: 56,
    defaultSize: 22,
    tip: "Rounded dome bristle for smooth stones, distant ridges, and rounded tree trunks."
  },
  {
    id: "script_liner",
    name: "Script Liner",
    shortName: "Liner",
    minSize: 1.5,
    maxSize: 10,
    defaultSize: 3.2,
    tip: "Tapered fine tip for delicate twigs, shoreline waterlines, and signing your finished canvas."
  }
];

export const TV_MIX_MODES = [
  {
    id: "wet_blend",
    name: "Wet-on-Wet",
    shortName: "Wet-on-Wet",
    tip: "Picks up wet paint underneath as you stroke for soft, seamless sky & water blends."
  },
  {
    id: "thin_paint",
    name: "Thin Paint",
    shortName: "Thin Paint",
    tip: "Thin paint sticks to thick paint — crisp highlights, snow glints, and twigs without muddying."
  },
  {
    id: "thick_break",
    name: "Thick Break",
    shortName: "Thick Break",
    tip: "Dry-drag impasto texture that skips across canvas tooth for mountain snow & sparkling surf."
  },
  {
    id: "clean_blend",
    name: "Clean Blend",
    shortName: "Clean Blend",
    tip: "Clean dry brush with zero pigment — pull downward for reflections or softly mist cloud bases."
  },
  {
    id: "marbled",
    name: "Marbled Load",
    shortName: "Marbled",
    tip: "Subtle dual-tone pigment pickup across bristles for natural leafy depth and rocky shadow."
  }
];

export const TV_PIGMENTS = [
  { id: "titanium_white", name: "Titanium White", hex: "#FAF8F2" },
  { id: "cadmium_yellow", name: "Cadmium Yellow", hex: "#F2C92E" },
  { id: "indian_yellow", name: "Indian Yellow", hex: "#E89D24" },
  { id: "yellow_ochre", name: "Yellow Ochre", hex: "#C9963B" },
  { id: "bright_red", name: "Bright Red", hex: "#D63D2B" },
  { id: "alizarin_crimson", name: "Alizarin Crimson", hex: "#7B1D2E" },
  { id: "dark_sienna", name: "Dark Sienna", hex: "#754229" },
  { id: "van_dyke_brown", name: "Van Dyke Brown", hex: "#453024" },
  { id: "sap_green", name: "Sap Green", hex: "#466B2F" },
  { id: "phthalo_green", name: "Phthalo Green", hex: "#115847" },
  { id: "phthalo_blue", name: "Phthalo Blue", hex: "#134A8E" },
  { id: "prussian_blue", name: "Prussian Blue", hex: "#163252" },
  { id: "midnight_black", name: "Midnight Black", hex: "#1B1C20" }
];

function escapeHtml(text) {
  return String(text ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function hexToRgb(hex) {
  const clean = String(hex || "#FAF8F2").replace("#", "");
  const n = parseInt(clean.length === 3 ? clean.split("").map((c) => c + c).join("") : clean, 16);
  if (!Number.isFinite(n)) return [250, 248, 242];
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
}

function clampByte(v) {
  return Math.max(0, Math.min(255, Math.round(v)));
}

function mixRgb(a, b, t) {
  const k = Math.max(0, Math.min(1, t));
  return [
    a[0] + (b[0] - a[0]) * k,
    a[1] + (b[1] - a[1]) * k,
    a[2] + (b[2] - a[2]) * k
  ];
}

function rgbStr(rgb, alpha = 1) {
  return `rgba(${clampByte(rgb[0])},${clampByte(rgb[1])},${clampByte(rgb[2])},${Math.max(0, Math.min(1, alpha)).toFixed(3)})`;
}

function isLightHex(hex) {
  const [r, g, b] = hexToRgb(hex);
  return (r * 0.299 + g * 0.587 + b * 0.114) > 175;
}

function brushIconSvg(brushId) {
  switch (brushId) {
    case "brush_2in":
      return `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="3" width="16" height="8" rx="1.2"/><path d="M5 11h14v2.5a1.5 1.5 0 0 1-1.5 1.5H14l-.6 6h-2.8L10 15H6.5A1.5 1.5 0 0 1 5 13.5V11Z"/><path d="M8 3v5M12 3v5M16 3v5"/></svg>`;
    case "brush_1in":
      return `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="7" y="3" width="10" height="8" rx="1.2"/><path d="M8 11h8v2a1.5 1.5 0 0 1-1.5 1.5h-1l-.5 6.5h-2l-.5-6.5h-1A1.5 1.5 0 0 1 8 13v-2Z"/><path d="M10.5 3v4.5M13.5 3v4.5"/></svg>`;
    case "fan_brush":
      return `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3.5 10.5C6.5 4.8 17.5 4.8 20.5 10.5L14 14h-4L3.5 10.5Z"/><path d="M10 14h4l-1 7h-2l-1-7Z"/><path d="M12 6.5V12M8 7.8l2.5 4.5M16 7.8l-2.5 4.5"/></svg>`;
    case "palette_knife":
      return `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M19.5 3.5 11 12l2 2 8.5-8.5-2-2Z"/><path d="M11 12 9 14l-5.5 4.2a1.4 1.4 0 0 0 2 2L10 15l1-1"/></svg>`;
    case "filbert":
      return `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M8.5 11V7.5a3.5 3.5 0 0 1 7 0V11"/><rect x="8.5" y="11" width="7" height="3" rx="0.8"/><path d="M10.5 14h3l-.6 7h-1.8l-.6-7Z"/></svg>`;
    case "script_liner":
    default:
      return `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M18.5 3.5 10 12l2 2 8.5-8.5-2-2Z"/><path d="M10 12c-1.8 1.4-2.5 3.8-4.5 6.5 2.7-1.2 5-2 6.5-4.5"/></svg>`;
  }
}

function formatDateShort(ms) {
  if (!ms) return "Just hung";
  try {
    return new Date(ms).toLocaleDateString(undefined, { month: "short", day: "numeric", year: "numeric" });
  } catch {
    return "";
  }
}

function maskLabelById(id) {
  return TV_MASKS.find((m) => m.id === id)?.shortLabel || "None";
}

function primerLabelById(id) {
  return TV_PRIMERS.find((p) => p.id === id)?.label || "Fluid White";
}

/**
 * Pure helper to step brush size proportionally on desktop scroll wheel.
 */
export function stepTvBrushSize(current, direction, minSize, maxSize) {
  const dir = direction > 0 ? 1 : direction < 0 ? -1 : 0;
  if (!dir) return current;
  let step;
  if (dir > 0) {
    if (current < 6) step = 0.5;
    else if (current < 16) step = 1;
    else if (current < 40) step = 3;
    else if (current < 80) step = 5;
    else step = 8;
  } else {
    if (current <= 6) step = 0.5;
    else if (current <= 16) step = 1;
    else if (current <= 40) step = 3;
    else if (current <= 80) step = 5;
    else step = 8;
  }
  const next = Math.max(minSize, Math.min(maxSize, Number((current + dir * step).toFixed(1))));
  return next;
}

/**
 * Compute normalized geometry for any active masking tape option.
 */
export function getMaskGeometry(maskId, width, height, sunPos = { x: 0.64, y: 0.34, r: 0.11 }) {
  const cx = width * 0.5;
  const cy = height * 0.5;
  const horizonY = Math.round(height * 0.62);
  const framePad = Math.round(Math.min(width, height) * 0.068);
  const sunX = Math.max(0.08, Math.min(0.92, Number(sunPos?.x ?? 0.64))) * width;
  const sunY = Math.max(0.08, Math.min(0.86, Number(sunPos?.y ?? 0.34))) * height;
  const sunR = Math.max(0.05, Math.min(0.24, Number(sunPos?.r ?? 0.11))) * Math.min(width, height);
  return { maskId, width, height, cx, cy, horizonY, framePad, sunX, sunY, sunR };
}

/**
 * Core wet-on-wet oil canvas engine operating on an offscreen backing canvas
 * plus a display canvas (with subtle woven linen + interactive masking tape overlay).
 */
class WetOnWetCanvasEngine {
  constructor() {
    this.width = 960;
    this.height = 720;
    this.aspectRatio = "4:3";
    this.primer = "fluid_white";
    this.maskId = "none";
    this.tapeApplied = true;
    this.sunPos = { x: 0.64, y: 0.34, r: 0.105 };

    this.paintCanvas = document.createElement("canvas");
    this.paintCtx = this.paintCanvas.getContext("2d", { willReadFrequently: true });
    this.linenCanvas = document.createElement("canvas");
    this.displayCanvas = null;
    this.displayCtx = null;

    this.undoStack = [];
    this.redoStack = [];
    this.maxUndo = 20;
    this.hasPainted = false;
    this.usedLiner = false;
    this.usedMaskDuringPainting = "none";

    // Live stroke state
    this.isDrawing = false;
    this.draggingSun = false;
    this.activePointerId = null;
    this.lastX = 0;
    this.lastY = 0;
    this.lastAngle = 0;
    this.brushLoadRgb = [250, 248, 242];
    this.marbleSecondaryRgb = [22, 50, 82];
    this.strokeDabIndex = 0;

    this.initCanvas({ aspectRatio: "4:3", primer: "fluid_white", maskId: "none" });
  }

  attachDisplayCanvas(canvasEl) {
    this.displayCanvas = canvasEl;
    if (!canvasEl) {
      this.displayCtx = null;
      return;
    }
    this.displayCanvas.width = this.width;
    this.displayCanvas.height = this.height;
    this.displayCtx = canvasEl.getContext("2d");
    this.compositeDisplay();
  }

  initCanvas(opts) {
    const { aspectRatio = "4:3", primer = "fluid_white", maskId = "none" } = opts || {};
    const ratioMeta = TV_ASPECT_RATIOS.find((r) => r.id === aspectRatio) || TV_ASPECT_RATIOS[0];
    const primerMeta = TV_PRIMERS.find((p) => p.id === primer) || TV_PRIMERS[0];
    this.aspectRatio = ratioMeta.id;
    this.width = ratioMeta.width;
    this.height = ratioMeta.height;
    this.primer = primerMeta.id;
    this.maskId = TV_MASKS.some((m) => m.id === maskId) ? maskId : "none";
    this.tapeApplied = this.maskId !== "none";
    this.sunPos = { x: 0.64, y: 0.34, r: 0.105 };
    this.undoStack = [];
    this.redoStack = [];
    this.hasPainted = false;
    this.usedLiner = false;
    this.usedMaskDuringPainting = this.maskId;

    this.paintCanvas.width = this.width;
    this.paintCanvas.height = this.height;
    this._buildLinenOverlay();
    this._fillPrimerBase();
    if (this.displayCanvas) {
      this.displayCanvas.width = this.width;
      this.displayCanvas.height = this.height;
      this.displayCtx = this.displayCanvas.getContext("2d");
    }
    this.compositeDisplay();
  }

  _buildLinenOverlay() {
    this.linenCanvas.width = this.width;
    this.linenCanvas.height = this.height;
    const ctx = this.linenCanvas.getContext("2d");
    ctx.clearRect(0, 0, this.width, this.height);
    // Subtle woven stretched-linen crosshatch texture
    const tile = document.createElement("canvas");
    tile.width = 16;
    tile.height = 16;
    const tctx = tile.getContext("2d");
    tctx.fillStyle = "rgba(120, 102, 82, 0.035)";
    for (let y = 0; y < 16; y += 4) tctx.fillRect(0, y, 16, 1);
    tctx.fillStyle = "rgba(255, 252, 245, 0.04)";
    for (let x = 0; x < 16; x += 4) tctx.fillRect(x, 0, 1, 16);
    tctx.fillStyle = "rgba(60, 48, 36, 0.028)";
    for (let y = 2; y < 16; y += 4) {
      for (let x = 2; x < 16; x += 4) tctx.fillRect(x, y, 2, 2);
    }
    const pat = ctx.createPattern(tile, "repeat");
    if (pat) {
      ctx.fillStyle = pat;
      ctx.fillRect(0, 0, this.width, this.height);
    }
  }

  _fillPrimerBase() {
    const primerMeta = TV_PRIMERS.find((p) => p.id === this.primer) || TV_PRIMERS[0];
    const ctx = this.paintCtx;
    ctx.save();
    ctx.fillStyle = primerMeta.hex;
    ctx.fillRect(0, 0, this.width, this.height);
    // Gentle studio vignette glow on primed linen
    const grad = ctx.createRadialGradient(
      this.width * 0.5,
      this.height * 0.45,
      Math.min(this.width, this.height) * 0.1,
      this.width * 0.5,
      this.height * 0.5,
      Math.max(this.width, this.height) * 0.72
    );
    if (primerMeta.isDark) {
      grad.addColorStop(0, "rgba(255,255,255,0.03)");
      grad.addColorStop(1, "rgba(0,0,0,0.14)");
    } else {
      grad.addColorStop(0, "rgba(255,255,255,0.16)");
      grad.addColorStop(1, "rgba(140,118,92,0.06)");
    }
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, this.width, this.height);
    ctx.drawImage(this.linenCanvas, 0, 0);
    ctx.restore();
  }

  pushUndoSnapshot() {
    try {
      const snap = this.paintCtx.getImageData(0, 0, this.width, this.height);
      this.undoStack.push(snap);
      if (this.undoStack.length > this.maxUndo) this.undoStack.shift();
      this.redoStack.length = 0;
    } catch {}
  }

  canUndo() {
    return this.undoStack.length > 0;
  }

  canRedo() {
    return this.redoStack.length > 0;
  }

  undo() {
    if (!this.undoStack.length) return false;
    const current = this.paintCtx.getImageData(0, 0, this.width, this.height);
    this.redoStack.push(current);
    const prev = this.undoStack.pop();
    this.paintCtx.putImageData(prev, 0, 0);
    this.compositeDisplay();
    return true;
  }

  redo() {
    if (!this.redoStack.length) return false;
    const current = this.paintCtx.getImageData(0, 0, this.width, this.height);
    this.undoStack.push(current);
    const next = this.redoStack.pop();
    this.paintCtx.putImageData(next, 0, 0);
    this.compositeDisplay();
    return true;
  }

  clearToPrimer() {
    this.pushUndoSnapshot();
    this._fillPrimerBase();
    this.compositeDisplay();
  }

  setMask(maskId) {
    this.maskId = TV_MASKS.some((m) => m.id === maskId) ? maskId : "none";
    this.tapeApplied = this.maskId !== "none";
    if (this.maskId !== "none") {
      this.usedMaskDuringPainting = this.maskId;
    }
    this.compositeDisplay();
  }

  toggleTapeApplied() {
    if (this.maskId === "none") return false;
    this.tapeApplied = !this.tapeApplied;
    this.compositeDisplay();
    return this.tapeApplied;
  }

  hitTestSunHandle(canvasX, canvasY) {
    if (!this.tapeApplied || this.maskId !== "sun_disc") return false;
    const g = getMaskGeometry("sun_disc", this.width, this.height, this.sunPos);
    const dist = Math.hypot(canvasX - g.sunX, canvasY - g.sunY);
    return dist <= g.sunR + 10;
  }

  moveSunDisc(canvasX, canvasY) {
    this.sunPos.x = Math.max(0.08, Math.min(0.92, canvasX / this.width));
    this.sunPos.y = Math.max(0.08, Math.min(0.84, canvasY / this.height));
    this.compositeDisplay();
  }

  _applyPaintClip(ctx) {
    if (!this.tapeApplied || this.maskId === "none") return;
    const g = getMaskGeometry(this.maskId, this.width, this.height, this.sunPos);
    ctx.beginPath();
    if (this.maskId === "oval") {
      ctx.ellipse(g.cx, g.cy, this.width * 0.415, this.height * 0.43, 0, 0, Math.PI * 2);
      ctx.clip();
    } else if (this.maskId === "circle") {
      ctx.arc(g.cx, g.cy, Math.min(this.width, this.height) * 0.43, 0, Math.PI * 2);
      ctx.clip();
    } else if (this.maskId === "frame") {
      ctx.rect(g.framePad, g.framePad, this.width - g.framePad * 2, this.height - g.framePad * 2);
      ctx.clip();
    } else if (this.maskId === "horizon_sky") {
      ctx.rect(0, 0, this.width, g.horizonY);
      ctx.clip();
    } else if (this.maskId === "horizon_water") {
      ctx.rect(0, g.horizonY, this.width, this.height - g.horizonY);
      ctx.clip();
    } else if (this.maskId === "sun_disc") {
      ctx.rect(0, 0, this.width, this.height);
      ctx.arc(g.sunX, g.sunY, g.sunR, 0, Math.PI * 2, true);
      ctx.clip("evenodd");
    }
  }

  _sampleUnderRgb(x, y) {
    const px = Math.max(0, Math.min(this.width - 1, Math.round(x)));
    const py = Math.max(0, Math.min(this.height - 1, Math.round(y)));
    try {
      const d = this.paintCtx.getImageData(px, py, 1, 1).data;
      return [d[0], d[1], d[2]];
    } catch {
      return hexToRgb(TV_PRIMERS.find((p) => p.id === this.primer)?.hex || "#FAF7F0");
    }
  }

  beginStroke(x, y, toolState, pressure = 0.5) {
    this.pushUndoSnapshot();
    this.isDrawing = true;
    this.hasPainted = true;
    if (toolState.brushId === "script_liner") this.usedLiner = true;
    if (this.tapeApplied && this.maskId !== "none") {
      this.usedMaskDuringPainting = this.maskId;
    }
    this.lastX = x;
    this.lastY = y;
    this.lastAngle = 0;
    this.strokeDabIndex = 0;

    const baseRgb = hexToRgb(toolState.colorHex);
    const under = this._sampleUnderRgb(x, y);
    if (toolState.mixMode === "clean_blend") {
      this.brushLoadRgb = [...under];
    } else if (toolState.mixMode === "wet_blend") {
      this.brushLoadRgb = mixRgb(baseRgb, under, 0.22);
    } else {
      this.brushLoadRgb = [...baseRgb];
    }

    // Secondary pigment for Marbled Load: subtle luminous or shadow twin
    const secRgb = toolState.secondaryColorHex
      ? hexToRgb(toolState.secondaryColorHex)
      : isLightHex(toolState.colorHex)
        ? mixRgb(baseRgb, [180, 140, 88], 0.35)
        : mixRgb(baseRgb, [250, 245, 228], 0.38);
    this.marbleSecondaryRgb = secRgb;

    this._stampDab(x, y, 0, toolState, pressure);
    this.compositeDisplay();
  }

  continueStroke(x, y, toolState, pressure = 0.5) {
    if (!this.isDrawing) return;
    const dx = x - this.lastX;
    const dy = y - this.lastY;
    const dist = Math.hypot(dx, dy);
    if (dist < 0.8) return;

    const angle = Math.atan2(dy, dx);
    this.lastAngle = angle;

    const spacing =
      toolState.brushId === "script_liner"
        ? Math.max(0.8, toolState.brushSize * 0.24)
        : toolState.brushId === "palette_knife"
          ? Math.max(1.8, toolState.brushSize * 0.14)
          : toolState.brushId === "fan_brush"
            ? Math.max(2.6, toolState.brushSize * 0.18)
            : Math.max(2.2, toolState.brushSize * 0.16);

    const steps = Math.max(1, Math.min(80, Math.ceil(dist / spacing)));
    for (let i = 1; i <= steps; i++) {
      const t = i / steps;
      const sx = this.lastX + dx * t;
      const sy = this.lastY + dy * t;
      this._stampDab(sx, sy, angle, toolState, pressure);
    }
    this.lastX = x;
    this.lastY = y;
    this.compositeDisplay();
  }

  endStroke() {
    this.isDrawing = false;
  }

  _stampDab(x, y, angle, toolState, pressure) {
    const ctx = this.paintCtx;
    const { brushId, mixMode, brushSize, paintLoad } = toolState;
    const load = Math.max(0.15, Math.min(1, Number(paintLoad) || 0.82));
    const pScale = 0.72 + Math.max(0.1, Math.min(1, pressure || 0.5)) * 0.42;
    const size = Math.max(1.5, brushSize * (brushId === "script_liner" ? pScale : 1));
    this.strokeDabIndex++;

    // Sample underlying wet paint for genuine wet-on-wet mixing
    const under = this._sampleUnderRgb(x, y);
    const targetRgb = hexToRgb(toolState.colorHex);

    if (mixMode === "wet_blend") {
      // Softly absorb underlying wet canvas paint into the brush load as stroke travels
      const pickup = 0.11 + (1 - load) * 0.18;
      this.brushLoadRgb = mixRgb(this.brushLoadRgb, under, pickup);
      // Slight gentle pull back toward loaded brush pigment while fresh
      const freshPull = Math.max(0, 0.07 * load * Math.exp(-this.strokeDabIndex / 45));
      if (freshPull > 0.005) {
        this.brushLoadRgb = mixRgb(this.brushLoadRgb, targetRgb, freshPull);
      }
    } else if (mixMode === "clean_blend") {
      // Dry/clean brush carries and blurs underlying paint smoothly
      this.brushLoadRgb = mixRgb(this.brushLoadRgb, under, 0.34);
    } else if (mixMode === "thin_paint") {
      // Thin paint sticks crisply to thick paint with minimal muddying
      this.brushLoadRgb = mixRgb(targetRgb, under, 0.05);
    } else if (mixMode === "thick_break") {
      // Pure heavy impasto pigment with slight dark/light grain
      this.brushLoadRgb = mixRgb(targetRgb, under, 0.04);
    } else if (mixMode === "marbled") {
      const wave = 0.5 + 0.5 * Math.sin(this.strokeDabIndex * 0.35 + x * 0.05);
      const marbled = mixRgb(targetRgb, this.marbleSecondaryRgb, wave * 0.55);
      this.brushLoadRgb = mixRgb(marbled, under, 0.1);
    }

    const dabRgb = this.brushLoadRgb;

    ctx.save();
    this._applyPaintClip(ctx);

    // Deterministic-feeling organic micro-jitter
    const h1 = Math.sin(x * 12.9898 + y * 78.233 + this.strokeDabIndex * 1.37) * 43758.5453;
    const randA = h1 - Math.floor(h1);
    const h2 = Math.sin(x * 39.346 + y * 11.135 + this.strokeDabIndex * 2.11) * 24634.6345;
    const randB = h2 - Math.floor(h2);

    if (brushId === "brush_2in") {
      // Wide soft multi-bristle background rake
      ctx.translate(x, y);
      const rakeAngle = Math.abs(Math.sin(angle)) > 0.65 ? angle : 0.18 * Math.sin(angle);
      ctx.rotate(rakeAngle);
      const halfW = size * 0.55;
      const halfH = Math.max(4, size * 0.17);
      const baseAlpha =
        mixMode === "clean_blend"
          ? 0.16 * load
          : mixMode === "wet_blend"
            ? 0.22 * load
            : mixMode === "thick_break"
              ? 0.42 * load
              : 0.34 * load;

      // Soft wash base
      ctx.fillStyle = rgbStr(dabRgb, baseAlpha * 0.72);
      ctx.beginPath();
      ctx.ellipse(0, 0, halfW, halfH, 0, 0, Math.PI * 2);
      ctx.fill();

      // Individual bristle striations
      const bristles = Math.max(9, Math.min(26, Math.round(size / 3.4)));
      for (let b = 0; b < bristles; b++) {
        const frac = bristles > 1 ? b / (bristles - 1) - 0.5 : 0;
        const bx = frac * halfW * 1.92;
        const skipHash = Math.sin(b * 17.3 + this.strokeDabIndex * 0.7) * 43758.5453;
        const skip = skipHash - Math.floor(skipHash);
        if (mixMode === "thick_break" && skip < 0.34) continue;
        const bRgb =
          mixMode === "marbled"
            ? mixRgb(dabRgb, this.marbleSecondaryRgb, skip * 0.55)
            : dabRgb;
        ctx.fillStyle = rgbStr(bRgb, baseAlpha * (0.45 + skip * 0.55));
        ctx.fillRect(bx - 1.3, -halfH * (0.55 + skip * 0.45), 2.5, halfH * (1.1 + skip * 0.8));
      }
    } else if (brushId === "brush_1in") {
      // Textured foliage & cloud cluster tapper
      ctx.translate(x, y);
      const puffs = Math.max(8, Math.min(22, Math.round(size * 0.45)));
      const baseAlpha =
        mixMode === "clean_blend"
          ? 0.18 * load
          : mixMode === "thin_paint"
            ? 0.54 * load
            : mixMode === "thick_break"
              ? 0.48 * load
              : 0.30 * load;
      for (let i = 0; i < puffs; i++) {
        const a = ((i * 2.399963) + randA * 6.28) % 6.283;
        const r = Math.sqrt((i + 0.5) / puffs) * size * 0.52;
        const px = Math.cos(a) * r;
        const py = Math.sin(a) * r * 0.72;
        const pr = Math.max(1.5, size * (0.09 + ((i * 7) % 5) * 0.028));
        if (mixMode === "thick_break" && (i + this.strokeDabIndex) % 3 === 0) continue;
        const pRgb =
          mixMode === "marbled"
            ? mixRgb(dabRgb, this.marbleSecondaryRgb, ((i * 31) % 10) / 14)
            : dabRgb;
        ctx.fillStyle = rgbStr(pRgb, baseAlpha * (0.55 + (i % 4) * 0.12));
        ctx.beginPath();
        ctx.arc(px, py, pr, 0, Math.PI * 2);
        ctx.fill();
      }
    } else if (brushId === "fan_brush") {
      // Classic curved fanned bristle arc (evergreen boughs, waterfalls, wispy clouds)
      ctx.translate(x, y);
      ctx.rotate((randA - 0.5) * 0.18);
      const fanW = size * 0.62;
      const fanCurve = size * 0.16;
      const tips = Math.max(11, Math.min(28, Math.round(size * 0.42)));
      const baseAlpha =
        mixMode === "clean_blend"
          ? 0.16 * load
          : mixMode === "thin_paint"
            ? 0.56 * load
            : 0.36 * load;
      for (let i = 0; i < tips; i++) {
        const u = tips > 1 ? i / (tips - 1) - 0.5 : 0; // -0.5..0.5
        const tx = u * fanW * 2;
        const ty = Math.abs(u) * fanCurve * 1.8 - fanCurve * 0.4 + (randB - 0.5) * 2.5;
        const tipLen = Math.max(3, size * (0.13 + (1 - Math.abs(u) * 1.4) * 0.08));
        const tipW = Math.max(1.2, size * 0.055);
        if (mixMode === "thick_break" && ((i * 5 + this.strokeDabIndex) % 4 === 0)) continue;
        const tRgb =
          mixMode === "marbled"
            ? mixRgb(dabRgb, this.marbleSecondaryRgb, Math.abs(u) * 1.1)
            : dabRgb;
        ctx.fillStyle = rgbStr(tRgb, baseAlpha * (0.55 + (1 - Math.abs(u)) * 0.45));
        ctx.beginPath();
        ctx.ellipse(tx, ty, tipW, tipLen * 0.55, u * 0.55, 0, Math.PI * 2);
        ctx.fill();
      }
    } else if (brushId === "palette_knife") {
      // Angled flat steel knife blade with authentic broken mountain-snow impasto texture
      ctx.translate(x, y);
      // Slight mountain-slope bias angle (or follow drag)
      const bladeAngle = this.strokeDabIndex > 1 ? angle + Math.PI * 0.35 : -0.45;
      ctx.rotate(bladeAngle);
      const bladeLen = size * 0.68;
      const bladeThick = Math.max(2.2, size * 0.14);
      const shards = Math.max(7, Math.min(18, Math.round(size * 0.34)));
      const breakChance = mixMode === "thick_break" ? 0.48 : mixMode === "thin_paint" ? 0.12 : 0.28;
      const baseAlpha =
        mixMode === "clean_blend"
          ? 0.22 * load
          : mixMode === "thin_paint"
            ? 0.85 * load
            : 0.72 * load;
      for (let s = 0; s < shards; s++) {
        const u = shards > 1 ? s / (shards - 1) - 0.5 : 0;
        const sh = Math.sin(s * 23.7 + x * 0.31 + y * 0.19) * 43758.5453;
        const sf = sh - Math.floor(sh);
        if (sf < breakChance) continue; // Iconic broken snow pocket!
        const sx = u * bladeLen * 1.75;
        const sy = (sf - 0.5) * bladeThick * 0.8;
        const sw = Math.max(2, (bladeLen / shards) * (1.2 + sf * 1.4));
        const shgt = Math.max(1.4, bladeThick * (0.45 + sf * 0.75));
        const sRgb =
          mixMode === "marbled"
            ? mixRgb(dabRgb, this.marbleSecondaryRgb, sf * 0.6)
            : dabRgb;
        ctx.fillStyle = rgbStr(sRgb, baseAlpha * (0.62 + sf * 0.38));
        ctx.fillRect(sx - sw * 0.5, sy - shgt * 0.5, sw, shgt);
      }
    } else if (brushId === "filbert") {
      // Rounded smooth oval bristle dome
      ctx.translate(x, y);
      ctx.rotate(angle);
      const rx = size * 0.52;
      const ry = size * 0.34;
      const baseAlpha =
        mixMode === "clean_blend"
          ? 0.18 * load
          : mixMode === "thin_paint"
            ? 0.58 * load
            : 0.34 * load;
      const grad = ctx.createRadialGradient(0, 0, rx * 0.1, 0, 0, rx);
      grad.addColorStop(0, rgbStr(dabRgb, baseAlpha));
      grad.addColorStop(0.75, rgbStr(dabRgb, baseAlpha * 0.68));
      grad.addColorStop(1, rgbStr(dabRgb, 0));
      ctx.fillStyle = grad;
      ctx.beginPath();
      ctx.ellipse(0, 0, rx, ry, 0, 0, Math.PI * 2);
      ctx.fill();
    } else {
      // Script Liner — crisp tapered fine sable tip for twigs, waterlines & signatures
      const r = Math.max(0.8, size * 0.5);
      const baseAlpha =
        mixMode === "clean_blend"
          ? 0.25 * load
          : mixMode === "thin_paint"
            ? 0.92 * load
            : 0.78 * load;
      ctx.fillStyle = rgbStr(dabRgb, baseAlpha);
      ctx.beginPath();
      ctx.arc(x, y, r, 0, Math.PI * 2);
      ctx.fill();
    }

    ctx.restore();
  }

  compositeDisplay() {
    if (!this.displayCtx) return;
    const ctx = this.displayCtx;
    ctx.clearRect(0, 0, this.width, this.height);
    ctx.drawImage(this.paintCanvas, 0, 0);

    // Draw realistic cream painter's tape / contact paper overlay when tape is applied
    if (this.tapeApplied && this.maskId !== "none") {
      this._drawMaskOverlay(ctx);
    }
  }

  _drawMaskOverlay(ctx) {
    const g = getMaskGeometry(this.maskId, this.width, this.height, this.sunPos);
    ctx.save();
    ctx.fillStyle = "rgba(235, 224, 198, 0.84)";
    ctx.strokeStyle = "rgba(150, 128, 96, 0.72)";
    ctx.lineWidth = 2;

    if (this.maskId === "oval") {
      ctx.beginPath();
      ctx.rect(0, 0, this.width, this.height);
      ctx.ellipse(g.cx, g.cy, this.width * 0.415, this.height * 0.43, 0, 0, Math.PI * 2, true);
      ctx.fill("evenodd");
      ctx.beginPath();
      ctx.ellipse(g.cx, g.cy, this.width * 0.415, this.height * 0.43, 0, 0, Math.PI * 2);
      ctx.stroke();
    } else if (this.maskId === "circle") {
      const r = Math.min(this.width, this.height) * 0.43;
      ctx.beginPath();
      ctx.rect(0, 0, this.width, this.height);
      ctx.arc(g.cx, g.cy, r, 0, Math.PI * 2, true);
      ctx.fill("evenodd");
      ctx.beginPath();
      ctx.arc(g.cx, g.cy, r, 0, Math.PI * 2);
      ctx.stroke();
    } else if (this.maskId === "frame") {
      ctx.beginPath();
      ctx.rect(0, 0, this.width, this.height);
      ctx.rect(g.framePad, g.framePad, this.width - g.framePad * 2, this.height - g.framePad * 2);
      ctx.fill("evenodd");
      ctx.strokeRect(g.framePad, g.framePad, this.width - g.framePad * 2, this.height - g.framePad * 2);
    } else if (this.maskId === "horizon_sky") {
      ctx.fillRect(0, g.horizonY, this.width, this.height - g.horizonY);
      ctx.beginPath();
      ctx.moveTo(0, g.horizonY);
      ctx.lineTo(this.width, g.horizonY);
      ctx.stroke();
      ctx.fillStyle = "rgba(84, 68, 48, 0.72)";
      ctx.font = "600 13px 'Plus Jakarta Sans', system-ui, sans-serif";
      ctx.textAlign = "center";
      ctx.fillText("MASKING TAPE (WATER PROTECTED) — PEEL OR FLIP WHEN SKY IS DONE", this.width * 0.5, g.horizonY + 26);
    } else if (this.maskId === "horizon_water") {
      ctx.fillRect(0, 0, this.width, g.horizonY);
      ctx.beginPath();
      ctx.moveTo(0, g.horizonY);
      ctx.lineTo(this.width, g.horizonY);
      ctx.stroke();
      ctx.fillStyle = "rgba(84, 68, 48, 0.72)";
      ctx.font = "600 13px 'Plus Jakarta Sans', system-ui, sans-serif";
      ctx.textAlign = "center";
      ctx.fillText("MASKING TAPE (SKY PROTECTED) — PULL WATER REFLECTIONS BELOW", this.width * 0.5, g.horizonY - 14);
    } else if (this.maskId === "sun_disc") {
      ctx.beginPath();
      ctx.arc(g.sunX, g.sunY, g.sunR, 0, Math.PI * 2);
      ctx.fill();
      ctx.setLineDash([5, 4]);
      ctx.stroke();
      ctx.setLineDash([]);
      ctx.fillStyle = "rgba(74, 58, 40, 0.78)";
      ctx.font = "700 11px 'Plus Jakarta Sans', system-ui, sans-serif";
      ctx.textAlign = "center";
      ctx.textBaseline = "middle";
      ctx.fillText("TAPE", g.sunX, g.sunY - 6);
      ctx.font = "500 10px 'Plus Jakarta Sans', system-ui, sans-serif";
      ctx.fillText("drag to move", g.sunX, g.sunY + 8);
    }
    ctx.restore();
  }

  /**
   * Export clean finished painting (without tape overlay) as a compact JPEG data URL <= 460 KB.
   */
  exportPublishedDataUrl() {
    const out = document.createElement("canvas");
    out.width = this.width;
    out.height = this.height;
    const octx = out.getContext("2d");
    octx.drawImage(this.paintCanvas, 0, 0);
    // Subtle finish sheen + woven linen crispness
    octx.globalAlpha = 0.4;
    octx.drawImage(this.linenCanvas, 0, 0);
    octx.globalAlpha = 1;

    const qualities = [0.88, 0.82, 0.74, 0.66];
    for (const q of qualities) {
      const url = out.toDataURL("image/jpeg", q);
      if (url.length <= 560000) return url;
    }
    return out.toDataURL("image/jpeg", 0.56);
  }
}

/**
 * Full-screen TV Painters World controller (Gallery Wall + Personal Wet-on-Wet Easel).
 */
export function createTvPaintersController(deps) {
  const {
    rootEl,
    cloud,
    getUser,
    getArtistName,
    canModerate,
    onExitToPublic,
    onOpenSpaceSwitcher,
    onRequestSignIn,
    showNotice
  } = deps;

  const engine = new WetOnWetCanvasEngine();

  const tvState = {
    open: false,
    view: "gallery", // "gallery" | "setup" | "easel"
    paintings: [],
    admiresByPainting: new Map(),
    loading: false,
    loadedOnce: false,
    sort: "newest", // "newest" | "admired" | "mine"
    selectedPaintingId: null,
    confirmDeleteId: null,

    // Setup draft choices
    setupRatio: "4:3",
    setupPrimer: "fluid_white",
    setupMask: "none",

    // Easel tool state
    brushId: "brush_2in",
    mixMode: "wet_blend",
    colorHex: TV_PIGMENTS[10].hex, // Phthalo Blue
    secondaryColorHex: TV_PIGMENTS[0].hex, // Titanium White
    brushSize: 64,
    paintLoad: 0.84,

    // Sign & Hang modal inside easel
    signModalOpen: false,
    signTitle: "",
    signPreviewUrl: "",
    publishing: false,
    justPublishedId: null
  };

  let cursorRingEl = null;
  let wheelHudEl = null;
  let wheelHudTimer = null;
  let lastCanvasPointerPos = { x: 0, y: 0, inside: false };

  function currentBrushMeta() {
    return TV_BRUSHES.find((b) => b.id === tvState.brushId) || TV_BRUSHES[0];
  }

  function currentMixMeta() {
    return TV_MIX_MODES.find((m) => m.id === tvState.mixMode) || TV_MIX_MODES[0];
  }

  function currentPigmentMeta() {
    return TV_PIGMENTS.find((p) => p.hex.toLowerCase() === tvState.colorHex.toLowerCase()) || TV_PIGMENTS[0];
  }

  async function refreshGallery({ silent = false } = {}) {
    if (!cloud || !cloud.initialized) {
      tvState.loading = false;
      tvState.loadedOnce = true;
      render();
      return;
    }
    tvState.loading = true;
    if (!silent) render();
    try {
      const uid = getUser()?.uid || null;
      const [paintings, admires] = await Promise.all([
        cloud.fetchTvPaintings({ maxDocs: 120 }),
        cloud.fetchTvPaintingAdmires(uid)
      ]);
      tvState.paintings = paintings;
      tvState.admiresByPainting = admires;
      tvState.loadedOnce = true;
    } catch (err) {
      showNotice(err?.message || "Unable to load TV Painters gallery.");
    } finally {
      tvState.loading = false;
      render();
    }
  }

  function open({ startView = "gallery" } = {}) {
    tvState.open = true;
    tvState.view = startView;
    rootEl.classList.remove("hidden");
    document.body.classList.add("tv-painters-active");
    render();
    if (!tvState.loadedOnce || startView === "gallery") {
      refreshGallery({ silent: tvState.loadedOnce });
    }
  }

  function close() {
    tvState.open = false;
    tvState.signModalOpen = false;
    tvState.selectedPaintingId = null;
    tvState.confirmDeleteId = null;
    rootEl.classList.add("hidden");
    document.body.classList.remove("tv-painters-active");
  }

  function onAuthChanged() {
    if (!tvState.open) return;
    if (!getUser() && tvState.view !== "gallery") {
      tvState.view = "gallery";
      tvState.signModalOpen = false;
    }
    refreshGallery({ silent: true });
  }

  function handleStartPaintClick() {
    const user = getUser();
    if (!user) {
      onRequestSignIn("tv_painters");
      return;
    }
    if (engine.hasPainted) {
      tvState.view = "easel";
      render();
    } else {
      tvState.view = "setup";
      render();
    }
  }

  function selectBrush(brushId) {
    const meta = TV_BRUSHES.find((b) => b.id === brushId);
    if (!meta) return;
    tvState.brushId = meta.id;
    tvState.brushSize = meta.defaultSize;
    renderEaselControlsOnly();
  }

  function showEaselWheelHud(label, clientX, clientY) {
    if (!wheelHudEl) return;
    wheelHudEl.textContent = label;
    wheelHudEl.style.transform = `translate3d(${Math.round(clientX + 18)}px, ${Math.round(clientY - 26)}px, 0)`;
    wheelHudEl.classList.add("visible");
    if (wheelHudTimer) clearTimeout(wheelHudTimer);
    wheelHudTimer = setTimeout(() => {
      wheelHudTimer = null;
      if (wheelHudEl) wheelHudEl.classList.remove("visible");
    }, 750);
  }

  function syncEaselCursorRing() {
    if (!cursorRingEl || !engine.displayCanvas) return;
    if (!lastCanvasPointerPos.inside || tvState.view !== "easel" || tvState.signModalOpen) {
      cursorRingEl.classList.add("hidden");
      return;
    }
    const rect = engine.displayCanvas.getBoundingClientRect();
    const scale = rect.width > 0 ? rect.width / engine.width : 1;
    const dia = Math.max(6, Math.min(260, tvState.brushSize * scale));
    cursorRingEl.classList.remove("hidden");
    cursorRingEl.style.width = `${dia}px`;
    cursorRingEl.style.height = `${dia}px`;
    cursorRingEl.style.transform = `translate3d(${(lastCanvasPointerPos.x - dia * 0.5).toFixed(1)}px, ${(lastCanvasPointerPos.y - dia * 0.5).toFixed(1)}px, 0)`;
  }

  function handleKeyDown(e) {
    if (!tvState.open) return false;
    const tag = (e.target?.tagName || "").toLowerCase();
    const isInput = tag === "input" || tag === "textarea" || tag === "select";

    if (e.key === "Escape") {
      if (tvState.signModalOpen) {
        tvState.signModalOpen = false;
        render();
        return true;
      }
      if (tvState.selectedPaintingId) {
        tvState.selectedPaintingId = null;
        tvState.confirmDeleteId = null;
        render();
        return true;
      }
      if (tvState.view === "setup") {
        tvState.view = "gallery";
        render();
        return true;
      }
      return false;
    }

    if (tvState.view !== "easel" || tvState.signModalOpen || isInput) return false;

    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "z") {
      e.preventDefault();
      if (e.shiftKey ? engine.redo() : engine.undo()) {
        syncUndoButtons();
      }
      return true;
    }
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "y") {
      e.preventDefault();
      if (engine.redo()) syncUndoButtons();
      return true;
    }
    if (e.key === "[" || e.key === "]") {
      e.preventDefault();
      const bm = currentBrushMeta();
      tvState.brushSize = stepTvBrushSize(tvState.brushSize, e.key === "]" ? 1 : -1, bm.minSize, bm.maxSize);
      renderEaselControlsOnly();
      syncEaselCursorRing();
      return true;
    }
    if (e.key.toLowerCase() === "t" && !e.ctrlKey && !e.metaKey) {
      if (engine.maskId !== "none") {
        e.preventDefault();
        const applied = engine.toggleTapeApplied();
        showNotice(applied ? `Masking tape applied (${maskLabelById(engine.maskId)})` : "Masking tape peeled off!", 1700);
        renderEaselControlsOnly();
        return true;
      }
    }
    const idx = Number(e.key) - 1;
    if (!e.ctrlKey && !e.metaKey && !e.altKey && idx >= 0 && idx < TV_BRUSHES.length) {
      e.preventDefault();
      selectBrush(TV_BRUSHES[idx].id);
      syncEaselCursorRing();
      return true;
    }
    return false;
  }

  function syncUndoButtons() {
    const u = rootEl.querySelector("#tv-btn-undo");
    const r = rootEl.querySelector("#tv-btn-redo");
    if (u) u.disabled = !engine.canUndo();
    if (r) r.disabled = !engine.canRedo();
  }

  function renderEaselControlsOnly() {
    if (tvState.view !== "easel") return;
    const bm = currentBrushMeta();
    const mm = currentMixMeta();
    const pm = currentPigmentMeta();

    rootEl.querySelectorAll("[data-tv-brush]").forEach((el) => {
      const sel = el.dataset.tvBrush === tvState.brushId;
      el.classList.toggle("selected", sel);
      el.setAttribute("aria-pressed", sel ? "true" : "false");
    });
    rootEl.querySelectorAll("[data-tv-mix]").forEach((el) => {
      const sel = el.dataset.tvMix === tvState.mixMode;
      el.classList.toggle("selected", sel);
      el.setAttribute("aria-pressed", sel ? "true" : "false");
    });
    rootEl.querySelectorAll("[data-tv-pigment]").forEach((el) => {
      const sel = el.dataset.tvPigment.toLowerCase() === tvState.colorHex.toLowerCase();
      el.classList.toggle("selected", sel);
      el.setAttribute("aria-pressed", sel ? "true" : "false");
    });

    const tipEl = rootEl.querySelector("#tv-brush-tip");
    if (tipEl) tipEl.textContent = `${bm.name}: ${bm.tip}`;
    const mixTipEl = rootEl.querySelector("#tv-mix-tip");
    if (mixTipEl) mixTipEl.textContent = mm.tip;
    const pigNameEl = rootEl.querySelector("#tv-pigment-name");
    if (pigNameEl) pigNameEl.textContent = pm.name;

    const sizeSlider = rootEl.querySelector("#tv-size-slider");
    const sizeLabel = rootEl.querySelector("#tv-size-label");
    if (sizeSlider) {
      sizeSlider.min = String(bm.minSize);
      sizeSlider.max = String(bm.maxSize);
      sizeSlider.step = bm.maxSize <= 12 ? "0.2" : "1";
      sizeSlider.value = String(tvState.brushSize);
    }
    if (sizeLabel) {
      sizeLabel.textContent = `SIZE ${bm.maxSize <= 12 ? Number(tvState.brushSize).toFixed(1) : Math.round(tvState.brushSize)}px`;
    }
    const loadSlider = rootEl.querySelector("#tv-load-slider");
    const loadLabel = rootEl.querySelector("#tv-load-label");
    if (loadSlider) loadSlider.value = String(tvState.paintLoad);
    if (loadLabel) loadLabel.textContent = `PAINT LOAD ${Math.round(tvState.paintLoad * 100)}%`;

    const maskSel = rootEl.querySelector("#tv-mask-select");
    if (maskSel) maskSel.value = engine.maskId;
    const peelBtn = rootEl.querySelector("#tv-btn-peel-tape");
    if (peelBtn) {
      peelBtn.disabled = engine.maskId === "none";
      peelBtn.textContent = engine.tapeApplied ? "Peel Tape" : "Re-apply Tape";
      peelBtn.classList.toggle("peeled", !engine.tapeApplied && engine.maskId !== "none");
    }
    const flipHorizonBtn = rootEl.querySelector("#tv-btn-flip-horizon");
    if (flipHorizonBtn) {
      const isHorizon = engine.maskId === "horizon_sky" || engine.maskId === "horizon_water";
      flipHorizonBtn.classList.toggle("hidden", !isHorizon);
      flipHorizonBtn.textContent = engine.maskId === "horizon_sky" ? "Flip Tape to Sky" : "Flip Tape to Water";
    }
    syncUndoButtons();
  }

  function filteredGalleryPaintings() {
    const uid = getUser()?.uid || null;
    let list = [...tvState.paintings];
    if (tvState.sort === "mine") {
      list = uid ? list.filter((p) => p.userId === uid) : [];
    }
    if (tvState.sort === "admired") {
      list.sort((a, b) => {
        const ca = tvState.admiresByPainting.get(a.id)?.count || 0;
        const cb = tvState.admiresByPainting.get(b.id)?.count || 0;
        if (cb !== ca) return cb - ca;
        return (b.createdAtMs || 0) - (a.createdAtMs || 0);
      });
    } else {
      list.sort((a, b) => (b.createdAtMs || 0) - (a.createdAtMs || 0));
    }
    return list;
  }

  function renderGalleryMarkup() {
    const user = getUser();
    const list = filteredGalleryPaintings();
    const selected = tvState.selectedPaintingId
      ? tvState.paintings.find((p) => p.id === tvState.selectedPaintingId) || null
      : null;

    return `
      <div class="tv-gallery-shell">
        <header class="tv-topbar">
          <div class="tv-topbar-left">
            <button type="button" class="pill-btn space-pill tv-space-pill" id="tv-btn-spaces" title="Switch Wall Space">
              <span class="space-tone-dot" style="background:#466B2F;" aria-hidden="true"></span>
              <span>TV Painters</span>
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="6 9 12 15 18 9"/></svg>
            </button>
            <div class="tv-brand-sub">
              <span class="tv-brand-eyebrow">WET-ON-WET STUDIO + GALLERY</span>
              <span class="tv-brand-count">${tvState.paintings.length} framed painting${tvState.paintings.length === 1 ? "" : "s"}</span>
            </div>
          </div>
          <div class="tv-topbar-actions">
            <div class="tv-filter-pills" role="tablist" aria-label="Filter gallery paintings">
              <button type="button" class="tv-filter-pill ${tvState.sort === "newest" ? "selected" : ""}" data-tv-sort="newest">Newest</button>
              <button type="button" class="tv-filter-pill ${tvState.sort === "admired" ? "selected" : ""}" data-tv-sort="admired">Most Admired</button>
              ${user ? `<button type="button" class="tv-filter-pill ${tvState.sort === "mine" ? "selected" : ""}" data-tv-sort="mine">My Canvases</button>` : ""}
            </div>
            <button type="button" class="pill-btn tv-refresh-btn" id="tv-btn-refresh" title="Refresh Gallery" aria-label="Refresh Gallery">
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 12a9 9 0 1 1-2.64-6.36"/><polyline points="21 3 21 9 15 9"/></svg>
            </button>
            <button type="button" class="btn terracotta tv-paint-cta" id="tv-btn-start-paint">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m9.06 11.9 8.07-8.06a2.85 2.85 0 1 1 4.03 4.03l-8.06 8.08"/><path d="M7.07 14.94c-1.66 0-3 1.35-3 3.02 0 1.33-2.5 1.52-2 2.02 1.08 1.1 2.49 2.02 4 2.02 2.2 0 4-1.8 4-4.04a3.01 3.01 0 0 0-3-3.02z"/></svg>
              <span>${user ? (engine.hasPainted ? "Resume Easel" : "Paint a Canvas") : "Sign In to Paint"}</span>
            </button>
            <button type="button" class="pill-btn tv-back-wall-btn" id="tv-btn-exit-public" title="Return to Public Wall">
              ← Public Wall
            </button>
          </div>
        </header>

        <main class="tv-gallery-main">
          ${tvState.loading && !tvState.loadedOnce ? `
            <div class="tv-gallery-empty">
              <h3>Opening the Gallery Doors…</h3>
              <p>Loading signed wet-on-wet oil canvases.</p>
            </div>
          ` : list.length === 0 ? `
            <div class="tv-gallery-empty">
              <div class="tv-empty-frame" aria-hidden="true"></div>
              <h3>${tvState.sort === "mine" ? "You haven't hung a canvas yet" : "The Gallery Wall awaits its first canvas"}</h3>
              <p>${user
                ? "Set up a stretched linen canvas with Fluid White or Black Gesso, lay in a classic sunset or mountain peak, sign the corner, and hang it here for everyone to browse."
                : "Anyone can browse the TV Painters Gallery wall. Sign in to set up your own wet-on-wet easel and hang signed paintings here!"}</p>
              <button type="button" class="btn terracotta" id="tv-btn-empty-paint">${user ? "Start Your First Painting" : "Sign In to Paint"}</button>
            </div>
          ` : `
            <div class="tv-gallery-grid">
              ${list.map((p) => {
                const adm = tvState.admiresByPainting.get(p.id) || { count: 0, admiredByMe: false };
                const highlight = tvState.justPublishedId === p.id;
                return `
                  <article class="tv-frame-card ${highlight ? "newly-hung" : ""}" data-tv-open-painting="${escapeHtml(p.id)}" tabindex="0" role="button" aria-label="${escapeHtml(p.title || "Untitled Painting")} by ${escapeHtml(p.authorName)}">
                    <div class="tv-wood-frame">
                      <div class="tv-linen-mat">
                        <img class="tv-painting-img" src="${escapeHtml(p.imageDataUrl)}" alt="${escapeHtml(p.title || "Oil painting")} by ${escapeHtml(p.authorName)}" style="aspect-ratio:${p.width}/${p.height};" loading="lazy" />
                      </div>
                    </div>
                    <div class="tv-plaque">
                      <div class="tv-plaque-main">
                        <div class="tv-plaque-title">${escapeHtml(p.title || "Untitled Study")}</div>
                        <div class="tv-plaque-meta">${escapeHtml(p.authorName)} · ${escapeHtml(formatDateShort(p.createdAtMs))}</div>
                      </div>
                      <div class="tv-plaque-right">
                        <span class="tv-plaque-ratio">${escapeHtml(p.aspectRatio)}</span>
                        ${adm.count > 0 ? `<span class="tv-plaque-admire ${adm.admiredByMe ? "admired" : ""}">♥ ${adm.count}</span>` : ""}
                      </div>
                    </div>
                  </article>
                `;
              }).join("")}
            </div>
          `}
        </main>

        ${selected ? renderLightboxMarkup(selected) : ""}
      </div>
    `;
  }

  function renderLightboxMarkup(p) {
    const user = getUser();
    const adm = tvState.admiresByPainting.get(p.id) || { count: 0, admiredByMe: false };
    const isMine = Boolean(user && p.userId === user.uid);
    const canDelete = isMine || Boolean(canModerate && canModerate());
    const confirmingDelete = tvState.confirmDeleteId === p.id;
    return `
      <div class="tv-lightbox-backdrop" id="tv-lightbox-backdrop" role="dialog" aria-modal="true" aria-label="${escapeHtml(p.title || "Untitled Study")}">
        <div class="tv-lightbox-card">
          <div class="tv-lightbox-header">
            <div>
              <h2 class="tv-lightbox-title">${escapeHtml(p.title || "Untitled Study")}</h2>
              <div class="tv-lightbox-sub">
                Painted by <strong>${escapeHtml(p.authorName)}</strong> · ${escapeHtml(formatDateShort(p.createdAtMs))} · ${escapeHtml(p.aspectRatio)} · ${escapeHtml(primerLabelById(p.primer))}${p.maskUsed && p.maskUsed !== "none" ? ` · ${escapeHtml(maskLabelById(p.maskUsed))} Mask` : ""}
              </div>
            </div>
            <button type="button" class="minimap-close" id="tv-btn-close-lightbox" aria-label="Close painting inspection">✕</button>
          </div>
          <div class="tv-lightbox-stage">
            <div class="tv-wood-frame large">
              <div class="tv-linen-mat">
                <img src="${escapeHtml(p.imageDataUrl)}" alt="${escapeHtml(p.title || "Oil painting")}" />
              </div>
            </div>
          </div>
          <div class="tv-lightbox-footer">
            <div class="tv-lightbox-actions-left">
              ${!isMine ? `
                <button type="button" class="btn ${adm.admiredByMe ? "terracotta" : ""}" id="tv-btn-admire-painting">
                  ${adm.admiredByMe ? "♥ Admired" : "♡ Admire"}${adm.count > 0 ? ` (${adm.count})` : ""}
                </button>
              ` : `<span class="badge sage">YOUR PAINTING${adm.count > 0 ? ` · ♥ ${adm.count}` : ""}</span>`}
              <a class="btn" href="${escapeHtml(p.imageDataUrl)}" download="${escapeHtml((p.title || "tv-painting").toLowerCase().replace(/[^a-z0-9]+/g, "-") || "tv-painting")}.jpg" style="text-decoration:none;">Download JPG</a>
            </div>
            ${canDelete ? (
              confirmingDelete ? `
                <div class="tv-lightbox-actions-right">
                  <button type="button" class="btn danger" id="tv-btn-confirm-delete">Confirm Remove</button>
                  <button type="button" class="btn" id="tv-btn-cancel-delete">Cancel</button>
                </div>
              ` : `
                <button type="button" class="quiet-action-link danger" id="tv-btn-request-delete">Remove from Gallery</button>
              `
            ) : ""}
          </div>
        </div>
      </div>
    `;
  }

  function renderSetupMarkup() {
    return `
      <div class="tv-setup-shell">
        <div class="tv-setup-card">
          <div class="sheet-header">
            <div>
              <span class="tv-brand-eyebrow">TV PAINTERS STUDIO</span>
              <h2 class="sheet-title" style="margin-top:2px;">Prepare Your Stretched Canvas</h2>
              <p class="sheet-subtitle">Pick a canvas proportion, wet primer coat, and optional classic masking tape before stepping up to the easel.</p>
            </div>
            <button type="button" class="minimap-close" id="tv-btn-setup-cancel" aria-label="Back to Gallery">✕</button>
          </div>

          <div class="tv-setup-section">
            <div class="tv-setup-label">1. CANVAS PROPORTION</div>
            <div class="tv-ratio-grid">
              ${TV_ASPECT_RATIOS.map((r) => `
                <button type="button" class="tv-choice-card ${tvState.setupRatio === r.id ? "selected" : ""}" data-tv-setup-ratio="${r.id}">
                  <span class="tv-ratio-thumb ratio-${r.id.replace(":", "x")}" aria-hidden="true"></span>
                  <strong>${escapeHtml(r.label)}</strong>
                  <span>${escapeHtml(r.subtitle)}</span>
                </button>
              `).join("")}
            </div>
          </div>

          <div class="tv-setup-section">
            <div class="tv-setup-label">2. WET PRIMER BASE COAT</div>
            <div class="tv-primer-grid">
              ${TV_PRIMERS.map((p) => `
                <button type="button" class="tv-choice-card row ${tvState.setupPrimer === p.id ? "selected" : ""}" data-tv-setup-primer="${p.id}">
                  <span class="tv-primer-swatch" style="background:${p.hex};" aria-hidden="true"></span>
                  <div class="tv-choice-copy">
                    <strong>${escapeHtml(p.label)}</strong>
                    <span>${escapeHtml(p.subtitle)}</span>
                  </div>
                </button>
              `).join("")}
            </div>
          </div>

          <div class="tv-setup-section">
            <div class="tv-setup-label">3. CLASSIC MASKING TAPE (OPTIONAL — CAN CHANGE OR PEEL LIVE)</div>
            <div class="tv-mask-grid">
              ${TV_MASKS.map((m) => `
                <button type="button" class="tv-choice-card compact ${tvState.setupMask === m.id ? "selected" : ""}" data-tv-setup-mask="${m.id}">
                  <strong>${escapeHtml(m.label)}</strong>
                  <span>${escapeHtml(m.subtitle)}</span>
                </button>
              `).join("")}
            </div>
          </div>

          <div class="tv-setup-footer">
            <button type="button" class="btn" id="tv-btn-setup-back">Back to Gallery</button>
            <button type="button" class="btn terracotta" id="tv-btn-setup-launch">Step Up to Easel →</button>
          </div>
        </div>
      </div>
    `;
  }

  function renderEaselMarkup() {
    const bm = currentBrushMeta();
    const mm = currentMixMeta();
    const pm = currentPigmentMeta();
    const isHorizon = engine.maskId === "horizon_sky" || engine.maskId === "horizon_water";
    return `
      <div class="tv-easel-shell">
        <header class="tv-easel-topbar">
          <div class="tv-easel-top-left">
            <button type="button" class="pill-btn" id="tv-btn-back-gallery">← Gallery</button>
            <span class="tv-canvas-badge">${escapeHtml(engine.aspectRatio)} · ${escapeHtml(primerLabelById(engine.primer))}</span>
            <button type="button" class="pill-btn" id="tv-btn-new-canvas" title="Choose a different canvas ratio or primer">New Canvas</button>
          </div>
          <div class="tv-easel-top-center">
            <button type="button" class="dock-icon-btn tv-top-icon" id="tv-btn-undo" title="Undo (Ctrl+Z)" aria-label="Undo" ${engine.canUndo() ? "" : "disabled"}>
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 14 4 9l5-5"/><path d="M4 9h10.5a5.5 5.5 0 0 1 0 11H11"/></svg>
            </button>
            <button type="button" class="dock-icon-btn tv-top-icon" id="tv-btn-redo" title="Redo (Ctrl+Y)" aria-label="Redo" ${engine.canRedo() ? "" : "disabled"}>
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m15 14 5-5-5-5"/><path d="M20 9H9.5a5.5 5.5 0 0 0 0 11H13"/></svg>
            </button>
            <div class="tv-tape-controls">
              <select id="tv-mask-select" class="tv-mask-select" aria-label="Masking tape option">
                ${TV_MASKS.map((m) => `<option value="${m.id}" ${engine.maskId === m.id ? "selected" : ""}>Tape: ${escapeHtml(m.shortLabel)}</option>`).join("")}
              </select>
              <button type="button" class="tv-tape-btn ${!engine.tapeApplied && engine.maskId !== "none" ? "peeled" : ""}" id="tv-btn-peel-tape" ${engine.maskId === "none" ? "disabled" : ""} title="Peel or re-apply masking tape (T)">
                ${engine.tapeApplied ? "Peel Tape" : "Re-apply Tape"}
              </button>
              <button type="button" class="tv-tape-btn ${isHorizon ? "" : "hidden"}" id="tv-btn-flip-horizon">
                ${engine.maskId === "horizon_sky" ? "Flip Tape to Sky" : "Flip Tape to Water"}
              </button>
            </div>
            <button type="button" class="pill-btn" id="tv-btn-clear-canvas" title="Wipe canvas back to fresh primer">Clear</button>
          </div>
          <div class="tv-easel-top-right">
            <button type="button" class="btn terracotta tv-sign-btn" id="tv-btn-open-sign">
              ✍️ Sign &amp; Hang
            </button>
          </div>
        </header>

        <div class="tv-easel-workspace">
          <div class="tv-easel-stage" id="tv-easel-stage">
            <div class="tv-easel-frame-wrap">
              <canvas id="tv-easel-canvas" class="tv-easel-canvas" width="${engine.width}" height="${engine.height}" aria-label="Wet-on-wet oil painting canvas"></canvas>
              <div class="tv-easel-ledge" aria-hidden="true"></div>
            </div>
            <div id="tv-brush-cursor-ring" class="tv-brush-cursor-ring hidden" aria-hidden="true"></div>
            <div id="tv-wheel-hud" class="tv-wheel-hud" aria-hidden="true"></div>
          </div>

          <aside class="tv-studio-sidebar" aria-label="Wet-on-wet brushes, mixing options, and oil pigments">
            <section class="tv-panel-block">
              <div class="tv-panel-head">
                <span class="tv-panel-label">STUDIO BRUSHES &amp; KNIFE</span>
                <span class="tv-panel-hint">Keys 1–6 · Scroll = size</span>
              </div>
              <div class="tv-brush-grid">
                ${TV_BRUSHES.map((b, idx) => `
                  <button type="button" class="tv-brush-btn ${tvState.brushId === b.id ? "selected" : ""}" data-tv-brush="${b.id}" aria-pressed="${tvState.brushId === b.id ? "true" : "false"}" title="${escapeHtml(b.name)} (${idx + 1})">
                    ${brushIconSvg(b.id)}
                    <span>${escapeHtml(b.shortName)}</span>
                  </button>
                `).join("")}
              </div>
              <p id="tv-brush-tip" class="tv-helper-tip">${escapeHtml(bm.name)}: ${escapeHtml(bm.tip)}</p>
            </section>

            <section class="tv-panel-block">
              <div class="tv-panel-head">
                <span class="tv-panel-label">OIL MIXING OPTIONS</span>
              </div>
              <div class="tv-mix-row">
                ${TV_MIX_MODES.map((m) => `
                  <button type="button" class="tv-mix-chip ${tvState.mixMode === m.id ? "selected" : ""}" data-tv-mix="${m.id}" aria-pressed="${tvState.mixMode === m.id ? "true" : "false"}">
                    ${escapeHtml(m.shortName)}
                  </button>
                `).join("")}
              </div>
              <p id="tv-mix-tip" class="tv-helper-tip">${escapeHtml(mm.tip)}</p>
            </section>

            <section class="tv-panel-block">
              <div class="tv-panel-head">
                <span class="tv-panel-label">CLASSIC LANDSCAPE OILS</span>
                <span id="tv-pigment-name" class="tv-pigment-name">${escapeHtml(pm.name)}</span>
              </div>
              <div class="tv-pigment-grid">
                ${TV_PIGMENTS.map((p) => {
                  const sel = p.hex.toLowerCase() === tvState.colorHex.toLowerCase();
                  return `
                    <button type="button" class="tv-oil-dab ${sel ? "selected" : ""} ${isLightHex(p.hex) ? "light" : ""}" data-tv-pigment="${p.hex}" style="background:${p.hex};" title="${escapeHtml(p.name)}" aria-label="${escapeHtml(p.name)}" aria-pressed="${sel ? "true" : "false"}"></button>
                  `;
                }).join("")}
              </div>
            </section>

            <section class="tv-panel-block">
              <div class="tv-slider-row">
                <span id="tv-size-label" class="tv-slider-label">SIZE ${bm.maxSize <= 12 ? Number(tvState.brushSize).toFixed(1) : Math.round(tvState.brushSize)}px</span>
                <input id="tv-size-slider" type="range" min="${bm.minSize}" max="${bm.maxSize}" step="${bm.maxSize <= 12 ? "0.2" : "1"}" value="${tvState.brushSize}" aria-label="Brush size" />
              </div>
              <div class="tv-slider-row">
                <span id="tv-load-label" class="tv-slider-label">PAINT LOAD ${Math.round(tvState.paintLoad * 100)}%</span>
                <input id="tv-load-slider" type="range" min="0.15" max="1" step="0.05" value="${tvState.paintLoad}" aria-label="Paint load" />
              </div>
            </section>
          </aside>
        </div>

        ${tvState.signModalOpen ? renderSignModalMarkup() : ""}
      </div>
    `;
  }

  function renderSignModalMarkup() {
    const authorName = getArtistName();
    return `
      <div class="tv-lightbox-backdrop" id="tv-sign-backdrop" role="dialog" aria-modal="true" aria-label="Sign and publish painting to TV Painters Gallery">
        <div class="tv-sign-card">
          <div class="sheet-header">
            <div>
              <span class="tv-brand-eyebrow">FINISH &amp; PUBLISH</span>
              <h2 class="sheet-title" style="margin-top:2px;">Sign &amp; Hang Your Canvas</h2>
              <p class="sheet-subtitle">Once published, your framed painting hangs on the TV Painters Gallery wall for anyone to browse.</p>
            </div>
            <button type="button" class="minimap-close" id="tv-btn-close-sign" aria-label="Close">✕</button>
          </div>

          ${!engine.usedLiner ? `
            <div class="tv-sign-reminder">
              <div>
                <strong>Want to sign the corner first?</strong>
                <span>Pick up the Script Liner dipped in Bright Red (Thin Paint) to hand-sign your canvas before hanging it.</span>
              </div>
              <button type="button" class="btn light" id="tv-btn-grab-signer">Grab Script Liner</button>
            </div>
          ` : `
            <div class="tv-sign-reminder signed">
              <div>
                <strong>Looking signed and ready!</strong>
                <span>Need another touch with the Script Liner? You can always hop back to the canvas before confirming.</span>
              </div>
              <button type="button" class="btn" id="tv-btn-grab-signer">Touch Up Signature</button>
            </div>
          `}

          <div class="tv-sign-preview-wrap">
            <div class="tv-wood-frame preview">
              <div class="tv-linen-mat">
                <img src="${escapeHtml(tvState.signPreviewUrl)}" alt="Preview of your painting" />
              </div>
            </div>
          </div>

          <div class="tv-sign-form">
            <label class="tv-setup-label" for="tv-sign-title-input">PAINTING TITLE (OPTIONAL)</label>
            <input id="tv-sign-title-input" class="text-input" maxlength="60" value="${escapeHtml(tvState.signTitle)}" placeholder="e.g. Twilight Over Pine Ridge" />
            <div class="tv-sign-credit">
              Museum plaque credit: <strong>${escapeHtml(authorName)}</strong> · ${escapeHtml(engine.aspectRatio)} · ${escapeHtml(primerLabelById(engine.primer))}
            </div>
          </div>

          <div class="tv-setup-footer">
            <button type="button" class="btn" id="tv-btn-sign-cancel" ${tvState.publishing ? "disabled" : ""}>Keep Painting</button>
            <button type="button" class="btn terracotta" id="tv-btn-confirm-publish" ${tvState.publishing ? "disabled" : ""}>
              ${tvState.publishing ? "Hanging in Gallery…" : "Confirm & Hang in Gallery"}
            </button>
          </div>
        </div>
      </div>
    `;
  }

  function bindGalleryEvents() {
    const spacesBtn = rootEl.querySelector("#tv-btn-spaces");
    if (spacesBtn) spacesBtn.onclick = () => onOpenSpaceSwitcher();

    const exitBtn = rootEl.querySelector("#tv-btn-exit-public");
    if (exitBtn) exitBtn.onclick = () => onExitToPublic();

    const refreshBtn = rootEl.querySelector("#tv-btn-refresh");
    if (refreshBtn) refreshBtn.onclick = () => refreshGallery();

    const startBtn = rootEl.querySelector("#tv-btn-start-paint");
    if (startBtn) startBtn.onclick = () => handleStartPaintClick();

    const emptyStartBtn = rootEl.querySelector("#tv-btn-empty-paint");
    if (emptyStartBtn) emptyStartBtn.onclick = () => handleStartPaintClick();

    rootEl.querySelectorAll("[data-tv-sort]").forEach((btn) => {
      btn.onclick = () => {
        tvState.sort = btn.dataset.tvSort || "newest";
        render();
      };
    });

    rootEl.querySelectorAll("[data-tv-open-painting]").forEach((card) => {
      const openCard = () => {
        tvState.selectedPaintingId = card.dataset.tvOpenPainting;
        tvState.confirmDeleteId = null;
        render();
      };
      card.onclick = openCard;
      card.onkeydown = (e) => {
        if (e.key === "Enter" || e.key === " ") {
          e.preventDefault();
          openCard();
        }
      };
    });

    // Lightbox events
    const lbBackdrop = rootEl.querySelector("#tv-lightbox-backdrop");
    if (lbBackdrop) {
      lbBackdrop.onclick = (e) => {
        if (e.target === lbBackdrop) {
          tvState.selectedPaintingId = null;
          tvState.confirmDeleteId = null;
          render();
        }
      };
    }
    const closeLb = rootEl.querySelector("#tv-btn-close-lightbox");
    if (closeLb) {
      closeLb.onclick = () => {
        tvState.selectedPaintingId = null;
        tvState.confirmDeleteId = null;
        render();
      };
    }
    const admireBtn = rootEl.querySelector("#tv-btn-admire-painting");
    if (admireBtn && tvState.selectedPaintingId) {
      admireBtn.onclick = async () => {
        const user = getUser();
        if (!user) {
          onRequestSignIn("tv_painters");
          return;
        }
        const p = tvState.paintings.find((item) => item.id === tvState.selectedPaintingId);
        if (!p) return;
        const cur = tvState.admiresByPainting.get(p.id) || { count: 0, admiredByMe: false };
        try {
          const nowAdmired = await cloud.toggleTvPaintingAdmire(user.uid, p.id, p.userId, cur.admiredByMe);
          tvState.admiresByPainting.set(p.id, {
            count: Math.max(0, cur.count + (nowAdmired ? 1 : -1)),
            admiredByMe: nowAdmired
          });
          showNotice(nowAdmired ? `Admired "${p.title || "Untitled Study"}" ♥` : "Removed admire", 1600);
          render();
        } catch (err) {
          showNotice(err?.message || "Unable to update admire.");
        }
      };
    }
    const reqDel = rootEl.querySelector("#tv-btn-request-delete");
    if (reqDel && tvState.selectedPaintingId) {
      reqDel.onclick = () => {
        tvState.confirmDeleteId = tvState.selectedPaintingId;
        render();
      };
    }
    const cancelDel = rootEl.querySelector("#tv-btn-cancel-delete");
    if (cancelDel) {
      cancelDel.onclick = () => {
        tvState.confirmDeleteId = null;
        render();
      };
    }
    const confirmDel = rootEl.querySelector("#tv-btn-confirm-delete");
    if (confirmDel && tvState.selectedPaintingId) {
      confirmDel.onclick = async () => {
        const targetId = tvState.selectedPaintingId;
        try {
          await cloud.deleteTvPainting(targetId);
          tvState.paintings = tvState.paintings.filter((p) => p.id !== targetId);
          tvState.selectedPaintingId = null;
          tvState.confirmDeleteId = null;
          showNotice("Painting removed from the gallery.");
          render();
        } catch (err) {
          showNotice(err?.message || "Unable to remove painting.");
        }
      };
    }
  }

  function bindSetupEvents() {
    const cancel = () => {
      tvState.view = "gallery";
      render();
    };
    const cancelBtn = rootEl.querySelector("#tv-btn-setup-cancel");
    const backBtn = rootEl.querySelector("#tv-btn-setup-back");
    if (cancelBtn) cancelBtn.onclick = cancel;
    if (backBtn) backBtn.onclick = cancel;

    rootEl.querySelectorAll("[data-tv-setup-ratio]").forEach((btn) => {
      btn.onclick = () => {
        tvState.setupRatio = btn.dataset.tvSetupRatio;
        render();
      };
    });
    rootEl.querySelectorAll("[data-tv-setup-primer]").forEach((btn) => {
      btn.onclick = () => {
        tvState.setupPrimer = btn.dataset.tvSetupPrimer;
        render();
      };
    });
    rootEl.querySelectorAll("[data-tv-setup-mask]").forEach((btn) => {
      btn.onclick = () => {
        tvState.setupMask = btn.dataset.tvSetupMask;
        render();
      };
    });

    const launchBtn = rootEl.querySelector("#tv-btn-setup-launch");
    if (launchBtn) {
      launchBtn.onclick = () => {
        engine.initCanvas({
          aspectRatio: tvState.setupRatio,
          primer: tvState.setupPrimer,
          maskId: tvState.setupMask
        });
        tvState.brushId = "brush_2in";
        tvState.brushSize = TV_BRUSHES[0].defaultSize;
        tvState.mixMode = "wet_blend";
        tvState.colorHex = tvState.setupPrimer === "black_gesso" ? TV_PIGMENTS[4].hex : TV_PIGMENTS[10].hex;
        tvState.signTitle = "";
        tvState.view = "easel";
        render();
      };
    }
  }

  function bindEaselEvents() {
    const canvasEl = rootEl.querySelector("#tv-easel-canvas");
    cursorRingEl = rootEl.querySelector("#tv-brush-cursor-ring");
    wheelHudEl = rootEl.querySelector("#tv-wheel-hud");
    engine.attachDisplayCanvas(canvasEl);

    const backBtn = rootEl.querySelector("#tv-btn-back-gallery");
    if (backBtn) {
      backBtn.onclick = () => {
        tvState.view = "gallery";
        render();
      };
    }
    const newCanvasBtn = rootEl.querySelector("#tv-btn-new-canvas");
    if (newCanvasBtn) {
      newCanvasBtn.onclick = () => {
        tvState.setupRatio = engine.aspectRatio;
        tvState.setupPrimer = engine.primer;
        tvState.setupMask = engine.maskId;
        tvState.view = "setup";
        render();
      };
    }
    const undoBtn = rootEl.querySelector("#tv-btn-undo");
    if (undoBtn) {
      undoBtn.onclick = () => {
        if (engine.undo()) syncUndoButtons();
      };
    }
    const redoBtn = rootEl.querySelector("#tv-btn-redo");
    if (redoBtn) {
      redoBtn.onclick = () => {
        if (engine.redo()) syncUndoButtons();
      };
    }
    const clearBtn = rootEl.querySelector("#tv-btn-clear-canvas");
    if (clearBtn) {
      clearBtn.onclick = () => {
        engine.clearToPrimer();
        syncUndoButtons();
        showNotice("Canvas wiped back to fresh primer (Ctrl+Z to undo).", 2000);
      };
    }

    const maskSel = rootEl.querySelector("#tv-mask-select");
    if (maskSel) {
      maskSel.onchange = (e) => {
        engine.setMask(e.target.value);
        renderEaselControlsOnly();
      };
    }
    const peelBtn = rootEl.querySelector("#tv-btn-peel-tape");
    if (peelBtn) {
      peelBtn.onclick = () => {
        const applied = engine.toggleTapeApplied();
        showNotice(applied ? `Masking tape applied (${maskLabelById(engine.maskId)})` : "Masking tape peeled off!", 1800);
        renderEaselControlsOnly();
      };
    }
    const flipHorizonBtn = rootEl.querySelector("#tv-btn-flip-horizon");
    if (flipHorizonBtn) {
      flipHorizonBtn.onclick = () => {
        const next = engine.maskId === "horizon_sky" ? "horizon_water" : "horizon_sky";
        engine.setMask(next);
        showNotice(next === "horizon_water" ? "Tape flipped over sky — pull reflections below!" : "Tape moved to water — paint sky above!", 2000);
        renderEaselControlsOnly();
      };
    }

    rootEl.querySelectorAll("[data-tv-brush]").forEach((btn) => {
      btn.onclick = () => selectBrush(btn.dataset.tvBrush);
    });
    rootEl.querySelectorAll("[data-tv-mix]").forEach((btn) => {
      btn.onclick = () => {
        tvState.mixMode = btn.dataset.tvMix;
        renderEaselControlsOnly();
      };
    });
    rootEl.querySelectorAll("[data-tv-pigment]").forEach((btn) => {
      btn.onclick = () => {
        // Save previous color as secondary marble accent automatically!
        if (tvState.colorHex.toLowerCase() !== btn.dataset.tvPigment.toLowerCase()) {
          tvState.secondaryColorHex = tvState.colorHex;
        }
        tvState.colorHex = btn.dataset.tvPigment;
        if (tvState.mixMode === "clean_blend") {
          tvState.mixMode = "wet_blend";
        }
        renderEaselControlsOnly();
      };
    });

    const sizeSlider = rootEl.querySelector("#tv-size-slider");
    if (sizeSlider) {
      sizeSlider.oninput = (e) => {
        tvState.brushSize = Number(e.target.value);
        renderEaselControlsOnly();
      };
    }
    const loadSlider = rootEl.querySelector("#tv-load-slider");
    if (loadSlider) {
      loadSlider.oninput = (e) => {
        tvState.paintLoad = Number(e.target.value);
        renderEaselControlsOnly();
      };
    }

    // Open Sign & Hang confirmation modal
    const signBtn = rootEl.querySelector("#tv-btn-open-sign");
    if (signBtn) {
      signBtn.onclick = () => {
        tvState.signPreviewUrl = engine.exportPublishedDataUrl();
        tvState.signModalOpen = true;
        render();
      };
    }

    // Sign & Hang modal bindings
    if (tvState.signModalOpen) {
      const closeSign = () => {
        if (tvState.publishing) return;
        tvState.signModalOpen = false;
        render();
      };
      const signBackdrop = rootEl.querySelector("#tv-sign-backdrop");
      if (signBackdrop) {
        signBackdrop.onclick = (e) => { if (e.target === signBackdrop) closeSign(); };
      }
      const closeSignBtn = rootEl.querySelector("#tv-btn-close-sign");
      const cancelSignBtn = rootEl.querySelector("#tv-btn-sign-cancel");
      if (closeSignBtn) closeSignBtn.onclick = closeSign;
      if (cancelSignBtn) cancelSignBtn.onclick = closeSign;

      const grabSignerBtn = rootEl.querySelector("#tv-btn-grab-signer");
      if (grabSignerBtn) {
        grabSignerBtn.onclick = () => {
          tvState.signModalOpen = false;
          tvState.brushId = "script_liner";
          tvState.brushSize = 2.6;
          tvState.mixMode = "thin_paint";
          tvState.colorHex = "#D63D2B"; // Classic Bright Red signature!
          tvState.paintLoad = 0.95;
          if (engine.tapeApplied && engine.maskId !== "none") {
            engine.toggleTapeApplied();
          }
          render();
          showNotice("Script Liner dipped in Bright Red — sign your corner, then click Sign & Hang!", 2800);
        };
      }

      const titleInput = rootEl.querySelector("#tv-sign-title-input");
      if (titleInput) {
        titleInput.oninput = (e) => { tvState.signTitle = e.target.value; };
      }

      const publishBtn = rootEl.querySelector("#tv-btn-confirm-publish");
      if (publishBtn) {
        publishBtn.onclick = async () => {
          const user = getUser();
          if (!user) {
            onRequestSignIn("tv_painters");
            return;
          }
          tvState.publishing = true;
          render();
          try {
            const dataUrl = engine.exportPublishedDataUrl();
            const created = await cloud.publishTvPainting(user.uid, getArtistName(), {
              title: tvState.signTitle,
              aspectRatio: engine.aspectRatio,
              width: engine.width,
              height: engine.height,
              primer: engine.primer,
              maskUsed: engine.usedMaskDuringPainting || "none",
              imageDataUrl: dataUrl
            });
            tvState.paintings.unshift(created);
            tvState.justPublishedId = created.id;
            tvState.signModalOpen = false;
            tvState.publishing = false;
            engine.hasPainted = false;
            tvState.view = "gallery";
            tvState.sort = "newest";
            showNotice(`"${created.title || "Untitled Study"}" is now hanging in the TV Painters Gallery!`, 3200);
            render();
          } catch (err) {
            tvState.publishing = false;
            showNotice(err?.message || "Unable to publish painting.");
            render();
          }
        };
      }
    }

    // Canvas pointer drawing & sun-disc drag + scroll-wheel brush sizing
    if (canvasEl) {
      const toCanvasCoords = (e) => {
        const rect = canvasEl.getBoundingClientRect();
        return {
          x: ((e.clientX - rect.left) / Math.max(1, rect.width)) * engine.width,
          y: ((e.clientY - rect.top) / Math.max(1, rect.height)) * engine.height
        };
      };

      canvasEl.onpointerenter = (e) => {
        if (e.pointerType !== "touch") {
          lastCanvasPointerPos = { x: e.clientX, y: e.clientY, inside: true };
          syncEaselCursorRing();
        }
      };

      canvasEl.onpointerleave = () => {
        lastCanvasPointerPos.inside = false;
        syncEaselCursorRing();
      };

      canvasEl.onpointerdown = (e) => {
        if (e.button !== 0 && e.pointerType === "mouse") return;
        e.preventDefault();
        canvasEl.setPointerCapture?.(e.pointerId);
        engine.activePointerId = e.pointerId;
        const pt = toCanvasCoords(e);

        if (engine.hitTestSunHandle(pt.x, pt.y)) {
          engine.draggingSun = true;
          return;
        }
        engine.draggingSun = false;
        engine.beginStroke(pt.x, pt.y, {
          brushId: tvState.brushId,
          mixMode: tvState.mixMode,
          colorHex: tvState.colorHex,
          secondaryColorHex: tvState.secondaryColorHex,
          brushSize: tvState.brushSize,
          paintLoad: tvState.paintLoad
        }, e.pressure || 0.5);
        syncUndoButtons();
      };

      canvasEl.onpointermove = (e) => {
        if (e.pointerType !== "touch") {
          lastCanvasPointerPos = { x: e.clientX, y: e.clientY, inside: true };
          syncEaselCursorRing();
        }
        if (engine.activePointerId !== null && e.pointerId !== engine.activePointerId) return;
        const pt = toCanvasCoords(e);
        if (engine.draggingSun) {
          engine.moveSunDisc(pt.x, pt.y);
          return;
        }
        if (!engine.isDrawing) {
          canvasEl.style.cursor = engine.hitTestSunHandle(pt.x, pt.y) ? "grab" : "crosshair";
          return;
        }
        engine.continueStroke(pt.x, pt.y, {
          brushId: tvState.brushId,
          mixMode: tvState.mixMode,
          colorHex: tvState.colorHex,
          secondaryColorHex: tvState.secondaryColorHex,
          brushSize: tvState.brushSize,
          paintLoad: tvState.paintLoad
        }, e.pressure || 0.5);
      };

      const finishPointer = (e) => {
        if (engine.activePointerId !== null && e.pointerId !== engine.activePointerId) return;
        engine.activePointerId = null;
        engine.draggingSun = false;
        if (engine.isDrawing) {
          engine.endStroke();
          syncUndoButtons();
        }
      };
      canvasEl.onpointerup = finishPointer;
      canvasEl.onpointercancel = finishPointer;

      canvasEl.addEventListener("wheel", (e) => {
        if (engine.isDrawing || tvState.signModalOpen) return;
        e.preventDefault();
        const dominant = Math.abs(e.deltaY) >= Math.abs(e.deltaX) ? e.deltaY : e.deltaX;
        const dir = dominant < 0 ? 1 : dominant > 0 ? -1 : 0;
        if (!dir) return;
        if (e.shiftKey) {
          const nextPct = Math.max(15, Math.min(100, Math.round(tvState.paintLoad * 100) + dir * 5));
          tvState.paintLoad = Number((nextPct / 100).toFixed(2));
          renderEaselControlsOnly();
          showEaselWheelHud(`${nextPct}% load`, e.clientX, e.clientY);
        } else {
          const bm = currentBrushMeta();
          tvState.brushSize = stepTvBrushSize(tvState.brushSize, dir, bm.minSize, bm.maxSize);
          renderEaselControlsOnly();
          syncEaselCursorRing();
          showEaselWheelHud(`${bm.maxSize <= 12 ? Number(tvState.brushSize).toFixed(1) : Math.round(tvState.brushSize)} px`, e.clientX, e.clientY);
        }
      }, { passive: false });
    }
  }

  function render() {
    if (!tvState.open) return;
    if (tvState.view === "easel") {
      rootEl.innerHTML = renderEaselMarkup();
      bindEaselEvents();
    } else if (tvState.view === "setup") {
      rootEl.innerHTML = renderSetupMarkup();
      bindSetupEvents();
    } else {
      rootEl.innerHTML = renderGalleryMarkup();
      bindGalleryEvents();
    }
  }

  return {
    open,
    close,
    isOpen: () => tvState.open,
    refreshGallery,
    onAuthChanged,
    handleKeyDown,
    openEaselOrSetup: handleStartPaintClick
  };
}
