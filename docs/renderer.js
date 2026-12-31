export const MAX_STROKES_PER_HOUR = 30;
export const WALL_SECTOR_SIZE = 1200;
export const DRAFTING_KIT_UNLOCK_STROKES = 300;
export const STREET_KIT_UNLOCK_STROKES = 1000;

export const DRAFTING_GUIDE_TYPES = [
  { id: "ruler", displayName: "Ruler" },
  { id: "protractor", displayName: "Protractor" },
  { id: "compass", displayName: "Compass" }
];

const VALID_GUIDE_IDS = new Set(DRAFTING_GUIDE_TYPES.map((g) => g.id));

export function sanitizeDraftingGuide(g) {
  if (!g || typeof g !== "object") return null;
  const type = VALID_GUIDE_IDS.has(g.type) ? g.type : "ruler";
  const cx = Math.max(-999000, Math.min(999000, Number(g.cx) || 0));
  const cy = Math.max(-999000, Math.min(999000, Number(g.cy) || 0));
  const minSize = type === "compass" ? 28 : type === "protractor" ? 64 : 80;
  const maxSize = type === "ruler" ? 560 : 460;
  const fallbackSize = type === "ruler" ? 220 : type === "protractor" ? 155 : 125;
  const size = Math.max(minSize, Math.min(maxSize, Number(g.size) || fallbackSize));
  const rawRot = Number(g.rotation) || 0;
  const rotation = ((((rawRot % 360) + 540) % 360) - 180);
  return {
    type,
    cx: Number(cx.toFixed(2)),
    cy: Number(cy.toFixed(2)),
    size: Number(size.toFixed(2)),
    rotation: Number(rotation.toFixed(2))
  };
}

export const STENCIL_SHAPES = [
  { id: "circle", displayName: "Circle" },
  { id: "square", displayName: "Square" },
  { id: "triangle", displayName: "Triangle" },
  { id: "diamond", displayName: "Diamond" },
  { id: "arch", displayName: "Arch" },
  { id: "star", displayName: "Star" }
];

const VALID_STENCIL_IDS = new Set(STENCIL_SHAPES.map((s) => s.id));

export function sanitizeStencil(s) {
  if (!s || typeof s !== "object") return null;
  const shape = VALID_STENCIL_IDS.has(s.shape) ? s.shape : "circle";
  const cx = Math.max(-999000, Math.min(999000, Number(s.cx) || 0));
  const cy = Math.max(-999000, Math.min(999000, Number(s.cy) || 0));
  const size = Math.max(24, Math.min(620, Number(s.size) || 140));
  const rawRot = Number(s.rotation) || 0;
  const rotation = ((((rawRot % 360) + 540) % 360) - 180);
  return {
    shape,
    cx: Number(cx.toFixed(2)),
    cy: Number(cy.toFixed(2)),
    size: Number(size.toFixed(2)),
    rotation: Number(rotation.toFixed(2)),
    invert: Boolean(s.invert)
  };
}

export const ATELIER_TOOLS = [
  {
    id: "stone_scratch",
    displayName: "Stone Scratch",
    shortName: "Scratch",
    subtitle: "Sharp incised stylus groove with sunlit limestone bevel",
    requiredStrokes: 0,
    requiredDays: 0,
    defaultWidth: 3.2,
    minWidth: 1.5,
    maxWidth: 8.0,
    defaultOpacity: 0.88,
    isSecretKit: false,
    isSprayTool: false
  },
  {
    id: "graphite_pencil",
    displayName: "2B Graphite",
    shortName: "Pencil",
    subtitle: "Dry multi-grain lead that catches paper tooth",
    requiredStrokes: 0,
    requiredDays: 0,
    defaultWidth: 4.2,
    minWidth: 1.8,
    maxWidth: 10.0,
    defaultOpacity: 0.78,
    isSecretKit: false,
    isSprayTool: false
  },
  {
    id: "vine_charcoal",
    displayName: "Vine Charcoal",
    shortName: "Charcoal",
    subtitle: "Velvety powdery stick with raw dusty stipple",
    requiredStrokes: 10,
    requiredDays: 2,
    defaultWidth: 9.5,
    minWidth: 4.0,
    maxWidth: 20.0,
    defaultOpacity: 0.74,
    isSecretKit: false,
    isSprayTool: false
  },
  {
    id: "felt_marker",
    displayName: "Felt Marker",
    shortName: "Marker",
    subtitle: "Translucent layered pigment with crisp studio flow",
    requiredStrokes: 25,
    requiredDays: 3,
    defaultWidth: 11.0,
    minWidth: 4.0,
    maxWidth: 22.0,
    defaultOpacity: 0.62,
    isSecretKit: false,
    isSprayTool: false
  },
  {
    id: "sumi_brush",
    displayName: "Sumi Brush",
    shortName: "Ink",
    subtitle: "Expressive velocity-tapered ink with dry bristle edges",
    requiredStrokes: 50,
    requiredDays: 5,
    defaultWidth: 12.0,
    minWidth: 4.0,
    maxWidth: 24.0,
    defaultOpacity: 0.92,
    isSecretKit: false,
    isSprayTool: false
  },
  {
    id: "gouache_paint",
    displayName: "Atelier Gouache",
    shortName: "Paint",
    subtitle: "Rich opaque matte pigment with tactile impasto ridge",
    requiredStrokes: 85,
    requiredDays: 7,
    defaultWidth: 15.0,
    minWidth: 6.0,
    maxWidth: 28.0,
    defaultOpacity: 0.96,
    isSecretKit: false,
    isSprayTool: false
  }
];

export const DRAFTING_KIT_TOOLS = [
  {
    id: "technical_pen",
    displayName: "Technical Fineliner",
    shortName: "Fineliner",
    subtitle: "Razor-uniform architectural ink nib for crisp technical drafting",
    requiredStrokes: DRAFTING_KIT_UNLOCK_STROKES,
    requiredDays: 0,
    defaultWidth: 2.4,
    minWidth: 1.0,
    maxWidth: 6.0,
    defaultOpacity: 0.96,
    isDraftingKit: true,
    isSecretKit: false,
    isSprayTool: false
  },
  {
    id: "blueprint_chalk",
    displayName: "Drafting Chalk",
    shortName: "Chalk",
    subtitle: "Fine architectural drafting chalk with crisp dusty edge tooth",
    requiredStrokes: DRAFTING_KIT_UNLOCK_STROKES,
    requiredDays: 0,
    defaultWidth: 4.6,
    minWidth: 1.6,
    maxWidth: 12.0,
    defaultOpacity: 0.84,
    isDraftingKit: true,
    isSecretKit: false,
    isSprayTool: false
  }
];

export const STREET_KIT_TOOLS = [
  {
    id: "spray_fine",
    displayName: "Fine Cap Spray",
    shortName: "Fine",
    subtitle: "Tight crisp aerosol nozzle for sharp outlines and clean stencil fills",
    requiredStrokes: STREET_KIT_UNLOCK_STROKES,
    requiredDays: 0,
    defaultWidth: 16.0,
    minWidth: 6.0,
    maxWidth: 28.0,
    defaultOpacity: 0.72,
    isDraftingKit: false,
    isSecretKit: true,
    isSprayTool: true
  },
  {
    id: "spray_mist",
    displayName: "Soft Mist Spray",
    shortName: "Mist",
    subtitle: "Feathered low-pressure atmospheric mist for smooth mural fades",
    requiredStrokes: STREET_KIT_UNLOCK_STROKES,
    requiredDays: 0,
    defaultWidth: 30.0,
    minWidth: 12.0,
    maxWidth: 52.0,
    defaultOpacity: 0.48,
    isDraftingKit: false,
    isSecretKit: true,
    isSprayTool: true
  },
  {
    id: "spray_fat",
    displayName: "Fat Cap Spray",
    shortName: "Fat Cap",
    subtitle: "High-pressure muralist cone with dense core and outer spatter grit",
    requiredStrokes: STREET_KIT_UNLOCK_STROKES,
    requiredDays: 0,
    defaultWidth: 36.0,
    minWidth: 16.0,
    maxWidth: 58.0,
    defaultOpacity: 0.68,
    isDraftingKit: false,
    isSecretKit: true,
    isSprayTool: true
  }
];

export const DRAWING_TOOLS = [...ATELIER_TOOLS, ...DRAFTING_KIT_TOOLS, ...STREET_KIT_TOOLS];

export function isDraftingKitUnlocked(totalStrokes) {
  return Number(totalStrokes || 0) >= DRAFTING_KIT_UNLOCK_STROKES;
}

export function isStreetKitUnlocked(totalStrokes) {
  return Number(totalStrokes || 0) >= STREET_KIT_UNLOCK_STROKES;
}

export const ATELIER_PIGMENTS = [
  { name: "Charcoal Ink", hex: "#231F1C", argb: 0xFF231F1C },
  { name: "Warm Graphite", hex: "#565049", argb: 0xFF565049 },
  { name: "Terracotta", hex: "#B84A32", argb: 0xFFB84A32 },
  { name: "Burnt Ochre", hex: "#C98E34", argb: 0xFFC98E34 },
  { name: "Sage Patina", hex: "#426859", argb: 0xFF426859 },
  { name: "Indigo Slate", hex: "#2D4B73", argb: 0xFF2D4B73 },
  { name: "Plum Umber", hex: "#6B3A55", argb: 0xFF6B3A55 },
  { name: "Chalk White", hex: "#FAF6EE", argb: 0xFFFAF6EE }
];

export const MASTER_PIGMENTS = [
  { name: "Lapis Lazuli", hex: "#1F4E8C", argb: 0xFF1F4E8C },
  { name: "Vermilion", hex: "#D63E2A", argb: 0xFFD63E2A },
  { name: "Malachite", hex: "#1E7A56", argb: 0xFF1E7A56 },
  { name: "Gold Leaf", hex: "#D9A436", argb: 0xFFD9A436 },
  { name: "Imperial Violet", hex: "#5E3578", argb: 0xFF5E3578 },
  { name: "Cobalt Teal", hex: "#1D747E", argb: 0xFF1D747E },
  { name: "Raw Sienna", hex: "#A65E2E", argb: 0xFFA65E2E },
  { name: "Rose Madder", hex: "#B54263", argb: 0xFFB54263 }
];

export const ALL_PIGMENTS = [...ATELIER_PIGMENTS, ...MASTER_PIGMENTS];

export const BLEND_MODES = [
  { id: "normal", displayName: "Normal", compositeOp: "source-over" },
  { id: "multiply", displayName: "Multiply", compositeOp: "multiply" },
  { id: "screen", displayName: "Screen", compositeOp: "screen" },
  { id: "overlay", displayName: "Overlay", compositeOp: "overlay" }
];

export function blendModeCompositeOp(raw) {
  switch (String(raw || "normal").toLowerCase()) {
    case "multiply": return "multiply";
    case "screen": return "screen";
    case "overlay": return "overlay";
    default: return "source-over";
  }
}

export function toolById(id) {
  return DRAWING_TOOLS.find((t) => t.id === id) || DRAWING_TOOLS[1];
}

export function isToolUnlocked(tool, totalStrokes, activeDays) {
  if (tool.requiredStrokes === 0 && tool.requiredDays === 0) return true;
  if (tool.isSecretKit || tool.isDraftingKit || tool.requiredDays <= 0) {
    return Number(totalStrokes || 0) >= tool.requiredStrokes;
  }
  return totalStrokes >= tool.requiredStrokes || activeDays >= tool.requiredDays;
}

export function toolProgress(tool, totalStrokes, activeDays) {
  if (isToolUnlocked(tool, totalStrokes, activeDays)) return 1;
  const sp = tool.requiredStrokes > 0 ? Math.min(1, totalStrokes / tool.requiredStrokes) : 0;
  if (tool.isSecretKit || tool.isDraftingKit || tool.requiredDays <= 0) return sp;
  const dp = tool.requiredDays > 0 ? Math.min(1, activeDays / tool.requiredDays) : 0;
  return Math.max(sp, dp);
}

export function isMasterPaletteUnlocked(totalStrokes, activeDays) {
  return ATELIER_TOOLS.every((t) => isToolUnlocked(t, totalStrokes, activeDays));
}

export function masterPaletteProgress(totalStrokes, activeDays) {
  if (isMasterPaletteUnlocked(totalStrokes, activeDays)) return 1;
  const maxStrokes = Math.max(...ATELIER_TOOLS.map((t) => t.requiredStrokes));
  const maxDays = Math.max(...ATELIER_TOOLS.map((t) => t.requiredDays));
  const sp = maxStrokes > 0 ? Math.min(1, totalStrokes / maxStrokes) : 0;
  const dp = maxDays > 0 ? Math.min(1, activeDays / maxDays) : 0;
  return Math.max(sp, dp);
}

export function isMasterPigment(argb) {
  const target = Number(argb);
  return MASTER_PIGMENTS.some((p) => p.argb === target);
}

export function argbToRgba(argb, alphaOverride = null) {
  const num = Number(argb) >>> 0;
  const a = alphaOverride !== null ? alphaOverride : ((num >>> 24) & 255) / 255;
  const r = (num >>> 16) & 255;
  const g = (num >>> 8) & 255;
  const b = num & 255;
  return `rgba(${r}, ${g}, ${b}, ${Math.max(0.02, Math.min(1, a))})`;
}

export function formatPublicArtistName(rawName, fallback = "Wall Artist") {
  const rawTrimmed = String(rawName || "").trim();
  if (!rawTrimmed) return fallback;
  const normalized = (rawTrimmed.includes("@") && !rawTrimmed.includes(" ")
    ? rawTrimmed.split("@")[0].replace(/[._-]+/g, " ")
    : rawTrimmed
  ).trim().replace(/\s+/g, " ");
  if (!normalized) return fallback;
  const lower = normalized.toLowerCase();
  if (["wall artist", "local artist", "artist", "guest sketch"].includes(lower)) {
    return normalized.slice(0, 40);
  }
  const parts = normalized.split(" ").filter(Boolean);
  if (parts.length <= 1) return parts[0].slice(0, 40);
  const firstName = parts[0].slice(0, 36);
  const lastInitial = parts[parts.length - 1].replace(/\.+$/, "").charAt(0).toUpperCase();
  return (lastInitial ? `${firstName} ${lastInitial}.` : firstName).slice(0, 40);
}

export function sanitizeCustomArtistName(rawName, fallback = "Wall Artist") {
  const cleaned = String(rawName || "").trim().replace(/\s+/g, " ");
  if (!cleaned) return fallback;
  return cleaned.slice(0, 40);
}

export function maskRawGoogleNameIfUnchanged(storedName, rawGoogleName, fallback = "Wall Artist") {
  const cleanStored = sanitizeCustomArtistName(storedName, fallback);
  const cleanGoogle = String(rawGoogleName || "").trim().replace(/\s+/g, " ");
  if (cleanGoogle && cleanStored.toLowerCase() === cleanGoogle.toLowerCase()) {
    return formatPublicArtistName(cleanGoogle, fallback);
  }
  return cleanStored;
}

export function sectorCoord(worldVal) {
  return Math.floor(worldVal / WALL_SECTOR_SIZE);
}

export function chunkIdFor(wx, wy) {
  return `c_${sectorCoord(wx)}_${sectorCoord(wy)}`;
}

export function parseSector(chunkId) {
  const parts = String(chunkId || "").split("_");
  if (parts.length !== 3 || parts[0] !== "c") return null;
  const cx = Number.parseInt(parts[1], 10);
  const cy = Number.parseInt(parts[2], 10);
  return Number.isFinite(cx) && Number.isFinite(cy) ? [cx, cy] : null;
}

const SMALL_WALL_THRESHOLD = 48;
const MAX_STROKE_SECTOR_SPAN = 16;
const MAX_QUERY_SECTORS = 96;

export class SpatialStrokeIndex {
  constructor(strokes = []) {
    this.strokes = strokes;
    this.sectors = new Map();
    this.sectorSigs = new Map();
    this._sectorQueryCache = new Map();
    this._visitMarks = null;
    this._visitGen = 0;
    this.oversized = [];
    this.oversizedSig = 0;
    this._indexed = strokes.length > SMALL_WALL_THRESHOLD;

    if (!this._indexed) return;

    for (let i = 0; i < strokes.length; i++) {
      this._indexStrokeAt(i, strokes[i]);
    }
  }

  getStats() {
    return {
      totalStrokes: this.strokes ? this.strokes.length : 0,
      indexedSectors: this.sectors.size,
      oversizedStrokes: this.oversized.length
    };
  }

  _hashStrokeId(id, idx) {
    let h = (idx * 2654435761) | 0;
    if (typeof id === "string") {
      for (let i = 0; i < id.length; i++) {
        h = (Math.imul(h, 31) + id.charCodeAt(i)) | 0;
      }
    }
    return h >>> 0;
  }

  _indexStrokeAt(i, s) {
    const pad = Math.max(24, Number(s.strokeWidth || 6) * 2);
    const minSx = sectorCoord((Number(s.minX) || 0) - pad);
    const maxSx = sectorCoord((Number(s.maxX) || 0) + pad);
    const minSy = sectorCoord((Number(s.minY) || 0) - pad);
    const maxSy = sectorCoord((Number(s.maxY) || 0) + pad);
    const span = (maxSx - minSx + 1) * (maxSy - minSy + 1);
    const h = this._hashStrokeId(s.id, i);

    if (span > MAX_STROKE_SECTOR_SPAN || span <= 0) {
      this.oversized.push(i);
      this.oversizedSig = (Math.imul(this.oversizedSig, 31) + h) >>> 0;
    } else {
      for (let sx = minSx; sx <= maxSx; sx++) {
        for (let sy = minSy; sy <= maxSy; sy++) {
          const key = `${sx}_${sy}`;
          let bucket = this.sectors.get(key);
          if (!bucket) {
            bucket = [];
            this.sectors.set(key, bucket);
          }
          bucket.push(i);
          const prevSig = this.sectorSigs.get(key) || 0;
          this.sectorSigs.set(key, (Math.imul(prevSig, 31) + h) >>> 0);
        }
      }
    }
  }

  /**
   * Incrementally appends newly added strokes in O(k) without rebuilding the full sector grid.
   */
  appendFrom(nextStrokes, previousLength) {
    this.strokes = nextStrokes;
    if (!this._indexed) {
      if (nextStrokes.length > SMALL_WALL_THRESHOLD) {
        this._indexed = true;
        for (let i = 0; i < nextStrokes.length; i++) {
          this._indexStrokeAt(i, nextStrokes[i]);
        }
      }
      return this;
    }
    for (let i = previousLength; i < nextStrokes.length; i++) {
      this._indexStrokeAt(i, nextStrokes[i]);
    }
    return this;
  }

  sectorSignature(sx, sy) {
    if (!this._indexed) {
      const len = this.strokes.length;
      const lastId = len > 0 ? this.strokes[len - 1]?.id || "" : "";
      return `small:${len}:${lastId}`;
    }
    const key = `${sx}_${sy}`;
    const bucket = this.sectors.get(key);
    const bLen = bucket ? bucket.length : 0;
    const bSig = this.sectorSigs.get(key) || 0;
    return `${bLen}:${bSig}:${this.oversized.length}:${this.oversizedSig}`;
  }

  querySector(sx, sy) {
    if (!this._indexed) return this.strokes;
    const key = `${sx}_${sy}`;
    const sig = this.sectorSignature(sx, sy);
    const cached = this._sectorQueryCache.get(key);
    if (cached && cached.sig === sig) {
      return cached.list;
    }

    const bucket = this.sectors.get(key);
    let out;
    if (!bucket && this.oversized.length === 0) {
      out = [];
    } else if (!bucket) {
      out = this.oversized.map((idx) => this.strokes[idx]);
    } else if (this.oversized.length === 0) {
      out = new Array(bucket.length);
      for (let i = 0; i < bucket.length; i++) out[i] = this.strokes[bucket[i]];
    } else {
      // Merge two sorted index arrays in O(n)
      out = [];
      let bi = 0;
      let oi = 0;
      while (bi < bucket.length && oi < this.oversized.length) {
        const a = bucket[bi];
        const b = this.oversized[oi];
        if (a < b) {
          out.push(this.strokes[a]);
          bi++;
        } else if (b < a) {
          out.push(this.strokes[b]);
          oi++;
        } else {
          out.push(this.strokes[a]);
          bi++;
          oi++;
        }
      }
      while (bi < bucket.length) out.push(this.strokes[bucket[bi++]]);
      while (oi < this.oversized.length) out.push(this.strokes[this.oversized[oi++]]);
    }

    if (this._sectorQueryCache.size > 192) {
      const oldest = this._sectorQueryCache.keys().next().value;
      if (oldest !== undefined) this._sectorQueryCache.delete(oldest);
    }
    this._sectorQueryCache.set(key, { sig, list: out });
    return out;
  }

  _ensureVisitBuffer(total) {
    if (!this._visitMarks || this._visitMarks.length < total) {
      const nextCap = Math.max(total, this._visitMarks ? this._visitMarks.length * 2 : 1024);
      this._visitMarks = new Uint32Array(nextCap);
      this._visitGen = 1;
      return this._visitMarks;
    }
    this._visitGen = (this._visitGen + 1) >>> 0;
    if (this._visitGen === 0) {
      this._visitMarks.fill(0);
      this._visitGen = 1;
    }
    return this._visitMarks;
  }

  queryVisible(worldLeft, worldTop, worldRight, worldBottom) {
    const total = this.strokes.length;
    if (total <= SMALL_WALL_THRESHOLD) return this.strokes;

    const minSx = sectorCoord(worldLeft);
    const maxSx = sectorCoord(worldRight);
    const minSy = sectorCoord(worldTop);
    const maxSy = sectorCoord(worldBottom);
    const sectorCount = (maxSx - minSx + 1) * (maxSy - minSy + 1);
    if (sectorCount > MAX_QUERY_SECTORS || sectorCount <= 0) {
      return this.strokes;
    }

    const visited = this._ensureVisitBuffer(total);
    const gen = this._visitGen;
    const matchedIndices = [];

    for (let i = 0; i < this.oversized.length; i++) {
      const idx = this.oversized[i];
      if (visited[idx] !== gen) {
        visited[idx] = gen;
        matchedIndices.push(idx);
      }
    }

    for (let sx = minSx; sx <= maxSx; sx++) {
      for (let sy = minSy; sy <= maxSy; sy++) {
        const bucket = this.sectors.get(`${sx}_${sy}`);
        if (!bucket) continue;
        for (let b = 0; b < bucket.length; b++) {
          const idx = bucket[b];
          if (visited[idx] !== gen) {
            visited[idx] = gen;
            matchedIndices.push(idx);
          }
        }
      }
    }

    if (matchedIndices.length === 0) return [];
    matchedIndices.sort((a, b) => a - b);
    const out = new Array(matchedIndices.length);
    for (let i = 0; i < matchedIndices.length; i++) {
      out[i] = this.strokes[matchedIndices[i]];
    }
    return out;
  }

  queryPoint(wx, wy, pad) {
    return this.queryVisible(wx - pad, wy - pad, wx + pad, wy + pad);
  }
}

function seededRand(seed) {
  let s = (Number(seed) || 1) % 2147483647;
  if (s <= 0) s += 2147483646;
  return () => {
    s = (s * 16807) % 2147483647;
    return (s - 1) / 2147483646;
  };
}

export const GRID_STYLES = [
  { id: "square", label: "Square grid" },
  { id: "dots", label: "Dot grid" },
  { id: "triangles", label: "Triangle grid" },
  { id: "none", label: "No grid" }
];

export const STUDIO_SURFACE_TONES = [
  {
    id: "limestone",
    displayName: "Sunlit Limestone",
    shortName: "Limestone",
    subtitle: "Warm travertine wall like the public gallery",
    bgHex: "#F6F1E7",
    gradCenter: "#FBF8F2",
    gradEdge: "#F0E8DA",
    gridRgb: "92, 78, 62",
    dotRgba: "rgba(74, 62, 50, 0.24)",
    sectorRgba: "rgba(184, 74, 50, 0.19)",
    sectorDotRgba: "rgba(184, 74, 50, 0.34)",
    originRgba: "rgba(184, 74, 50, 0.36)",
    isDark: false
  },
  {
    id: "paper",
    displayName: "Cotton Sketch Paper",
    shortName: "Paper",
    subtitle: "Bright cream archival rag for crisp studies",
    bgHex: "#FAF7F0",
    gradCenter: "#FFFDF8",
    gradEdge: "#F4EFE3",
    gridRgb: "102, 90, 76",
    dotRgba: "rgba(102, 90, 76, 0.20)",
    sectorRgba: "rgba(184, 74, 50, 0.15)",
    sectorDotRgba: "rgba(184, 74, 50, 0.28)",
    originRgba: "rgba(184, 74, 50, 0.32)",
    isDark: false
  },
  {
    id: "slate",
    displayName: "Charcoal Slate",
    shortName: "Slate",
    subtitle: "Deep obsidian stone where bright chalk glows",
    bgHex: "#1F2226",
    gradCenter: "#262A30",
    gradEdge: "#181B1F",
    gridRgb: "234, 226, 210",
    dotRgba: "rgba(234, 226, 210, 0.22)",
    sectorRgba: "rgba(201, 142, 52, 0.24)",
    sectorDotRgba: "rgba(201, 142, 52, 0.42)",
    originRgba: "rgba(201, 142, 52, 0.45)",
    isDark: true
  },
  {
    id: "blueprint",
    displayName: "Atelier Blueprint",
    shortName: "Blueprint",
    subtitle: "Prussian drafting blue for architectural sketches",
    bgHex: "#1B324B",
    gradCenter: "#213C59",
    gradEdge: "#152639",
    gridRgb: "214, 232, 252",
    dotRgba: "rgba(214, 232, 252, 0.26)",
    sectorRgba: "rgba(214, 232, 252, 0.26)",
    sectorDotRgba: "rgba(214, 232, 252, 0.46)",
    originRgba: "rgba(246, 196, 98, 0.50)",
    isDark: true
  }
];

export function studioSurfaceToneById(raw) {
  const clean = String(raw || "").trim().toLowerCase();
  return STUDIO_SURFACE_TONES.find((t) => t.id === clean) || STUDIO_SURFACE_TONES[0];
}

const HALF_SQRT3 = 0.86602540378;
const INV_SQRT3 = 0.57735026919;

const surfaceGradientCache = new WeakMap();

export function drawInfiniteWallSurface(
  ctx,
  w,
  h,
  camera,
  richSurfaceGrain = true,
  gridStyle = "square",
  showOrigin = true,
  surfaceTone = "limestone"
) {
  const tone = studioSurfaceToneById(surfaceTone);
  if (richSurfaceGrain && w > 0 && h > 0) {
    let cached = surfaceGradientCache.get(ctx);
    const key = `${w}|${h}|${tone.id}`;
    if (!cached || cached.key !== key) {
      const grad = ctx.createRadialGradient(w * 0.5, h * 0.35, 10, w * 0.5, h * 0.5, Math.max(w, h) * 0.85);
      grad.addColorStop(0, tone.gradCenter);
      grad.addColorStop(1, tone.gradEdge);
      cached = { key, grad };
      surfaceGradientCache.set(ctx, cached);
    }
    ctx.fillStyle = cached.grad;
  } else {
    ctx.fillStyle = tone.bgHex;
  }
  ctx.fillRect(0, 0, w, h);

  const halfW = w * 0.5;
  const halfH = h * 0.5;
  const zoom = camera.zoom;

  const worldLeft = camera.centerX - halfW / zoom;
  const worldRight = camera.centerX + halfW / zoom;
  const worldTop = camera.centerY - halfH / zoom;
  const worldBottom = camera.centerY + halfH / zoom;

  const style = gridStyle || "square";

  // Adaptive spacing so grid remains crisp and legible across zoom levels without crowding
  const step = zoom >= 0.42 ? 100 : zoom >= 0.14 ? 300 : zoom >= 0.04 ? 1200 : 0;
  const stepScreen = step * zoom;

  if (style === "square") {
    if (step > 0 && stepScreen >= 12) {
      const startX = Math.floor(worldLeft / step) * step;
      const startY = Math.floor(worldTop / step) * step;
      const alpha = zoom >= 0.42 ? (tone.isDark ? 0.14 : 0.155) : (tone.isDark ? 0.11 : 0.13);

      ctx.strokeStyle = `rgba(${tone.gridRgb}, ${alpha})`;
      ctx.lineWidth = 1;
      ctx.beginPath();
      for (let wx = startX; wx <= worldRight; wx += step) {
        const sx = halfW + (wx - camera.centerX) * zoom;
        ctx.moveTo(sx, 0);
        ctx.lineTo(sx, h);
      }
      for (let wy = startY; wy <= worldBottom; wy += step) {
        const sy = halfH + (wy - camera.centerY) * zoom;
        ctx.moveTo(0, sy);
        ctx.lineTo(w, sy);
      }
      ctx.stroke();
    }

    // Subtle sector boundary lines (stride automatically when zoomed far out)
    const sectorStride = Math.max(1, Math.ceil(64 / Math.max(0.0001, WALL_SECTOR_SIZE * zoom)));
    const gridStep = WALL_SECTOR_SIZE * sectorStride;
    const startSecX = Math.floor(worldLeft / gridStep) * gridStep;
    const startSecY = Math.floor(worldTop / gridStep) * gridStep;

    ctx.strokeStyle = tone.sectorRgba;
    ctx.lineWidth = 1.15;
    ctx.beginPath();
    for (let wx = startSecX; wx <= worldRight; wx += gridStep) {
      const sx = halfW + (wx - camera.centerX) * zoom;
      ctx.moveTo(sx, 0);
      ctx.lineTo(sx, h);
    }
    for (let wy = startSecY; wy <= worldBottom; wy += gridStep) {
      const sy = halfH + (wy - camera.centerY) * zoom;
      ctx.moveTo(0, sy);
      ctx.lineTo(w, sy);
    }
    ctx.stroke();
  } else if (style === "dots") {
    if (step > 0 && stepScreen >= 12) {
      const startDotX = Math.floor(worldLeft / step) * step;
      const startDotY = Math.floor(worldTop / step) * step;
      const dotR = Math.max(1.2, Math.min(1.85, 1.35 * Math.sqrt(Math.max(0.5, zoom))));
      const majorDotR = dotR * 1.45;
      const countX = Math.ceil((worldRight - startDotX) / step);
      const countY = Math.ceil((worldBottom - startDotY) / step);

      if (countX <= 120 && countY <= 120) {
        ctx.fillStyle = tone.dotRgba;
        ctx.beginPath();
        for (let wx = startDotX; wx <= worldRight; wx += step) {
          const sx = halfW + (wx - camera.centerX) * zoom;
          const isMajorX = wx % WALL_SECTOR_SIZE === 0;
          for (let wy = startDotY; wy <= worldBottom; wy += step) {
            if (isMajorX && wy % WALL_SECTOR_SIZE === 0) continue;
            const sy = halfH + (wy - camera.centerY) * zoom;
            ctx.moveTo(sx + dotR, sy);
            ctx.arc(sx, sy, dotR, 0, Math.PI * 2);
          }
        }
        ctx.fill();

        const startSecX = Math.floor(worldLeft / WALL_SECTOR_SIZE) * WALL_SECTOR_SIZE;
        const startSecY = Math.floor(worldTop / WALL_SECTOR_SIZE) * WALL_SECTOR_SIZE;
        ctx.fillStyle = tone.sectorDotRgba;
        ctx.beginPath();
        for (let wx = startSecX; wx <= worldRight; wx += WALL_SECTOR_SIZE) {
          const sx = halfW + (wx - camera.centerX) * zoom;
          for (let wy = startSecY; wy <= worldBottom; wy += WALL_SECTOR_SIZE) {
            const sy = halfH + (wy - camera.centerY) * zoom;
            ctx.moveTo(sx + majorDotR, sy);
            ctx.arc(sx, sy, majorDotR, 0, Math.PI * 2);
          }
        }
        ctx.fill();
      }
    }
  } else if (style === "triangles") {
    if (step > 0 && stepScreen >= 12) {
      const side = step;
      const rowHeight = side * HALF_SQRT3;
      const alpha = zoom >= 0.42 ? (tone.isDark ? 0.14 : 0.155) : (tone.isDark ? 0.11 : 0.13);

      ctx.strokeStyle = `rgba(${tone.gridRgb}, ${alpha})`;
      ctx.lineWidth = 1;
      ctx.beginPath();

      const startRow = Math.floor(worldTop / rowHeight) * rowHeight;
      for (let wy = startRow; wy <= worldBottom; wy += rowHeight) {
        const sy = halfH + (wy - camera.centerY) * zoom;
        ctx.moveTo(0, sy);
        ctx.lineTo(w, sy);
      }

      const minN1 = Math.floor((worldLeft - worldBottom * INV_SQRT3) / side);
      const maxN1 = Math.ceil((worldRight - worldTop * INV_SQRT3) / side);
      if (maxN1 - minN1 <= 160) {
        for (let n = minN1; n <= maxN1; n++) {
          const xTop = n * side + worldTop * INV_SQRT3;
          const xBot = n * side + worldBottom * INV_SQRT3;
          ctx.moveTo(halfW + (xTop - camera.centerX) * zoom, 0);
          ctx.lineTo(halfW + (xBot - camera.centerX) * zoom, h);
        }
      }

      const minN2 = Math.floor((worldLeft + worldTop * INV_SQRT3) / side);
      const maxN2 = Math.ceil((worldRight + worldBottom * INV_SQRT3) / side);
      if (maxN2 - minN2 <= 160) {
        for (let n = minN2; n <= maxN2; n++) {
          const xTop = n * side - worldTop * INV_SQRT3;
          const xBot = n * side - worldBottom * INV_SQRT3;
          ctx.moveTo(halfW + (xTop - camera.centerX) * zoom, 0);
          ctx.lineTo(halfW + (xBot - camera.centerX) * zoom, h);
        }
      }

      ctx.stroke();
    }
  }

  if (showOrigin && zoom >= 0.42) {
    drawLimestoneFossils(ctx, w, h, camera, worldLeft, worldRight, worldTop, worldBottom, tone);
  }

  if (showOrigin) {
    const ox = halfW + (0 - camera.centerX) * zoom;
    const oy = halfH + (0 - camera.centerY) * zoom;
    if (ox >= -20 && ox <= w + 20 && oy >= -20 && oy <= h + 20) {
      ctx.strokeStyle = tone.originRgba;
      ctx.lineWidth = 1.5;
      ctx.beginPath();
      ctx.moveTo(ox - 12, oy);
      ctx.lineTo(ox + 12, oy);
      ctx.moveTo(ox, oy - 12);
      ctx.lineTo(ox, oy + 12);
      ctx.stroke();
    }
  }
}

const FOSSIL_ROMAN_NUMERALS = ["IV", "VII", "IX", "XII", "XIV", "XIX", "XXI", "XXIV"];

function hashSectorCoords(sx, sy) {
  let h = (Math.imul(sx | 0, 374761393) + Math.imul(sy | 0, 668265263)) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return (h ^ (h >>> 16)) >>> 0;
}

/**
 * Deterministic lookup for subtle chiseled fossils & mason's marks in a wall sector.
 * Returns null for most sectors (~1 in 32 carry a hidden stone relief, never at origin 0,0).
 */
export function findFossilInSector(sx, sy) {
  if (sx === 0 && sy === 0) return null;
  const h = hashSectorCoords(sx, sy);
  // ~1 in 32 sectors carry an embedded limestone relief
  if ((h & 31) !== 7) return null;
  const kindIdx = (h >>> 5) & 3;
  const kinds = ["ammonite", "mason_mark", "fern", "sundial"];
  const kind = kinds[kindIdx];
  const fracX = 0.22 + (((h >>> 8) & 255) / 255) * 0.56;
  const fracY = 0.22 + (((h >>> 16) & 255) / 255) * 0.56;
  const angleRad = ((((h >>> 24) & 63) / 63) - 0.5) * 1.1;
  const scale = 0.86 + (((h >>> 30) & 3) * 0.1);
  const numeral = FOSSIL_ROMAN_NUMERALS[(h >>> 11) % FOSSIL_ROMAN_NUMERALS.length];
  return {
    key: `${sx},${sy}`,
    sx,
    sy,
    kind,
    worldX: sx * WALL_SECTOR_SIZE + fracX * WALL_SECTOR_SIZE,
    worldY: sy * WALL_SECTOR_SIZE + fracY * WALL_SECTOR_SIZE,
    angleRad,
    scale,
    numeral
  };
}

function traceFossilReliefPath(ctx, kind) {
  ctx.beginPath();
  if (kind === "ammonite") {
    // Logarithmic ammonite spiral + subtle internal chamber septa
    const turns = 2.65;
    const steps = 38;
    for (let i = 0; i <= steps; i++) {
      const t = i / steps;
      const a = t * Math.PI * 2 * turns;
      const r = 2.2 * Math.exp(0.155 * a);
      const px = Math.cos(a) * r;
      const py = Math.sin(a) * r;
      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    for (let s = 14; s <= 36; s += 3) {
      const t = s / steps;
      const a = t * Math.PI * 2 * turns;
      const rOuter = 2.2 * Math.exp(0.155 * a);
      const rInner = rOuter * 0.62;
      ctx.moveTo(Math.cos(a) * rInner, Math.sin(a) * rInner);
      ctx.lineTo(Math.cos(a) * rOuter, Math.sin(a) * rOuter);
    }
  } else if (kind === "mason_mark") {
    // Medieval stonemason's compass-and-plumb benchmark glyph
    ctx.moveTo(0, -24);
    ctx.lineTo(0, 24);
    ctx.moveTo(-13, -10);
    ctx.lineTo(0, -24);
    ctx.lineTo(13, -10);
    ctx.lineTo(-10, 12);
    ctx.lineTo(10, 12);
    ctx.lineTo(-13, -10);
    ctx.moveTo(-16, 0);
    ctx.lineTo(16, 0);
    ctx.moveTo(4, 21);
    ctx.arc(0, 21, 3.2, 0, Math.PI * 2);
  } else if (kind === "fern") {
    // Delicate fossilized botanical frond impression
    ctx.moveTo(-22, 14);
    ctx.quadraticCurveTo(-2, 0, 24, -15);
    const pairs = 6;
    for (let i = 1; i <= pairs; i++) {
      const t = i / (pairs + 0.8);
      const bx = -22 + t * 46;
      const by = 14 - t * 29 - Math.sin(t * Math.PI) * 3.5;
      const len = (1 - Math.abs(t - 0.45) * 1.1) * 13;
      ctx.moveTo(bx, by);
      ctx.lineTo(bx - len * 0.55, by - len * 0.78);
      ctx.moveTo(bx, by);
      ctx.lineTo(bx + len * 0.78, by + len * 0.42);
    }
  } else {
    // Weathered courtyard sundial arc & gnomon tick marks
    ctx.arc(0, 6, 22, Math.PI * 1.12, Math.PI * 1.88);
    ctx.moveTo(-24, 6);
    ctx.lineTo(24, 6);
    for (let i = 0; i <= 6; i++) {
      const a = Math.PI * (1.15 + (i / 6) * 0.7);
      const r1 = 16.5;
      const r2 = i === 3 ? 25 : 22;
      ctx.moveTo(Math.cos(a) * r1, 6 + Math.sin(a) * r1);
      ctx.lineTo(Math.cos(a) * r2, 6 + Math.sin(a) * r2);
    }
    ctx.moveTo(0, 6);
    ctx.lineTo(0, -4);
  }
}

function drawLimestoneFossils(ctx, w, h, camera, worldLeft, worldRight, worldTop, worldBottom, tone) {
  const minSx = Math.floor(worldLeft / WALL_SECTOR_SIZE);
  const maxSx = Math.floor(worldRight / WALL_SECTOR_SIZE);
  const minSy = Math.floor(worldTop / WALL_SECTOR_SIZE);
  const maxSy = Math.floor(worldBottom / WALL_SECTOR_SIZE);
  const count = (maxSx - minSx + 1) * (maxSy - minSy + 1);
  if (count <= 0 || count > 36) return;

  const halfW = w * 0.5;
  const halfH = h * 0.5;
  const zoom = camera.zoom;
  const zoomFade = Math.max(0, Math.min(1, (zoom - 0.42) / 0.45));
  if (zoomFade <= 0.02) return;

  const baseAlpha = (tone.isDark ? 0.14 : 0.15) * zoomFade;
  const shadowColor = tone.isDark
    ? `rgba(255, 245, 225, ${(baseAlpha * 0.85).toFixed(3)})`
    : `rgba(116, 101, 82, ${baseAlpha.toFixed(3)})`;
  const bevelColor = tone.isDark
    ? `rgba(12, 10, 8, ${(baseAlpha * 0.9).toFixed(3)})`
    : `rgba(255, 253, 246, ${(baseAlpha * 1.15).toFixed(3)})`;

  for (let sx = minSx; sx <= maxSx; sx++) {
    for (let sy = minSy; sy <= maxSy; sy++) {
      const fossil = findFossilInSector(sx, sy);
      if (!fossil) continue;
      const px = halfW + (fossil.worldX - camera.centerX) * zoom;
      const py = halfH + (fossil.worldY - camera.centerY) * zoom;
      const margin = 64 * zoom;
      if (px < -margin || px > w + margin || py < -margin || py > h + margin) continue;

      ctx.save();
      ctx.translate(px, py);
      ctx.scale(zoom * fossil.scale, zoom * fossil.scale);
      ctx.rotate(fossil.angleRad);
      ctx.lineCap = "round";
      ctx.lineJoin = "round";

      // Sunlit bottom-right limestone bevel highlight
      ctx.save();
      ctx.translate(0.85, 0.85);
      traceFossilReliefPath(ctx, fossil.kind);
      ctx.strokeStyle = bevelColor;
      ctx.lineWidth = 1.35;
      ctx.stroke();
      ctx.restore();

      // Chiseled limestone recess line
      traceFossilReliefPath(ctx, fossil.kind);
      ctx.strokeStyle = shadowColor;
      ctx.lineWidth = 1.15;
      ctx.stroke();

      if (fossil.kind === "sundial" && fossil.numeral) {
        ctx.font = '600 9px Georgia, "Times New Roman", serif';
        ctx.textAlign = "center";
        ctx.textBaseline = "top";
        ctx.fillStyle = bevelColor;
        ctx.fillText(fossil.numeral, 0.7, 10.7);
        ctx.fillStyle = shadowColor;
        ctx.fillText(fossil.numeral, 0, 10);
      }

      ctx.restore();
    }
  }
}

// Cached world-space Path2D geometry for committed strokes (GPU-transformed during pan/zoom)
const strokeWorldPathCache = new WeakMap();
const HAS_PATH2D = typeof Path2D !== "undefined";

function getStrokeWorldPath(stroke) {
  if (!HAS_PATH2D || !stroke || !stroke.id) return null;
  const xs = stroke.pointsX;
  const ys = stroke.pointsY;
  const count = Math.min(xs.length, ys.length);
  if (count < 2) return null;
  const cached = strokeWorldPathCache.get(stroke);
  if (cached && cached.count === count) return cached.path;

  const path = new Path2D();
  path.moveTo(xs[0], ys[0]);
  if (count === 2) {
    path.lineTo(xs[1], ys[1]);
  } else {
    for (let i = 1; i < count - 1; i++) {
      const midX = (xs[i] + xs[i + 1]) * 0.5;
      const midY = (ys[i] + ys[i + 1]) * 0.5;
      path.quadraticCurveTo(xs[i], ys[i], midX, midY);
    }
    path.lineTo(xs[count - 1], ys[count - 1]);
  }
  strokeWorldPathCache.set(stroke, { count, path });
  return path;
}

// Pre-baked feathered aerosol & spatter stamp sprite cache (15–20× faster than per-droplet arc())
const sprayStampCache = new Map();
const MAX_SPRAY_STAMP_ENTRIES = 48;
const SPRAY_STAMP_SIZE = 128;
const SPRAY_STAMP_VARIANTS = 4;

function getSprayStampVariants(toolId, colorArgb, richDetail, cfg) {
  if (typeof document === "undefined") return null;
  const key = `${toolId}|${colorArgb}|${richDetail ? 1 : 0}`;
  let variants = sprayStampCache.get(key);
  if (variants) {
    // Refresh LRU order
    sprayStampCache.delete(key);
    sprayStampCache.set(key, variants);
    return variants;
  }

  variants = [];
  const half = SPRAY_STAMP_SIZE * 0.5;
  const outerPx = half * 0.88;
  const coreRadius = outerPx / Math.max(1, cfg.haloSpread);
  const outerAlpha = Math.max(0.018, Math.min(0.24, cfg.coreAlpha * 0.34));
  const innerAlpha = Math.max(0.04, Math.min(0.38, cfg.coreAlpha * 0.62));

  for (let v = 0; v < SPRAY_STAMP_VARIANTS; v++) {
    const off = document.createElement("canvas");
    off.width = SPRAY_STAMP_SIZE;
    off.height = SPRAY_STAMP_SIZE;
    const octx = off.getContext("2d");
    if (!octx) {
      off.width = 0;
      off.height = 0;
      continue;
    }

    // Soft feathered radial mist body
    const grad = octx.createRadialGradient(half, half, 0, half, half, outerPx);
    grad.addColorStop(0, argbToRgba(colorArgb, Math.min(0.52, innerAlpha + outerAlpha)));
    grad.addColorStop(0.42, argbToRgba(colorArgb, innerAlpha * 0.82));
    grad.addColorStop(0.76, argbToRgba(colorArgb, outerAlpha * 0.55));
    grad.addColorStop(1, argbToRgba(colorArgb, 0));
    octx.fillStyle = grad;
    octx.beginPath();
    octx.arc(half, half, outerPx, 0, Math.PI * 2);
    octx.fill();

    if (richDetail) {
      const rand = seededRand((v + 1) * 7919 + (Number(colorArgb) & 0xFFFF));
      const dotCount = Math.round(cfg.droplets * 1.15);
      const baseDot = Math.max(1.1, coreRadius * 0.085);
      for (let d = 0; d < dotCount; d++) {
        const angle = rand() * Math.PI * 2;
        const u1 = rand();
        const u2 = rand();
        const radial = (u1 * u2) * outerPx * 1.05;
        const ox = half + Math.cos(angle) * radial;
        const oy = half + Math.sin(angle) * radial;
        const isSpatter = u1 > 1 - cfg.spatter && u2 > 0.55;
        const dotR = isSpatter ? baseDot * 1.85 : baseDot * (0.55 + u2 * 0.75);
        const a = isSpatter
          ? 0.62
          : 0.5 * (1 - Math.min(0.75, radial / (outerPx * 1.15)));
        octx.fillStyle = argbToRgba(colorArgb, a);
        octx.beginPath();
        octx.arc(ox, oy, dotR, 0, Math.PI * 2);
        octx.fill();
      }
    }
    variants.push(off);
  }

  if (sprayStampCache.size >= MAX_SPRAY_STAMP_ENTRIES) {
    const oldestKey = sprayStampCache.keys().next().value;
    if (oldestKey !== undefined) {
      const evicted = sprayStampCache.get(oldestKey);
      sprayStampCache.delete(oldestKey);
      if (Array.isArray(evicted)) {
        for (const c of evicted) {
          if (c) {
            c.width = 0;
            c.height = 0;
          }
        }
      }
    }
  }
  sprayStampCache.set(key, variants);
  return variants;
}

export function drawStrokeTactile(ctx, stroke, w, h, camera, minStrokePx = 1.2, richSurfaceGrain = true) {
  const xs = stroke.pointsX;
  const ys = stroke.pointsY;
  const count = Math.min(xs.length, ys.length);
  if (count === 0) return;

  const halfW = w * 0.5;
  const halfH = h * 0.5;
  const zoom = camera.zoom;

  // Fast viewport frustum culling
  const minSx = halfW + (stroke.minX - camera.centerX) * zoom;
  const maxSx = halfW + (stroke.maxX - camera.centerX) * zoom;
  const minSy = halfH + (stroke.minY - camera.centerY) * zoom;
  const maxSy = halfH + (stroke.maxY - camera.centerY) * zoom;
  const pad = Math.max(24, stroke.strokeWidth * zoom * 1.5);
  if (maxSx < -pad || minSx > w + pad || maxSy < -pad || minSy > h + pad) return;

  const sw = Math.max(minStrokePx, stroke.strokeWidth * zoom);
  const opacity = Math.max(0.1, Math.min(1, Number(stroke.opacity) || 0.85));
  const toolId = stroke.toolId || "graphite_pencil";
  const rand = seededRand(stroke.seed || 7);

  ctx.save();
  if (stroke.stencil && typeof stroke.stencil === "object") {
    applyStencilClip(ctx, stroke.stencil, w, h, camera);
  }
  ctx.globalCompositeOperation = blendModeCompositeOp(stroke.blendMode);
  ctx.lineCap = "round";
  ctx.lineJoin = "round";

  const rawPressures = Array.isArray(stroke.pointsP) && stroke.pointsP.length === count && count >= 2
    ? stroke.pointsP
    : null;
  const hasPressure = Boolean(rawPressures);
  const isSpray = toolId === "spray_fine" || toolId === "spray_mist" || toolId === "spray_fat";
  const useWorldPath =
    !hasPressure &&
    !isSpray &&
    toolId !== "sumi_brush" &&
    count >= 2 &&
    HAS_PATH2D &&
    Boolean(stroke.id);

  if (useWorldPath) {
    const worldPath = getStrokeWorldPath(stroke);
    if (worldPath) {
      const worldSw = Math.max(minStrokePx / zoom, Number(stroke.strokeWidth) || 6);
      const applyWorldTransform = (dxWorld = 0, dyWorld = 0) => {
        ctx.save();
        ctx.translate(halfW - (camera.centerX - dxWorld) * zoom, halfH - (camera.centerY - dyWorld) * zoom);
        ctx.scale(zoom, zoom);
      };

      if (!richSurfaceGrain || zoom < 0.32) {
        if (toolId === "felt_marker") ctx.lineCap = "square";
        applyWorldTransform(0, 0);
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
        ctx.lineWidth = worldSw;
        ctx.stroke(worldPath);
        ctx.restore();
        ctx.restore();
        return;
      }

      if (toolId === "stone_scratch") {
        applyWorldTransform(worldSw * 0.45, worldSw * 0.45);
        ctx.strokeStyle = "rgba(255, 253, 248, 0.72)";
        ctx.lineWidth = worldSw * 0.9;
        ctx.stroke(worldPath);
        ctx.restore();

        applyWorldTransform(0, 0);
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
        ctx.lineWidth = worldSw * 0.78;
        ctx.stroke(worldPath);
        ctx.restore();
        ctx.restore();
        return;
      }

      if (toolId === "graphite_pencil") {
        for (let p = 0; p < 3; p++) {
          const ox = (rand() - 0.5) * worldSw * 0.38;
          const oy = (rand() - 0.5) * worldSw * 0.38;
          applyWorldTransform(ox, oy);
          ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * (p === 0 ? 0.58 : 0.32));
          ctx.lineWidth = worldSw * (p === 0 ? 0.92 : 0.56);
          ctx.stroke(worldPath);
          ctx.restore();
        }
        ctx.restore();
        return;
      }

      if (toolId === "felt_marker") {
        ctx.lineCap = "square";
        applyWorldTransform(0, 0);
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
        ctx.lineWidth = worldSw;
        ctx.stroke(worldPath);
        ctx.restore();
        ctx.restore();
        return;
      }

      if (toolId === "vine_charcoal") {
        applyWorldTransform(0, 0);
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * 0.55);
        ctx.lineWidth = worldSw * 1.12;
        ctx.stroke(worldPath);
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * 0.4);
        ctx.lineWidth = worldSw * 0.65;
        ctx.stroke(worldPath);
        // Powdery stipple dust along world vertices in a single batched path
        ctx.fillStyle = argbToRgba(stroke.colorArgb, opacity * 0.45);
        const step = Math.max(1, Math.floor(count / 45));
        ctx.beginPath();
        for (let i = 0; i < count; i += step) {
          for (let d = 0; d < 3; d++) {
            const rx = xs[i] + (rand() - 0.5) * worldSw * 1.35;
            const ry = ys[i] + (rand() - 0.5) * worldSw * 1.35;
            const r = Math.max(0.7 / zoom, rand() * worldSw * 0.22);
            ctx.moveTo(rx + r, ry);
            ctx.arc(rx, ry, r, 0, Math.PI * 2);
          }
        }
        ctx.fill();
        ctx.restore();
        ctx.restore();
        return;
      }

      if (toolId === "technical_pen") {
        applyWorldTransform(0, 0);
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
        ctx.lineWidth = worldSw;
        ctx.stroke(worldPath);
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, Math.min(1, opacity * 0.45));
        ctx.lineWidth = Math.max(0.5 / zoom, worldSw * 0.48);
        ctx.stroke(worldPath);
        ctx.restore();
        ctx.restore();
        return;
      }

      if (toolId === "blueprint_chalk") {
        applyWorldTransform(0, 0);
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * 0.56);
        ctx.lineWidth = worldSw * 1.04;
        ctx.stroke(worldPath);
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * 0.82);
        ctx.lineWidth = worldSw * 0.54;
        ctx.stroke(worldPath);
        ctx.fillStyle = argbToRgba(stroke.colorArgb, opacity * 0.36);
        const step = Math.max(1, Math.floor(count / 52));
        ctx.beginPath();
        for (let i = 0; i < count; i += step) {
          for (let d = 0; d < 2; d++) {
            const rx = xs[i] + (rand() - 0.5) * worldSw * 0.92;
            const ry = ys[i] + (rand() - 0.5) * worldSw * 0.92;
            const r = Math.max(0.55 / zoom, rand() * worldSw * 0.16);
            ctx.moveTo(rx + r, ry);
            ctx.arc(rx, ry, r, 0, Math.PI * 2);
          }
        }
        ctx.fill();
        ctx.restore();
        ctx.restore();
        return;
      }

      // Atelier Gouache impasto body + top highlight ridge
      applyWorldTransform(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
      ctx.lineWidth = worldSw;
      ctx.stroke(worldPath);
      ctx.restore();

      applyWorldTransform(-worldSw * 0.14, -worldSw * 0.14);
      ctx.strokeStyle = "rgba(255, 252, 245, 0.22)";
      ctx.lineWidth = worldSw * 0.34;
      ctx.stroke(worldPath);
      ctx.restore();
      ctx.restore();
      return;
    }
  }

  // Zoom-adaptive LOD decimation in screen space while preserving endpoints (drafts, sumi, spray, pressured)
  const lodMinDistSq = zoom < 0.35 ? 2.8 * 2.8 : zoom < 0.65 ? 1.6 * 1.6 : 0;
  const pts = [];
  let lastX = 0;
  let lastY = 0;
  for (let i = 0; i < count; i++) {
    const sx = halfW + (xs[i] - camera.centerX) * zoom;
    const sy = halfH + (ys[i] - camera.centerY) * zoom;
    const p = rawPressures ? Math.max(0.05, Math.min(1, Number(rawPressures[i]) || 0.5)) : -1;
    if (i === 0 || i === count - 1 || lodMinDistSq === 0) {
      pts.push([sx, sy, p]);
      lastX = sx;
      lastY = sy;
    } else {
      const dx = sx - lastX;
      const dy = sy - lastY;
      if (dx * dx + dy * dy >= lodMinDistSq) {
        pts.push([sx, sy, p]);
        lastX = sx;
        lastY = sy;
      }
    }
  }
  const ptCount = pts.length;
  if (ptCount === 0) {
    ctx.restore();
    return;
  }

  const pressureWidthScale = (p) =>
    toolId === "technical_pen"
      ? 0.88 + 0.22 * Math.max(0.05, Math.min(1, p))
      : 0.30 + 1.05 * Math.pow(Math.max(0.05, Math.min(1, p)), 0.85);
  const pressureAlphaScale = (p) =>
    toolId === "graphite_pencil" || toolId === "vine_charcoal" || toolId === "stone_scratch" || toolId === "blueprint_chalk"
      ? 0.56 + 0.44 * p
      : toolId === "technical_pen"
        ? 0.92 + 0.08 * p
        : 0.78 + 0.22 * p;

  const tracePath = (dx = 0, dy = 0) => {
    ctx.beginPath();
    ctx.moveTo(pts[0][0] + dx, pts[0][1] + dy);
    for (let i = 1; i < ptCount; i++) {
      ctx.lineTo(pts[i][0] + dx, pts[i][1] + dy);
    }
  };

  const drawPressuredPass = (dx, dy, widthMul, alphaMul, fixedRgba = null) => {
    if (ptCount === 1) {
      const p0 = pts[0][2] >= 0 ? pts[0][2] : 0.6;
      const r = Math.max(0.8, sw * widthMul * pressureWidthScale(p0) * 0.5);
      ctx.fillStyle = fixedRgba || argbToRgba(stroke.colorArgb, opacity * alphaMul * pressureAlphaScale(p0));
      ctx.beginPath();
      ctx.arc(pts[0][0] + dx, pts[0][1] + dy, r, 0, Math.PI * 2);
      ctx.fill();
      return;
    }
    for (let i = 0; i < ptCount - 1; i++) {
      const p0 = pts[i][2] >= 0 ? pts[i][2] : 0.6;
      const p1 = pts[i + 1][2] >= 0 ? pts[i + 1][2] : 0.6;
      const avgP = (p0 + p1) * 0.5;
      ctx.strokeStyle = fixedRgba || argbToRgba(stroke.colorArgb, opacity * alphaMul * pressureAlphaScale(avgP));
      ctx.lineWidth = Math.max(0.9, sw * widthMul * pressureWidthScale(avgP));
      ctx.beginPath();
      ctx.moveTo(pts[i][0] + dx, pts[i][1] + dy);
      ctx.lineTo(pts[i + 1][0] + dx, pts[i + 1][1] + dy);
      ctx.stroke();
    }
  };

  if (isSpray) {
    const cfg =
      toolId === "spray_fine"
        ? { coreAlpha: 0.24, haloSpread: 1.15, droplets: 11, spatter: 0.06 }
        : toolId === "spray_mist"
          ? { coreAlpha: 0.11, haloSpread: 1.65, droplets: 14, spatter: 0.02 }
          : { coreAlpha: 0.26, haloSpread: 1.48, droplets: 16, spatter: 0.14 };
    drawSprayAerosol(ctx, pts, toolId, stroke.colorArgb, sw, opacity, rand, zoom, richSurfaceGrain && zoom >= 0.32, cfg);
    ctx.restore();
    return;
  }

  if (!richSurfaceGrain || zoom < 0.32) {
    if (toolId === "felt_marker") ctx.lineCap = "square";
    if (hasPressure) {
      drawPressuredPass(0, 0, 1, 1);
    } else {
      tracePath(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
      ctx.lineWidth = sw;
      ctx.stroke();
    }
    ctx.restore();
    return;
  }

  if (toolId === "stone_scratch") {
    if (hasPressure) {
      drawPressuredPass(sw * 0.45, sw * 0.45, 0.9, 1, "rgba(255, 253, 248, 0.72)");
      drawPressuredPass(0, 0, 0.78, 1);
    } else {
      tracePath(sw * 0.45, sw * 0.45);
      ctx.strokeStyle = "rgba(255, 253, 248, 0.72)";
      ctx.lineWidth = sw * 0.9;
      ctx.stroke();

      tracePath(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
      ctx.lineWidth = sw * 0.78;
      ctx.stroke();
    }
  } else if (toolId === "graphite_pencil") {
    for (let p = 0; p < 3; p++) {
      const ox = (rand() - 0.5) * sw * 0.38;
      const oy = (rand() - 0.5) * sw * 0.38;
      if (hasPressure) {
        drawPressuredPass(ox, oy, p === 0 ? 0.92 : 0.56, p === 0 ? 0.58 : 0.32);
      } else {
        tracePath(ox, oy);
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * (p === 0 ? 0.58 : 0.32));
        ctx.lineWidth = sw * (p === 0 ? 0.92 : 0.56);
        ctx.stroke();
      }
    }
  } else if (toolId === "vine_charcoal") {
    if (hasPressure) {
      drawPressuredPass(0, 0, 1.12, 0.55);
      drawPressuredPass(0, 0, 0.65, 0.4);
    } else {
      tracePath(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * 0.55);
      ctx.lineWidth = sw * 1.12;
      ctx.stroke();

      tracePath(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * 0.4);
      ctx.lineWidth = sw * 0.65;
      ctx.stroke();
    }

    ctx.fillStyle = argbToRgba(stroke.colorArgb, opacity * 0.45);
    const step = Math.max(1, Math.floor(ptCount / 45));
    ctx.beginPath();
    for (let i = 0; i < ptCount; i += step) {
      const pScale = hasPressure ? pressureWidthScale(pts[i][2]) : 1;
      for (let d = 0; d < 3; d++) {
        const rx = pts[i][0] + (rand() - 0.5) * sw * 1.35 * pScale;
        const ry = pts[i][1] + (rand() - 0.5) * sw * 1.35 * pScale;
        const r = Math.max(0.7, rand() * sw * 0.22 * pScale);
        ctx.moveTo(rx + r, ry);
        ctx.arc(rx, ry, r, 0, Math.PI * 2);
      }
    }
    ctx.fill();
  } else if (toolId === "felt_marker") {
    ctx.lineCap = "square";
    if (hasPressure) {
      drawPressuredPass(0, 0, 1, 1);
    } else {
      tracePath(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
      ctx.lineWidth = sw;
      ctx.stroke();
    }
  } else if (toolId === "sumi_brush") {
    ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
    for (let i = 0; i < ptCount - 1; i++) {
      const dx = pts[i + 1][0] - pts[i][0];
      const dy = pts[i + 1][1] - pts[i][1];
      const dist = Math.hypot(dx, dy);
      const t = i / Math.max(1, ptCount - 1);
      const endTaper = Math.sin(Math.min(1, t * 4) * Math.PI * 0.5) * Math.sin(Math.min(1, (1 - t) * 4) * Math.PI * 0.5);
      const speedFactor = Math.max(0.35, 1.15 - dist / (sw * 3.5 + 14));
      if (hasPressure) {
        const avgP = (pts[i][2] + pts[i + 1][2]) * 0.5;
        const pScale = pressureWidthScale(avgP);
        const blended = pScale * 0.72 + speedFactor * (0.45 + 0.55 * endTaper) * 0.28;
        ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * (0.76 + 0.24 * avgP));
        ctx.lineWidth = Math.max(1.0, sw * blended);
      } else {
        ctx.lineWidth = Math.max(1.2, sw * speedFactor * (0.35 + 0.75 * endTaper));
      }
      ctx.beginPath();
      ctx.moveTo(pts[i][0], pts[i][1]);
      ctx.lineTo(pts[i + 1][0], pts[i + 1][1]);
      ctx.stroke();
    }
  } else if (toolId === "technical_pen") {
    if (hasPressure) {
      drawPressuredPass(0, 0, 1.0, 1.0);
    } else {
      tracePath(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
      ctx.lineWidth = sw;
      ctx.stroke();

      tracePath(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, Math.min(1, opacity * 0.45));
      ctx.lineWidth = Math.max(0.5, sw * 0.48);
      ctx.stroke();
    }
  } else if (toolId === "blueprint_chalk") {
    if (hasPressure) {
      drawPressuredPass(0, 0, 1.04, 0.56);
      drawPressuredPass(0, 0, 0.54, 0.82);
    } else {
      tracePath(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * 0.56);
      ctx.lineWidth = sw * 1.04;
      ctx.stroke();

      tracePath(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * 0.82);
      ctx.lineWidth = sw * 0.54;
      ctx.stroke();
    }
    ctx.fillStyle = argbToRgba(stroke.colorArgb, opacity * 0.36);
    const step = Math.max(1, Math.floor(ptCount / 52));
    ctx.beginPath();
    for (let i = 0; i < ptCount; i += step) {
      const pScale = hasPressure ? pressureWidthScale(pts[i][2]) : 1;
      for (let d = 0; d < 2; d++) {
        const rx = pts[i][0] + (rand() - 0.5) * sw * 0.92 * pScale;
        const ry = pts[i][1] + (rand() - 0.5) * sw * 0.92 * pScale;
        const r = Math.max(0.55, rand() * sw * 0.16 * pScale);
        ctx.moveTo(rx + r, ry);
        ctx.arc(rx, ry, r, 0, Math.PI * 2);
      }
    }
    ctx.fill();
  } else {
    if (hasPressure) {
      drawPressuredPass(0, 0, 1, 1);
      drawPressuredPass(-sw * 0.14, -sw * 0.14, 0.34, 1, "rgba(255, 252, 245, 0.22)");
    } else {
      tracePath(0, 0);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
      ctx.lineWidth = sw;
      ctx.stroke();

      tracePath(-sw * 0.14, -sw * 0.14);
      ctx.strokeStyle = "rgba(255, 252, 245, 0.22)";
      ctx.lineWidth = sw * 0.34;
      ctx.stroke();
    }
  }

  ctx.restore();
}

function drawSprayAerosol(ctx, pts, toolId, colorArgb, sw, opacity, rand, zoom, richDetail, cfg) {
  const radius = Math.max(3, sw * 0.55);
  const stepPx = Math.max(3, radius * 0.42);
  const maxSamples = richDetail ? 220 : 95;
  const pAt = (pt) => (pt.length >= 3 && pt[2] >= 0 ? pt[2] : -1);
  const samples = [[pts[0][0], pts[0][1], pAt(pts[0])]];
  let accum = 0;
  for (let i = 1; i < pts.length; i++) {
    const a = pts[i - 1];
    const b = pts[i];
    const pa = pAt(a);
    const pb = pAt(b);
    const dx = b[0] - a[0];
    const dy = b[1] - a[1];
    const dist = Math.hypot(dx, dy);
    if (dist < 0.8) {
      if (samples.length < maxSamples) samples.push([b[0], b[1], pb]);
      continue;
    }
    let d = stepPx - accum;
    while (d <= dist && samples.length < maxSamples) {
      const t = d / dist;
      const sp = pa >= 0 && pb >= 0 ? pa + (pb - pa) * t : -1;
      samples.push([a[0] + dx * t, a[1] + dy * t, sp]);
      d += stepPx;
    }
    accum = Math.max(0, dist - (d - stepPx));
  }

  const variants = getSprayStampVariants(toolId, colorArgb, richDetail, cfg);
  if (variants && variants.length > 0) {
    const drawR = (radius * cfg.haloSpread) / 0.88;
    const prevAlpha = ctx.globalAlpha;
    const baseAlpha = prevAlpha * Math.max(0.12, Math.min(1, opacity));
    ctx.globalAlpha = baseAlpha;
    for (let i = 0; i < samples.length; i++) {
      const s = samples[i];
      const sprite = variants[Math.floor(rand() * variants.length)];
      const pMul = s[2] >= 0 ? 0.48 + 0.72 * s[2] : 1;
      if (s[2] >= 0) ctx.globalAlpha = baseAlpha * (0.52 + 0.48 * s[2]);
      const jitterScale = (0.92 + rand() * 0.16) * pMul;
      const r = drawR * jitterScale;
      ctx.drawImage(sprite, s[0] - r, s[1] - r, r * 2, r * 2);
    }
    ctx.globalAlpha = prevAlpha;
    return;
  }

  // Fallback if offscreen canvas is unavailable
  const puffOuterR = radius * cfg.haloSpread;
  const puffInnerR = radius * 0.58;
  const outerAlpha = Math.max(0.015, Math.min(0.22, cfg.coreAlpha * 0.28 * opacity));
  const innerAlpha = Math.max(0.03, Math.min(0.34, cfg.coreAlpha * 0.52 * opacity));
  ctx.fillStyle = argbToRgba(colorArgb, outerAlpha);
  ctx.beginPath();
  for (const s of samples) {
    const pm = s[2] >= 0 ? 0.5 + 0.7 * s[2] : 1;
    const ro = puffOuterR * pm;
    ctx.moveTo(s[0] + ro, s[1]);
    ctx.arc(s[0], s[1], ro, 0, Math.PI * 2);
  }
  ctx.fill();
  ctx.fillStyle = argbToRgba(colorArgb, innerAlpha);
  ctx.beginPath();
  for (const s of samples) {
    const pm = s[2] >= 0 ? 0.5 + 0.7 * s[2] : 1;
    const ri = puffInnerR * pm;
    ctx.moveTo(s[0] + ri, s[1]);
    ctx.arc(s[0], s[1], ri, 0, Math.PI * 2);
  }
  ctx.fill();
}

/**
 * LRU Sector Tile Cache: pre-renders each 1200×1200 world sector's committed strokes into
 * an offscreen tile canvas so panning and flinging across huge murals blits 4–9 tiles/frame.
 */
export class WallTileCache {
  constructor(maxTiles = 48, maxBytes = 96 * 1024 * 1024) {
    this.maxTiles = maxTiles;
    this.maxBytes = maxBytes;
    this.bytesUsed = 0;
    this.tiles = new Map();
    this.hits = 0;
    this.misses = 0;
    this.evictions = 0;
    this.bakedTotal = 0;
    this.lastVisibleStrokes = 0;
    this.lastActiveSectors = 0;
  }

  setBudgets(opts = null) {
    if (!opts) return;
    if (Number.isFinite(opts.maxTiles) && opts.maxTiles >= 8) {
      this.maxTiles = Math.floor(opts.maxTiles);
    }
    if (Number.isFinite(opts.maxBytes) && opts.maxBytes >= 8 * 1024 * 1024) {
      this.maxBytes = Math.floor(opts.maxBytes);
    }
    this._evictIfOverBudget();
  }

  getStats() {
    return {
      cachedTiles: this.tiles.size,
      maxTiles: this.maxTiles,
      bytesUsed: this.bytesUsed,
      maxBytes: this.maxBytes,
      hits: this.hits,
      misses: this.misses,
      evictions: this.evictions,
      bakedTotal: this.bakedTotal,
      lastVisibleStrokes: this.lastVisibleStrokes,
      lastActiveSectors: this.lastActiveSectors
    };
  }

  _releaseEntryCanvas(entry) {
    if (entry && entry.bytes) {
      this.bytesUsed = Math.max(0, this.bytesUsed - entry.bytes);
      entry.bytes = 0;
    }
    if (entry && entry.canvas) {
      entry.canvas.width = 0;
      entry.canvas.height = 0;
      entry.canvas = null;
    }
  }

  _evictIfOverBudget(protectKey = null) {
    while (this.tiles.size > this.maxTiles || (this.bytesUsed > this.maxBytes && this.tiles.size > 4)) {
      let oldestKey = undefined;
      for (const k of this.tiles.keys()) {
        if (k !== protectKey) {
          oldestKey = k;
          break;
        }
      }
      if (oldestKey === undefined) break;
      const evicted = this.tiles.get(oldestKey);
      this.tiles.delete(oldestKey);
      this._releaseEntryCanvas(evicted);
      this.evictions += 1;
    }
  }

  clear() {
    for (const entry of this.tiles.values()) {
      this._releaseEntryCanvas(entry);
    }
    this.tiles.clear();
    this.bytesUsed = 0;
  }

  _quantizeTilePx(zoom, dpr, maxTilePx = 896) {
    const raw = WALL_SECTOR_SIZE * zoom * Math.min(2, dpr || 1);
    const cap = Math.max(384, Math.min(896, Number(maxTilePx) || 896));
    if (raw <= 384) return 384;
    if (raw <= 640) return Math.min(640, cap);
    return cap;
  }

  /**
   * Renders all visible sectors using cached tile bitmaps. Returns true if handled via tiles,
   * or false if direct vector rendering is preferable (small wall, very high zoom, or many sectors).
   */
  renderVisibleSectors(ctx, spatialIndex, viewW, viewH, camera, dpr, richGrain, highlightedIds, opts = null) {
    if (typeof document === "undefined" || !spatialIndex) return false;
    const total = spatialIndex.strokes ? spatialIndex.strokes.length : 0;
    if (total < 48 || camera.zoom > 2.2 || camera.zoom < 0.12) return false;

    const halfW = viewW * 0.5;
    const halfH = viewH * 0.5;
    const zoom = camera.zoom;
    const worldLeft = camera.centerX - halfW / zoom;
    const worldRight = camera.centerX + halfW / zoom;
    const worldTop = camera.centerY - halfH / zoom;
    const worldBottom = camera.centerY + halfH / zoom;

    const minSx = sectorCoord(worldLeft);
    const maxSx = sectorCoord(worldRight);
    const minSy = sectorCoord(worldTop);
    const maxSy = sectorCoord(worldBottom);
    const sectorCount = (maxSx - minSx + 1) * (maxSy - minSy + 1);
    if (sectorCount <= 0 || sectorCount > 28) return false;

    const maxTilePx = opts?.maxTilePx || 896;
    const bakeBudgetMs = Number.isFinite(opts?.bakeBudgetMs) ? opts.bakeBudgetMs : 7.0;
    const tilePx = this._quantizeTilePx(zoom, dpr, maxTilePx);
    const tileZoom = tilePx / WALL_SECTOR_SIZE;
    const hasHighlights = Boolean(highlightedIds && highlightedIds.size > 0);
    const screenSectorSize = WALL_SECTOR_SIZE * zoom;
    const frameStartMs = typeof performance !== "undefined" ? performance.now() : Date.now();
    let bakedThisFrame = 0;
    let visStrokeTotal = 0;
    this.lastActiveSectors = sectorCount;

    for (let sx = minSx; sx <= maxSx; sx++) {
      for (let sy = minSy; sy <= maxSy; sy++) {
        const sig = spatialIndex.sectorSignature(sx, sy);
        const key = `${sx}_${sy}_${tilePx}_${richGrain ? 1 : 0}`;
        let entry = this.tiles.get(key);

        // If highlights exist, check whether any stroke in this sector is highlighted
        let sectorStrokes = null;
        if (hasHighlights) {
          sectorStrokes = spatialIndex.querySector(sx, sy);
          if (sectorStrokes.some((s) => highlightedIds.has(s.id))) {
            visStrokeTotal += sectorStrokes.length;
            const screenX = halfW + (sx * WALL_SECTOR_SIZE - camera.centerX) * zoom;
            const screenY = halfH + (sy * WALL_SECTOR_SIZE - camera.centerY) * zoom;
            ctx.save();
            ctx.beginPath();
            ctx.rect(screenX, screenY, screenSectorSize + 0.5, screenSectorSize + 0.5);
            ctx.clip();
            drawHighlightHalo(ctx, sectorStrokes, highlightedIds, viewW, viewH, camera);
            for (const s of sectorStrokes) {
              drawStrokeTactile(ctx, s, viewW, viewH, camera, 1.2, richGrain);
            }
            ctx.restore();
            continue;
          }
        }

        if (!entry || entry.sig !== sig) {
          this.misses += 1;
          // Adaptive frame bake budget (always bake at least 1 unseen tile per frame when budget > 0)
          const nowMs = typeof performance !== "undefined" ? performance.now() : Date.now();
          if (bakeBudgetMs <= 0 || (bakedThisFrame >= 1 && nowMs - frameStartMs > bakeBudgetMs)) {
            if (!sectorStrokes) sectorStrokes = spatialIndex.querySector(sx, sy);
            visStrokeTotal += sectorStrokes.length;
            if (sectorStrokes.length > 0) {
              const screenX = halfW + (sx * WALL_SECTOR_SIZE - camera.centerX) * zoom;
              const screenY = halfH + (sy * WALL_SECTOR_SIZE - camera.centerY) * zoom;
              ctx.save();
              ctx.beginPath();
              ctx.rect(screenX, screenY, screenSectorSize + 0.5, screenSectorSize + 0.5);
              ctx.clip();
              for (const s of sectorStrokes) {
                drawStrokeTactile(ctx, s, viewW, viewH, camera, 1.2, richGrain);
              }
              ctx.restore();
            }
            continue;
          }
          entry = this._bakeSectorEntry(sx, sy, tilePx, tileZoom, richGrain, sig, entry, spatialIndex, sectorStrokes);
          if (this.tiles.has(key)) this.tiles.delete(key);
          this.tiles.set(key, entry);
          this._evictIfOverBudget(key);
          if (!entry.empty && !entry.direct) {
            bakedThisFrame += 1;
            this.bakedTotal += 1;
          }
        } else {
          this.hits += 1;
          // LRU touch
          this.tiles.delete(key);
          this.tiles.set(key, entry);
        }

        visStrokeTotal += entry.strokeCount || 0;
        if (entry.empty) continue;

        const screenX = halfW + (sx * WALL_SECTOR_SIZE - camera.centerX) * zoom;
        const screenY = halfH + (sy * WALL_SECTOR_SIZE - camera.centerY) * zoom;
        if (entry.direct) {
          if (!sectorStrokes) sectorStrokes = spatialIndex.querySector(sx, sy);
          ctx.save();
          ctx.beginPath();
          ctx.rect(screenX, screenY, screenSectorSize + 0.5, screenSectorSize + 0.5);
          ctx.clip();
          for (const s of sectorStrokes) {
            drawStrokeTactile(ctx, s, viewW, viewH, camera, 1.2, richGrain);
          }
          ctx.restore();
        } else if (entry.canvas) {
          ctx.drawImage(entry.canvas, screenX, screenY, screenSectorSize, screenSectorSize);
        }
      }
    }
    this.lastVisibleStrokes = visStrokeTotal;
    return true;
  }

  _bakeSectorEntry(sx, sy, tilePx, tileZoom, richGrain, sig, existingEntry, spatialIndex, preQueriedStrokes = null) {
    const sectorStrokes = preQueriedStrokes || spatialIndex.querySector(sx, sy);
    if (sectorStrokes.length === 0) {
      this._releaseEntryCanvas(existingEntry);
      return { sig, empty: true, direct: false, canvas: null, bytes: 0, strokeCount: 0 };
    }
    const hasSpecialBlend = sectorStrokes.some((s) => s.blendMode && s.blendMode !== "normal");
    if (hasSpecialBlend) {
      this._releaseEntryCanvas(existingEntry);
      return { sig, empty: false, direct: true, canvas: null, bytes: 0, strokeCount: sectorStrokes.length };
    }
    const prevBytes = existingEntry?.bytes || 0;
    const nextBytes = tilePx * tilePx * 4;
    const tileCanvas = existingEntry?.canvas || document.createElement("canvas");
    if (tileCanvas.width !== tilePx || tileCanvas.height !== tilePx) {
      tileCanvas.width = tilePx;
      tileCanvas.height = tilePx;
    }
    this.bytesUsed = Math.max(0, this.bytesUsed - prevBytes) + nextBytes;
    const tctx = tileCanvas.getContext("2d");
    if (tctx) {
      tctx.setTransform(1, 0, 0, 1, 0, 0);
      tctx.clearRect(0, 0, tilePx, tilePx);
      const tileCam = {
        centerX: (sx + 0.5) * WALL_SECTOR_SIZE,
        centerY: (sy + 0.5) * WALL_SECTOR_SIZE,
        zoom: tileZoom
      };
      for (const s of sectorStrokes) {
        drawStrokeTactile(tctx, s, tilePx, tilePx, tileCam, 1.2, richGrain);
      }
    }
    return { sig, empty: false, direct: false, canvas: tileCanvas, bytes: nextBytes, strokeCount: sectorStrokes.length };
  }

  /**
   * Predictively pre-warms up to maxTilesToBake non-empty sectors around the viewport,
   * prioritizing sectors aligned with the current camera navigation velocity vector.
   */
  prewarmNeighborSectors(spatialIndex, viewW, viewH, camera, dpr, richGrain, maxTilesToBake = 2, velX = 0, velY = 0, maxTilePx = 896) {
    if (typeof document === "undefined" || !spatialIndex || maxTilesToBake <= 0) return 0;
    const total = spatialIndex.strokes ? spatialIndex.strokes.length : 0;
    if (total < 48 || camera.zoom > 2.2 || camera.zoom < 0.12) return 0;
    const halfW = viewW * 0.5;
    const halfH = viewH * 0.5;
    const zoom = camera.zoom;
    const minSx = sectorCoord(camera.centerX - halfW / zoom);
    const maxSx = sectorCoord(camera.centerX + halfW / zoom);
    const minSy = sectorCoord(camera.centerY - halfH / zoom);
    const maxSy = sectorCoord(camera.centerY + halfH / zoom);
    const sectorCount = (maxSx - minSx + 1) * (maxSy - minSy + 1);
    if (sectorCount <= 0 || sectorCount > 28) return 0;

    const tilePx = this._quantizeTilePx(zoom, dpr, maxTilePx);
    const tileZoom = tilePx / WALL_SECTOR_SIZE;
    const speed = Math.hypot(velX, velY);
    const dirX = speed > 60 ? velX / speed : 0;
    const dirY = speed > 60 ? velY / speed : 0;
    const lookAhead = speed > 450 ? 2 : 1;
    const centerSx = (minSx + maxSx) * 0.5;
    const centerSy = (minSy + maxSy) * 0.5;

    const candidates = [];
    for (let sx = minSx - lookAhead; sx <= maxSx + lookAhead; sx++) {
      for (let sy = minSy - lookAhead; sy <= maxSy + lookAhead; sy++) {
        if (sx >= minSx && sx <= maxSx && sy >= minSy && sy <= maxSy) continue;
        const dx = sx - centerSx;
        const dy = sy - centerSy;
        const ringDist = Math.max(
          sx < minSx ? minSx - sx : sx > maxSx ? sx - maxSx : 0,
          sy < minSy ? minSy - sy : sy > maxSy ? sy - maxSy : 0
        );
        const dot = dirX !== 0 || dirY !== 0 ? (dx * dirX + dy * dirY) / Math.max(1, Math.hypot(dx, dy)) : 0;
        // Ring 2 only considered if moving strongly in that direction
        if (ringDist >= 2 && dot < 0.45) continue;
        const sig = spatialIndex.sectorSignature(sx, sy);
        const key = `${sx}_${sy}_${tilePx}_${richGrain ? 1 : 0}`;
        const existing = this.tiles.get(key);
        if (existing && existing.sig === sig) continue;
        const score = (ringDist === 1 ? 10 : 2) + dot * 8 - Math.hypot(dx, dy) * 0.25;
        candidates.push({ sx, sy, key, sig, existing, score });
      }
    }
    if (candidates.length === 0) return 0;
    candidates.sort((a, b) => b.score - a.score);

    let baked = 0;
    for (const c of candidates) {
      const entry = this._bakeSectorEntry(c.sx, c.sy, tilePx, tileZoom, richGrain, c.sig, c.existing, spatialIndex, null);
      if (this.tiles.has(c.key)) this.tiles.delete(c.key);
      this.tiles.set(c.key, entry);
      this._evictIfOverBudget(c.key);
      if (!entry.empty && !entry.direct) {
        baked += 1;
        this.bakedTotal += 1;
        if (baked >= maxTilesToBake) return baked;
      }
    }
    return baked;
  }
}

/**
 * Stamps only a newly added world-point slice [startIndex..endIndex] for O(1) live spray sketching.
 */
export function drawDraftSpraySlice(ctx, points, startIndex, endIndex, style, w, h, camera, richSurfaceGrain = true) {
  if (!points || points.length === 0 || startIndex < 0 || endIndex < startIndex || endIndex >= points.length) return;
  const zoom = camera.zoom;
  const halfW = w * 0.5;
  const halfH = h * 0.5;
  const sw = Math.max(1.2, (style.strokeWidth || 16) * zoom);
  const opacity = Math.max(0.1, Math.min(1, Number(style.opacity ?? 0.72)));
  const toolId = style.toolId || "spray_fine";
  const cfg =
    toolId === "spray_fine"
      ? { coreAlpha: 0.24, haloSpread: 1.15, droplets: 11, spatter: 0.06 }
      : toolId === "spray_mist"
        ? { coreAlpha: 0.11, haloSpread: 1.65, droplets: 14, spatter: 0.02 }
        : { coreAlpha: 0.26, haloSpread: 1.48, droplets: 16, spatter: 0.14 };

  const pts = [];
  for (let i = startIndex; i <= endIndex; i++) {
    const pt = points[i];
    pts.push([
      halfW + (pt.x - camera.centerX) * zoom,
      halfH + (pt.y - camera.centerY) * zoom,
      typeof pt.p === "number" && pt.p >= 0 ? pt.p : -1
    ]);
  }
  if (pts.length === 1) {
    pts.push([pts[0][0] + 1.2, pts[0][1] + 0.6, pts[0][2]]);
  }
  const rand = seededRand(((Number(style.seed || 1) ^ Math.imul(startIndex + 1, 2654435761)) >>> 0) || 1);

  ctx.save();
  if (style.stencil) {
    applyStencilClip(ctx, style.stencil, w, h, camera);
  }
  drawSprayAerosol(ctx, pts, toolId, style.colorArgb, sw, opacity, rand, zoom, richSurfaceGrain && zoom >= 0.32, cfg);
  ctx.restore();
}

/**
 * Renders C1-continuous quadratic midpoint segments for opaque non-spray strokes
 * (gouache_paint, stone_scratch) onto an incremental offscreen draft layer.
 */
export function drawDraftOpaqueSegments(
  ctx,
  points,
  fromVertex,
  toVertex,
  includeTipToEnd,
  style,
  w,
  h,
  camera,
  richSurfaceGrain = true
) {
  const n = points ? points.length : 0;
  if (n < 2) return;
  const zoom = camera.zoom;
  const halfW = w * 0.5;
  const halfH = h * 0.5;
  const sx = (i) => halfW + (points[i].x - camera.centerX) * zoom;
  const sy = (i) => halfH + (points[i].y - camera.centerY) * zoom;

  const traceSegments = (dx = 0, dy = 0) => {
    let any = false;
    ctx.beginPath();
    if (fromVertex === 0 && toVertex >= 1) {
      const x0 = sx(0) + dx;
      const y0 = sy(0) + dy;
      const x1 = sx(1) + dx;
      const y1 = sy(1) + dy;
      ctx.moveTo(x0, y0);
      ctx.lineTo((x0 + x1) * 0.5, (y0 + y1) * 0.5);
      any = true;
    }
    const loopStart = Math.max(1, fromVertex);
    const loopEnd = Math.min(toVertex, n - 2);
    for (let i = loopStart; i <= loopEnd; i++) {
      const px = sx(i - 1) + dx;
      const py = sy(i - 1) + dy;
      const cx = sx(i) + dx;
      const cy = sy(i) + dy;
      const nx = sx(i + 1) + dx;
      const ny = sy(i + 1) + dy;
      ctx.moveTo((px + cx) * 0.5, (py + cy) * 0.5);
      ctx.quadraticCurveTo(cx, cy, (cx + nx) * 0.5, (cy + ny) * 0.5);
      any = true;
    }
    if (includeTipToEnd) {
      const px = sx(n - 2) + dx;
      const py = sy(n - 2) + dy;
      const lx = sx(n - 1) + dx;
      const ly = sy(n - 1) + dy;
      ctx.moveTo((px + lx) * 0.5, (py + ly) * 0.5);
      ctx.lineTo(lx, ly);
      any = true;
    }
    return any;
  };

  const sw = Math.max(1.2, (style.strokeWidth || 4) * zoom);
  const opacity = Math.max(0.1, Math.min(1, Number(style.opacity ?? 0.92)));
  const toolId = style.toolId || "gouache_paint";

  ctx.save();
  if (style.stencil) {
    applyStencilClip(ctx, style.stencil, w, h, camera);
  }
  ctx.lineCap = "round";
  ctx.lineJoin = "round";
  if (toolId === "stone_scratch" && richSurfaceGrain && zoom >= 0.32) {
    const bevel = sw * 0.45;
    if (traceSegments(bevel, bevel)) {
      ctx.strokeStyle = `rgba(255, 252, 246, ${0.72 * opacity})`;
      ctx.lineWidth = sw * 0.9;
      ctx.stroke();
    }
  }
  if (traceSegments(0, 0)) {
    ctx.strokeStyle = argbToRgba(style.colorArgb, opacity);
    ctx.lineWidth = sw;
    ctx.stroke();
  }
  if (toolId === "gouache_paint" && richSurfaceGrain && zoom >= 0.32) {
    const shift = -sw * 0.14;
    if (traceSegments(shift, shift)) {
      ctx.strokeStyle = `rgba(255, 252, 245, ${0.22 * opacity})`;
      ctx.lineWidth = Math.max(0.9, sw * 0.34);
      ctx.stroke();
    }
  }
  ctx.restore();
}

export function computeStencilScreenHandles(stencil, w, h, camera) {
  const halfW = w * 0.5;
  const halfH = h * 0.5;
  const zoom = camera.zoom;
  const scx = halfW + (Number(stencil.cx) - camera.centerX) * zoom;
  const scy = halfH + (Number(stencil.cy) - camera.centerY) * zoom;
  const r = Math.max(12, Number(stencil.size || 140) * zoom);
  const cardHalf = Math.max(r * 1.42, r + 30);
  const rad = ((Number(stencil.rotation) || 0) * Math.PI) / 180;
  const cosR = Math.cos(rad);
  const sinR = Math.sin(rad);
  const localToScreen = (lx, ly) => ({
    x: scx + lx * cosR - ly * sinR,
    y: scy + lx * sinR + ly * cosR
  });
  return {
    center: { x: scx, y: scy },
    screenRadius: r,
    cardHalf,
    moveHandle: localToScreen(-cardHalf, -cardHalf),
    rotateHandle: localToScreen(0, -cardHalf - 34),
    resizeHandle: localToScreen(cardHalf, cardHalf),
    localToScreen
  };
}

export function traceStencilShapeSubpath(ctx, stencil, halfW, halfH, camera) {
  const zoom = camera.zoom;
  const scx = halfW + (Number(stencil.cx) - camera.centerX) * zoom;
  const scy = halfH + (Number(stencil.cy) - camera.centerY) * zoom;
  const r = Math.max(4, Number(stencil.size || 140) * zoom);
  const rad = ((Number(stencil.rotation) || 0) * Math.PI) / 180;
  const cosR = Math.cos(rad);
  const sinR = Math.sin(rad);
  const pt = (lx, ly) => [scx + lx * cosR - ly * sinR, scy + lx * sinR + ly * cosR];
  const shape = stencil.shape || "circle";

  if (shape === "circle") {
    const segs = 48;
    for (let i = 0; i < segs; i++) {
      const a = (Math.PI * 2 * i) / segs;
      const [px, py] = pt(Math.cos(a) * r, Math.sin(a) * r);
      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    ctx.closePath();
  } else if (shape === "square") {
    const s = r * 0.86;
    const corners = [pt(-s, -s), pt(s, -s), pt(s, s), pt(-s, s)];
    ctx.moveTo(corners[0][0], corners[0][1]);
    for (let i = 1; i < corners.length; i++) ctx.lineTo(corners[i][0], corners[i][1]);
    ctx.closePath();
  } else if (shape === "triangle") {
    const tr = r * 1.12;
    const v0 = pt(0, -tr);
    const v1 = pt(tr * 0.8660254, tr * 0.5);
    const v2 = pt(-tr * 0.8660254, tr * 0.5);
    ctx.moveTo(v0[0], v0[1]);
    ctx.lineTo(v1[0], v1[1]);
    ctx.lineTo(v2[0], v2[1]);
    ctx.closePath();
  } else if (shape === "diamond") {
    const v0 = pt(0, -r * 1.06);
    const v1 = pt(r * 0.74, 0);
    const v2 = pt(0, r * 1.06);
    const v3 = pt(-r * 0.74, 0);
    ctx.moveTo(v0[0], v0[1]);
    ctx.lineTo(v1[0], v1[1]);
    ctx.lineTo(v2[0], v2[1]);
    ctx.lineTo(v3[0], v3[1]);
    ctx.closePath();
  } else if (shape === "arch") {
    const aw = r * 0.78;
    const domeCy = -r * 0.16;
    const bottomY = r * 0.90;
    const bl = pt(-aw, bottomY);
    ctx.moveTo(bl[0], bl[1]);
    const arcSteps = 24;
    for (let i = 0; i <= arcSteps; i++) {
      const a = Math.PI + (Math.PI * i) / arcSteps;
      const [px, py] = pt(Math.cos(a) * aw, domeCy + Math.sin(a) * aw);
      ctx.lineTo(px, py);
    }
    const br = pt(aw, bottomY);
    ctx.lineTo(br[0], br[1]);
    ctx.closePath();
  } else {
    // 5-point star
    const inner = r * 0.42;
    for (let i = 0; i < 10; i++) {
      const a = -Math.PI * 0.5 + (Math.PI * i) / 5;
      const radI = i % 2 === 0 ? r : inner;
      const [px, py] = pt(Math.cos(a) * radI, Math.sin(a) * radI);
      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    ctx.closePath();
  }
}

function applyStencilClip(ctx, stencil, w, h, camera) {
  ctx.beginPath();
  if (stencil.invert) {
    ctx.rect(-40, -40, w + 80, h + 80);
    traceStencilShapeSubpath(ctx, stencil, w * 0.5, h * 0.5, camera);
    ctx.clip("evenodd");
  } else {
    traceStencilShapeSubpath(ctx, stencil, w * 0.5, h * 0.5, camera);
    ctx.clip();
  }
}

let guideBlurCanvas = null;
let guideBlurCtx = null;

function ensureGuideBlurCanvas(w, h) {
  if (typeof document === "undefined") return null;
  if (!guideBlurCanvas) {
    guideBlurCanvas = document.createElement("canvas");
    guideBlurCtx = guideBlurCanvas.getContext("2d");
  }
  if (!guideBlurCtx) return null;
  if (guideBlurCanvas.width !== w || guideBlurCanvas.height !== h) {
    guideBlurCanvas.width = w;
    guideBlurCanvas.height = h;
  } else {
    guideBlurCtx.clearRect(0, 0, w, h);
  }
  return guideBlurCtx;
}

// Blurs the already-rendered canvas pixels behind an active clipped region.
// When fastMode is true (during active dragging/panning/zooming), uses a lightweight downscale/upscale GPU blit
// to avoid per-frame ctx.filter Gaussian convolution stalls on mobile/dense walls.
function drawCanvasBackdropBlur(ctx, screenW, screenH, minX, minY, maxX, maxY, blurPx = 10, fastMode = false) {
  const canvas = ctx?.canvas;
  if (!canvas || !canvas.width || !canvas.height || screenW <= 0 || screenH <= 0) return;

  const pad = Math.ceil(blurPx * (fastMode ? 1.4 : 2.2));
  const x0 = Math.max(0, Math.floor(minX - pad));
  const y0 = Math.max(0, Math.floor(minY - pad));
  const x1 = Math.min(Math.ceil(screenW), Math.ceil(maxX + pad));
  const y1 = Math.min(Math.ceil(screenH), Math.ceil(maxY + pad));
  const cssW = x1 - x0;
  const cssH = y1 - y0;
  if (cssW <= 1 || cssH <= 1) return;

  const dprX = canvas.width / Math.max(1, screenW);
  const dprY = canvas.height / Math.max(1, screenH);
  const sx = Math.max(0, Math.floor(x0 * dprX));
  const sy = Math.max(0, Math.floor(y0 * dprY));
  const sxEnd = Math.min(canvas.width, Math.ceil(x1 * dprX));
  const syEnd = Math.min(canvas.height, Math.ceil(y1 * dprY));
  const sw = sxEnd - sx;
  const sh = syEnd - sy;
  if (sw <= 1 || sh <= 1) return;

  // Map quantized backing pixels back to their exact CSS-space bounds so fractional DPR stays 1:1 aligned
  const dx = sx / dprX;
  const dy = sy / dprY;
  const dwCss = sw / dprX;
  const dhCss = sh / dprY;

  if (!fastMode && typeof ctx.filter === "string") {
    const bufW = Math.max(2, Math.round(dwCss));
    const bufH = Math.max(2, Math.round(dhCss));
    const bctx = ensureGuideBlurCanvas(bufW, bufH);
    if (!bctx) return;
    bctx.imageSmoothingEnabled = true;
    bctx.drawImage(canvas, sx, sy, sw, sh, 0, 0, bufW, bufH);
    ctx.save();
    ctx.setTransform(dprX, 0, 0, dprY, 0, 0);
    ctx.filter = `blur(${blurPx}px)`;
    ctx.drawImage(guideBlurCanvas, 0, 0, bufW, bufH, dx, dy, dwCss, dhCss);
    ctx.filter = "none";
    ctx.restore();
  } else {
    // Fast downscale/upscale GPU blit (also used while dragging or when Canvas 2D ctx.filter is unavailable)
    const scale = Math.max(0.14, Math.min(0.28, 2.2 / Math.max(2, blurPx)));
    const dw = Math.max(2, Math.round(dwCss * scale));
    const dh = Math.max(2, Math.round(dhCss * scale));
    const bctx = ensureGuideBlurCanvas(dw, dh);
    if (!bctx) return;
    bctx.imageSmoothingEnabled = true;
    bctx.imageSmoothingQuality = "high";
    bctx.drawImage(canvas, sx, sy, sw, sh, 0, 0, dw, dh);
    ctx.save();
    ctx.setTransform(dprX, 0, 0, dprY, 0, 0);
    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = "high";
    ctx.drawImage(guideBlurCanvas, 0, 0, dw, dh, dx, dy, dwCss, dhCss);
    ctx.restore();
  }
}

export function drawActiveStencilOverlay(ctx, stencil, w, h, camera, options = null) {
  if (!stencil) return;
  const frostedBlur = options?.frostedBlur !== false;
  const fastBlur = Boolean(options?.fastBlur);
  const handles = computeStencilScreenHandles(stencil, w, h, camera);
  const ch = handles.cardHalf;
  const c0 = handles.localToScreen(-ch, -ch);
  const c1 = handles.localToScreen(ch, -ch);
  const c2 = handles.localToScreen(ch, ch);
  const c3 = handles.localToScreen(-ch, ch);
  const minX = Math.min(c0.x, c1.x, c2.x, c3.x);
  const minY = Math.min(c0.y, c1.y, c2.y, c3.y);
  const maxX = Math.max(c0.x, c1.x, c2.x, c3.x);
  const maxY = Math.max(c0.y, c1.y, c2.y, c3.y);

  ctx.save();
  if (!stencil.invert) {
    // Frosted translucent craft-mylar stencil card with unblurred cutout punched via evenodd
    ctx.beginPath();
    ctx.moveTo(c0.x, c0.y);
    ctx.lineTo(c1.x, c1.y);
    ctx.lineTo(c2.x, c2.y);
    ctx.lineTo(c3.x, c3.y);
    ctx.closePath();
    traceStencilShapeSubpath(ctx, stencil, w * 0.5, h * 0.5, camera);
    if (frostedBlur) {
      ctx.save();
      ctx.clip("evenodd");
      drawCanvasBackdropBlur(ctx, w, h, minX, minY, maxX, maxY, 7, fastBlur);
      ctx.restore();
    }
    ctx.fillStyle = frostedBlur ? "rgba(214, 195, 168, 0.44)" : "rgba(214, 195, 168, 0.56)";
    ctx.fill("evenodd");
    const mylarSheen = ctx.createLinearGradient(c0.x, c0.y, c2.x, c2.y);
    mylarSheen.addColorStop(0, "rgba(255, 252, 246, 0.22)");
    mylarSheen.addColorStop(0.5, "rgba(214, 195, 168, 0.04)");
    mylarSheen.addColorStop(1, "rgba(182, 160, 130, 0.14)");
    ctx.fillStyle = mylarSheen;
    ctx.fill("evenodd");

    ctx.beginPath();
    ctx.moveTo(c0.x, c0.y);
    ctx.lineTo(c1.x, c1.y);
    ctx.lineTo(c2.x, c2.y);
    ctx.lineTo(c3.x, c3.y);
    ctx.closePath();
    ctx.strokeStyle = "rgba(35, 31, 28, 0.34)";
    ctx.lineWidth = 1.5;
    ctx.stroke();

    ctx.beginPath();
    traceStencilShapeSubpath(ctx, stencil, w * 0.5, h * 0.5, camera);
    ctx.setLineDash([9, 6]);
    ctx.strokeStyle = "rgba(184, 74, 50, 0.88)";
    ctx.lineWidth = 2;
    ctx.stroke();
    ctx.setLineDash([]);
  } else {
    // Inverted shield card: protects interior shape so spraying creates a halo outside
    ctx.beginPath();
    ctx.moveTo(c0.x, c0.y);
    ctx.lineTo(c1.x, c1.y);
    ctx.lineTo(c2.x, c2.y);
    ctx.lineTo(c3.x, c3.y);
    ctx.closePath();
    ctx.setLineDash([6, 6]);
    ctx.strokeStyle = "rgba(35, 31, 28, 0.22)";
    ctx.lineWidth = 1.2;
    ctx.stroke();
    ctx.setLineDash([]);

    ctx.beginPath();
    traceStencilShapeSubpath(ctx, stencil, w * 0.5, h * 0.5, camera);
    if (frostedBlur) {
      ctx.save();
      ctx.clip();
      drawCanvasBackdropBlur(ctx, w, h, minX, minY, maxX, maxY, 7, fastBlur);
      ctx.restore();
    }
    ctx.fillStyle = frostedBlur ? "rgba(214, 195, 168, 0.48)" : "rgba(214, 195, 168, 0.62)";
    ctx.fill();
    const shieldSheen = ctx.createLinearGradient(c0.x, c0.y, c2.x, c2.y);
    shieldSheen.addColorStop(0, "rgba(255, 252, 246, 0.22)");
    shieldSheen.addColorStop(0.5, "rgba(214, 195, 168, 0.04)");
    shieldSheen.addColorStop(1, "rgba(182, 160, 130, 0.14)");
    ctx.fillStyle = shieldSheen;
    ctx.fill();
    ctx.strokeStyle = "rgba(184, 74, 50, 0.92)";
    ctx.lineWidth = 2.2;
    ctx.stroke();
  }

  // Rotate stem
  const topMid = handles.localToScreen(0, -ch);
  ctx.beginPath();
  ctx.moveTo(topMid.x, topMid.y);
  ctx.lineTo(handles.rotateHandle.x, handles.rotateHandle.y);
  ctx.strokeStyle = "rgba(184, 74, 50, 0.72)";
  ctx.lineWidth = 2;
  ctx.stroke();

  const knobOuterR = 15;
  const knobInnerR = 12.5;
  ctx.lineCap = "round";
  ctx.lineJoin = "round";

  // Move handle (top-left — 4-directional arrow)
  const mx = handles.moveHandle.x;
  const my = handles.moveHandle.y;
  ctx.beginPath();
  ctx.arc(mx, my, knobOuterR, 0, Math.PI * 2);
  ctx.fillStyle = "#FBF8F2";
  ctx.fill();
  ctx.beginPath();
  ctx.arc(mx, my, knobInnerR, 0, Math.PI * 2);
  ctx.fillStyle = "#231F1C";
  ctx.fill();
  ctx.strokeStyle = "#FBF8F2";
  ctx.lineWidth = 1.65;
  const mLen = 6.5;
  const mHead = 2.35;
  ctx.beginPath();
  // Cross shafts
  ctx.moveTo(mx - mLen, my);
  ctx.lineTo(mx + mLen, my);
  ctx.moveTo(mx, my - mLen);
  ctx.lineTo(mx, my + mLen);
  // North arrowhead
  ctx.moveTo(mx - mHead, my - mLen + mHead);
  ctx.lineTo(mx, my - mLen);
  ctx.lineTo(mx + mHead, my - mLen + mHead);
  // South arrowhead
  ctx.moveTo(mx - mHead, my + mLen - mHead);
  ctx.lineTo(mx, my + mLen);
  ctx.lineTo(mx + mHead, my + mLen - mHead);
  // West arrowhead
  ctx.moveTo(mx - mLen + mHead, my - mHead);
  ctx.lineTo(mx - mLen, my);
  ctx.lineTo(mx - mLen + mHead, my + mHead);
  // East arrowhead
  ctx.moveTo(mx + mLen - mHead, my - mHead);
  ctx.lineTo(mx + mLen, my);
  ctx.lineTo(mx + mLen - mHead, my + mHead);
  ctx.stroke();

  // Rotate handle (top stem — curved circular rotation arrow)
  const rx = handles.rotateHandle.x;
  const ry = handles.rotateHandle.y;
  ctx.beginPath();
  ctx.arc(rx, ry, knobOuterR, 0, Math.PI * 2);
  ctx.fillStyle = "#FBF8F2";
  ctx.fill();
  ctx.beginPath();
  ctx.arc(rx, ry, knobInnerR, 0, Math.PI * 2);
  ctx.fillStyle = "#B84A32";
  ctx.fill();
  const rotArcR = 5.2;
  const rotStart = (65 * Math.PI) / 180;
  const rotEnd = (335 * Math.PI) / 180;
  ctx.strokeStyle = "#FBF8F2";
  ctx.lineWidth = 1.75;
  ctx.beginPath();
  ctx.arc(rx, ry, rotArcR, rotStart, rotEnd, false);
  const tipX = rx + Math.cos(rotEnd) * rotArcR;
  const tipY = ry + Math.sin(rotEnd) * rotArcR;
  const backX = Math.sin(rotEnd);
  const backY = -Math.cos(rotEnd);
  const normX = Math.cos(rotEnd);
  const normY = Math.sin(rotEnd);
  ctx.moveTo(tipX + backX * 3.1 + normX * 2.2, tipY + backY * 3.1 + normY * 2.2);
  ctx.lineTo(tipX, tipY);
  ctx.lineTo(tipX + backX * 3.1 - normX * 2.2, tipY + backY * 3.1 - normY * 2.2);
  ctx.stroke();

  // Resize handle (bottom-right — diagonal two-directional arrow aligned with stencil corner)
  const sx = handles.resizeHandle.x;
  const sy = handles.resizeHandle.y;
  ctx.beginPath();
  ctx.arc(sx, sy, knobOuterR, 0, Math.PI * 2);
  ctx.fillStyle = "#FBF8F2";
  ctx.fill();
  ctx.beginPath();
  ctx.arc(sx, sy, knobInnerR, 0, Math.PI * 2);
  ctx.fillStyle = "#C98E34";
  ctx.fill();
  const diagRad = ((Number(stencil.rotation) || 0) * Math.PI) / 180 + Math.PI * 0.25;
  const ux = Math.cos(diagRad);
  const uy = Math.sin(diagRad);
  const vx = -uy;
  const vy = ux;
  const rLen = 6.0;
  const rBack = 2.9;
  const rWing = 2.6;
  const p1x = sx - ux * rLen;
  const p1y = sy - uy * rLen;
  const p2x = sx + ux * rLen;
  const p2y = sy + uy * rLen;
  ctx.strokeStyle = "#231F1C";
  ctx.lineWidth = 1.8;
  ctx.beginPath();
  ctx.moveTo(p1x, p1y);
  ctx.lineTo(p2x, p2y);
  ctx.moveTo(p1x + ux * rBack + vx * rWing, p1y + uy * rBack + vy * rWing);
  ctx.lineTo(p1x, p1y);
  ctx.lineTo(p1x + ux * rBack - vx * rWing, p1y + uy * rBack - vy * rWing);
  ctx.moveTo(p2x - ux * rBack + vx * rWing, p2y - uy * rBack + vy * rWing);
  ctx.lineTo(p2x, p2y);
  ctx.lineTo(p2x - ux * rBack - vx * rWing, p2y - uy * rBack - vy * rWing);
  ctx.stroke();

  ctx.restore();
}

export function snapAngleWithMagnet(angleDeg, stepDeg = 15, magnetDeg = 3.0) {
  const norm = ((((Number(angleDeg) || 0) % 360) + 540) % 360) - 180;
  const nearest = Math.round(norm / stepDeg) * stepDeg;
  if (Math.abs(norm - nearest) <= magnetDeg) {
    return nearest === -180 ? 180 : nearest;
  }
  return Number(norm.toFixed(1));
}

export function computeDraftingGuideHandles(guide, w, h, camera) {
  const halfW = w * 0.5;
  const halfH = h * 0.5;
  const zoom = Math.max(0.05, camera.zoom);
  const scx = halfW + (Number(guide.cx) - camera.centerX) * zoom;
  const scy = halfH + (Number(guide.cy) - camera.centerY) * zoom;
  const screenSize = Math.max(24, Number(guide.size || 160) * zoom);
  const rad = ((Number(guide.rotation) || 0) * Math.PI) / 180;
  const cosR = Math.cos(rad);
  const sinR = Math.sin(rad);
  const localToScreen = (lx, ly) => ({
    x: scx + lx * cosR - ly * sinR,
    y: scy + lx * sinR + ly * cosR
  });
  const worldToLocal = (wx, wy) => {
    const dx = wx - Number(guide.cx);
    const dy = wy - Number(guide.cy);
    return {
      x: dx * cosR + dy * sinR,
      y: -dx * sinR + dy * cosR
    };
  };
  const localToWorld = (lx, ly) => ({
    x: Number(guide.cx) + lx * cosR - ly * sinR,
    y: Number(guide.cy) + lx * sinR + ly * cosR
  });

  const halfThickScreen = Math.max(22, Math.min(34, screenSize * 0.145));
  const halfThickWorld = halfThickScreen / zoom;

  if (guide.type === "ruler") {
    return {
      center: { x: scx, y: scy },
      screenSize,
      halfThickScreen,
      halfThickWorld,
      moveHandle: localToScreen(-screenSize, 0),
      rotateHandle: localToScreen(0, -halfThickScreen - 34),
      resizeHandle: localToScreen(screenSize, 0),
      resizeAxisRad: rad,
      localToScreen,
      worldToLocal,
      localToWorld
    };
  }
  if (guide.type === "protractor") {
    return {
      center: { x: scx, y: scy },
      screenSize,
      halfThickScreen,
      halfThickWorld,
      moveHandle: { x: scx, y: scy },
      rotateHandle: localToScreen(0, -screenSize - 34),
      resizeHandle: localToScreen(screenSize, 0),
      resizeAxisRad: rad,
      localToScreen,
      worldToLocal,
      localToWorld
    };
  }
  // Compass
  return {
    center: { x: scx, y: scy },
    screenSize,
    halfThickScreen,
    halfThickWorld,
    moveHandle: { x: scx, y: scy },
    rotateHandle: null,
    resizeHandle: localToScreen(screenSize, 0),
    resizeAxisRad: rad,
    localToScreen,
    worldToLocal,
    localToWorld
  };
}

export function beginDraftingGuideSnap(guide, worldPt, camera) {
  if (!guide || !worldPt || !camera) return null;
  const zoom = Math.max(0.05, camera.zoom);
  const tolWorld = 34 / zoom;
  const rad = ((Number(guide.rotation) || 0) * Math.PI) / 180;
  const cosR = Math.cos(rad);
  const sinR = Math.sin(rad);
  const dx = worldPt.x - Number(guide.cx);
  const dy = worldPt.y - Number(guide.cy);
  const lx = dx * cosR + dy * sinR;
  const ly = -dx * sinR + dy * cosR;
  const size = Number(guide.size || 160);

  if (guide.type === "ruler") {
    const screenSize = Math.max(24, size * zoom);
    const halfThickWorld = Math.max(22, Math.min(34, screenSize * 0.145)) / zoom;
    if (Math.abs(lx) <= size + tolWorld * 1.15) {
      const distTop = Math.abs(ly + halfThickWorld);
      const distBot = Math.abs(ly - halfThickWorld);
      const minD = Math.min(distTop, distBot);
      if (minD <= tolWorld) {
        const edgeSign = distTop <= distBot ? -1 : 1;
        const snappedY = edgeSign * halfThickWorld;
        return {
          mode: "ruler_edge",
          edgeSign,
          halfThickWorld,
          sweptDeg: null,
          point: {
            x: Number(guide.cx) + lx * cosR - snappedY * sinR,
            y: Number(guide.cy) + lx * sinR + snappedY * cosR
          }
        };
      }
    }
    return null;
  }

  if (guide.type === "protractor") {
    const distFromCenter = Math.hypot(lx, ly);
    const arcDist = ly <= tolWorld * 0.65 ? Math.abs(distFromCenter - size) : Infinity;
    const baseDist = Math.abs(lx) <= size + tolWorld * 0.8 ? Math.abs(ly) : Infinity;
    if (Math.min(arcDist, baseDist) > tolWorld) return null;
    if (arcDist <= baseDist) {
      let theta = Math.atan2(ly, lx);
      if (theta > 0) theta = theta > Math.PI * 0.5 ? -Math.PI : 0;
      const sx = Math.cos(theta) * size;
      const sy = Math.sin(theta) * size;
      return {
        mode: "protractor_arc",
        startAngle: theta,
        lastAngle: theta,
        unwrappedAngle: theta,
        sweptDeg: 0,
        point: {
          x: Number(guide.cx) + sx * cosR - sy * sinR,
          y: Number(guide.cy) + sx * sinR + sy * cosR
        }
      };
    }
    return {
      mode: "protractor_base",
      sweptDeg: null,
      point: {
        x: Number(guide.cx) + lx * cosR,
        y: Number(guide.cy) + lx * sinR
      }
    };
  }

  // Compass: snap to outer perimeter circle of radius `size`
  const dist = Math.hypot(dx, dy);
  if (Math.abs(dist - size) <= tolWorld) {
    const theta = Math.atan2(dy, dx);
    return {
      mode: "compass_arc",
      startAngle: theta,
      lastAngle: theta,
      unwrappedAngle: theta,
      sweptDeg: 0,
      point: {
        x: Number(guide.cx) + Math.cos(theta) * size,
        y: Number(guide.cy) + Math.sin(theta) * size
      }
    };
  }
  return null;
}

export function projectDraftingGuidePoints(guide, snapState, worldPt) {
  if (!guide || !snapState || !worldPt) return [worldPt];
  const rad = ((Number(guide.rotation) || 0) * Math.PI) / 180;
  const cosR = Math.cos(rad);
  const sinR = Math.sin(rad);
  const cx = Number(guide.cx);
  const cy = Number(guide.cy);
  const size = Number(guide.size || 160);
  const dx = worldPt.x - cx;
  const dy = worldPt.y - cy;
  const lx = dx * cosR + dy * sinR;
  const ly = -dx * sinR + dy * cosR;

  if (snapState.mode === "ruler_edge") {
    const snappedY = snapState.edgeSign * snapState.halfThickWorld;
    return [
      {
        x: cx + lx * cosR - snappedY * sinR,
        y: cy + lx * sinR + snappedY * cosR
      }
    ];
  }

  if (snapState.mode === "protractor_base") {
    return [
      {
        x: cx + lx * cosR,
        y: cy + lx * sinR
      }
    ];
  }

  if (snapState.mode === "protractor_arc") {
    let targetTheta = Math.atan2(ly, lx);
    if (targetTheta > 0) targetTheta = targetTheta > Math.PI * 0.5 ? -Math.PI : 0;
    const prevTheta = snapState.lastAngle;
    const delta = targetTheta - prevTheta;
    const stepRad = (6 * Math.PI) / 180;
    const steps = Math.max(1, Math.min(40, Math.ceil(Math.abs(delta) / stepRad)));
    const pts = [];
    for (let i = 1; i <= steps; i++) {
      const a = prevTheta + (delta * i) / steps;
      const px = Math.cos(a) * size;
      const py = Math.sin(a) * size;
      pts.push({
        x: cx + px * cosR - py * sinR,
        y: cy + px * sinR + py * cosR
      });
    }
    snapState.lastAngle = targetTheta;
    snapState.unwrappedAngle = targetTheta;
    snapState.sweptDeg = Math.min(180, Math.round((Math.abs(targetTheta - snapState.startAngle) * 180) / Math.PI));
    return pts;
  }

  if (snapState.mode === "compass_arc") {
    const rawTheta = Math.atan2(dy, dx);
    let delta = rawTheta - snapState.lastAngle;
    while (delta > Math.PI) delta -= Math.PI * 2;
    while (delta < -Math.PI) delta += Math.PI * 2;
    const stepRad = (6 * Math.PI) / 180;
    const steps = Math.max(1, Math.min(48, Math.ceil(Math.abs(delta) / stepRad)));
    const pts = [];
    for (let i = 1; i <= steps; i++) {
      const a = snapState.lastAngle + (delta * i) / steps;
      pts.push({
        x: cx + Math.cos(a) * size,
        y: cy + Math.sin(a) * size
      });
    }
    snapState.lastAngle = rawTheta;
    snapState.unwrappedAngle += delta;
    snapState.sweptDeg = Math.min(360, Math.round((Math.abs(snapState.unwrappedAngle - snapState.startAngle) * 180) / Math.PI));
    return pts;
  }

  return [worldPt];
}

function drawGuideHandleKnob(ctx, x, y, fillColor, iconKind, axisRad = 0) {
  const knobOuterR = 14.5;
  const knobInnerR = 12;
  ctx.save();
  ctx.lineCap = "round";
  ctx.lineJoin = "round";
  ctx.beginPath();
  ctx.arc(x, y, knobOuterR, 0, Math.PI * 2);
  ctx.fillStyle = "#FBF8F2";
  ctx.fill();
  ctx.beginPath();
  ctx.arc(x, y, knobInnerR, 0, Math.PI * 2);
  ctx.fillStyle = fillColor;
  ctx.fill();

  if (iconKind === "move") {
    ctx.strokeStyle = "#FBF8F2";
    ctx.lineWidth = 1.6;
    const mLen = 6.2;
    const mHead = 2.25;
    ctx.beginPath();
    ctx.moveTo(x - mLen, y);
    ctx.lineTo(x + mLen, y);
    ctx.moveTo(x, y - mLen);
    ctx.lineTo(x, y + mLen);
    ctx.moveTo(x - mHead, y - mLen + mHead);
    ctx.lineTo(x, y - mLen);
    ctx.lineTo(x + mHead, y - mLen + mHead);
    ctx.moveTo(x - mHead, y + mLen - mHead);
    ctx.lineTo(x, y + mLen);
    ctx.lineTo(x + mHead, y + mLen - mHead);
    ctx.moveTo(x - mLen + mHead, y - mHead);
    ctx.lineTo(x - mLen, y);
    ctx.lineTo(x - mLen + mHead, y + mHead);
    ctx.moveTo(x + mLen - mHead, y - mHead);
    ctx.lineTo(x + mLen, y);
    ctx.lineTo(x + mLen - mHead, y + mHead);
    ctx.stroke();
  } else if (iconKind === "rotate") {
    const rotArcR = 5.0;
    const rotStart = (65 * Math.PI) / 180;
    const rotEnd = (335 * Math.PI) / 180;
    ctx.strokeStyle = "#FBF8F2";
    ctx.lineWidth = 1.7;
    ctx.beginPath();
    ctx.arc(x, y, rotArcR, rotStart, rotEnd, false);
    const tipX = x + Math.cos(rotEnd) * rotArcR;
    const tipY = y + Math.sin(rotEnd) * rotArcR;
    const backX = Math.sin(rotEnd);
    const backY = -Math.cos(rotEnd);
    const normX = Math.cos(rotEnd);
    const normY = Math.sin(rotEnd);
    ctx.moveTo(tipX + backX * 3.0 + normX * 2.1, tipY + backY * 3.0 + normY * 2.1);
    ctx.lineTo(tipX, tipY);
    ctx.lineTo(tipX + backX * 3.0 - normX * 2.1, tipY + backY * 3.0 - normY * 2.1);
    ctx.stroke();
  } else {
    const ux = Math.cos(axisRad);
    const uy = Math.sin(axisRad);
    const vx = -uy;
    const vy = ux;
    const rLen = 5.8;
    const rBack = 2.8;
    const rWing = 2.5;
    const p1x = x - ux * rLen;
    const p1y = y - uy * rLen;
    const p2x = x + ux * rLen;
    const p2y = y + uy * rLen;
    ctx.strokeStyle = "#231F1C";
    ctx.lineWidth = 1.75;
    ctx.beginPath();
    ctx.moveTo(p1x, p1y);
    ctx.lineTo(p2x, p2y);
    ctx.moveTo(p1x + ux * rBack + vx * rWing, p1y + uy * rBack + vy * rWing);
    ctx.lineTo(p1x, p1y);
    ctx.lineTo(p1x + ux * rBack - vx * rWing, p1y + uy * rBack - vy * rWing);
    ctx.moveTo(p2x - ux * rBack + vx * rWing, p2y - uy * rBack + vy * rWing);
    ctx.lineTo(p2x, p2y);
    ctx.lineTo(p2x - ux * rBack - vx * rWing, p2y - uy * rBack - vy * rWing);
    ctx.stroke();
  }
  ctx.restore();
}

function drawGuidePillBadge(ctx, x, y, text, accent = false, screenW = 0, screenH = 0, frostedBlur = true, fastBlur = false) {
  ctx.save();
  ctx.font = "600 11.5px -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif";
  const metrics = ctx.measureText(text);
  const padX = 9;
  const pillW = Math.max(38, metrics.width + padX * 2);
  const pillH = 22;
  const rx = x - pillW * 0.5;
  const ry = y - pillH * 0.5;
  ctx.beginPath();
  ctx.roundRect(rx, ry, pillW, pillH, 11);
  if (frostedBlur && screenW > 0 && screenH > 0) {
    ctx.save();
    ctx.clip();
    drawCanvasBackdropBlur(ctx, screenW, screenH, rx, ry, rx + pillW, ry + pillH, 6, fastBlur);
    ctx.restore();
  }
  ctx.fillStyle = frostedBlur
    ? (accent ? "rgba(184, 74, 50, 0.84)" : "rgba(31, 41, 55, 0.80)")
    : (accent ? "rgba(184, 74, 50, 0.94)" : "rgba(31, 41, 55, 0.92)");
  ctx.fill();
  ctx.strokeStyle = accent ? "rgba(251, 248, 242, 0.72)" : "rgba(201, 142, 52, 0.65)";
  ctx.lineWidth = 1.1;
  ctx.stroke();
  ctx.fillStyle = "#FBF8F2";
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.fillText(text, x, y + 0.5);
  ctx.restore();
}

export function drawActiveDraftingGuideOverlay(ctx, guide, w, h, camera, snapState = null, options = null) {
  if (!guide) return;
  const frostedBlur = options?.frostedBlur !== false;
  const fastBlur = Boolean(options?.fastBlur);
  const handles = computeDraftingGuideHandles(guide, w, h, camera);
  const { center, screenSize, halfThickScreen, moveHandle, rotateHandle, resizeHandle, resizeAxisRad, localToScreen } = handles;
  const rotRad = ((Number(guide.rotation) || 0) * Math.PI) / 180;
  const displayAngle = Math.round(Number(guide.rotation) || 0);
  const isCardinal = Math.abs(displayAngle % 15) === 0;

  ctx.save();
  if (guide.type === "ruler") {
    const absCos = Math.abs(Math.cos(rotRad));
    const absSin = Math.abs(Math.sin(rotRad));
    const extX = screenSize * absCos + halfThickScreen * absSin;
    const extY = screenSize * absSin + halfThickScreen * absCos;

    ctx.save();
    ctx.translate(center.x, center.y);
    ctx.rotate(rotRad);

    // Frosted drafting acrylic straightedge body with real backdrop blur
    ctx.beginPath();
    ctx.roundRect(-screenSize, -halfThickScreen, screenSize * 2, halfThickScreen * 2, 6);
    if (frostedBlur) {
      ctx.save();
      ctx.clip();
      drawCanvasBackdropBlur(
        ctx,
        w,
        h,
        center.x - extX,
        center.y - extY,
        center.x + extX,
        center.y + extY,
        10,
        fastBlur
      );
      ctx.restore();
    }

    ctx.fillStyle = frostedBlur ? "rgba(232, 240, 248, 0.54)" : "rgba(232, 240, 248, 0.78)";
    ctx.fill();
    const rulerSheen = ctx.createLinearGradient(0, -halfThickScreen, 0, halfThickScreen);
    rulerSheen.addColorStop(0, "rgba(255, 255, 255, 0.28)");
    rulerSheen.addColorStop(0.45, "rgba(232, 240, 248, 0.06)");
    rulerSheen.addColorStop(1, "rgba(210, 224, 240, 0.20)");
    ctx.fillStyle = rulerSheen;
    ctx.fill();
    ctx.strokeStyle = "rgba(38, 63, 94, 0.84)";
    ctx.lineWidth = 1.65;
    ctx.stroke();

    // Active snapped edge warm highlight
    if (snapState?.mode === "ruler_edge") {
      const ey = snapState.edgeSign * halfThickScreen;
      ctx.beginPath();
      ctx.moveTo(-screenSize, ey);
      ctx.lineTo(screenSize, ey);
      ctx.strokeStyle = "#B84A32";
      ctx.lineWidth = 3.0;
      ctx.stroke();
    }

    // Subtle brass center reference hairline
    ctx.beginPath();
    ctx.moveTo(-screenSize + 14, 0);
    ctx.lineTo(screenSize - 14, 0);
    ctx.strokeStyle = "rgba(184, 134, 52, 0.35)";
    ctx.lineWidth = 1;
    ctx.stroke();

    // Graduated ticks along BOTH edges
    const tickSpacingPx = 10;
    const maxTick = Math.floor((screenSize - 12) / tickSpacingPx);
    ctx.strokeStyle = "rgba(38, 63, 94, 0.62)";
    ctx.beginPath();
    for (let i = -maxTick; i <= maxTick; i++) {
      const tx = i * tickSpacingPx;
      const isMajor = i % 10 === 0;
      const isMid = !isMajor && i % 5 === 0;
      const tickLen = isMajor ? 10.5 : isMid ? 7.2 : 4.2;
      ctx.moveTo(tx, -halfThickScreen);
      ctx.lineTo(tx, -halfThickScreen + tickLen);
      ctx.moveTo(tx, halfThickScreen);
      ctx.lineTo(tx, halfThickScreen - tickLen);
    }
    ctx.lineWidth = 1.05;
    ctx.stroke();

    ctx.restore();

    // Rotate stem
    const topMid = localToScreen(0, -halfThickScreen);
    ctx.beginPath();
    ctx.moveTo(topMid.x, topMid.y);
    ctx.lineTo(rotateHandle.x, rotateHandle.y);
    ctx.strokeStyle = "rgba(38, 63, 94, 0.72)";
    ctx.lineWidth = 1.8;
    ctx.stroke();

    // Center angle badge
    drawGuidePillBadge(ctx, center.x, center.y, `${displayAngle}°`, isCardinal, w, h, frostedBlur, fastBlur);
    drawGuideHandleKnob(ctx, moveHandle.x, moveHandle.y, "#231F1C", "move");
    drawGuideHandleKnob(ctx, rotateHandle.x, rotateHandle.y, "#2D4B73", "rotate");
    drawGuideHandleKnob(ctx, resizeHandle.x, resizeHandle.y, "#C98E34", "resize", resizeAxisRad);
  } else if (guide.type === "protractor") {
    const innerR = screenSize * 0.56;
    ctx.save();
    ctx.translate(center.x, center.y);
    ctx.rotate(rotRad);

    // Frosted acrylic semicircular body with unblurred inner cutout window
    ctx.beginPath();
    ctx.arc(0, 0, screenSize, Math.PI, 0, false);
    ctx.lineTo(screenSize, 0);
    ctx.lineTo(-screenSize, 0);
    ctx.closePath();
    ctx.moveTo(innerR, 0);
    ctx.arc(0, 0, innerR, 0, Math.PI, true);
    ctx.closePath();
    if (frostedBlur) {
      ctx.save();
      ctx.clip("evenodd");
      drawCanvasBackdropBlur(
        ctx,
        w,
        h,
        center.x - screenSize,
        center.y - screenSize,
        center.x + screenSize,
        center.y + screenSize,
        10,
        fastBlur
      );
      ctx.restore();
    }
    ctx.fillStyle = frostedBlur ? "rgba(232, 240, 248, 0.52)" : "rgba(232, 240, 248, 0.76)";
    ctx.fill("evenodd");
    const protSheen = ctx.createLinearGradient(0, -screenSize, 0, 0);
    protSheen.addColorStop(0, "rgba(255, 255, 255, 0.26)");
    protSheen.addColorStop(0.55, "rgba(232, 240, 248, 0.06)");
    protSheen.addColorStop(1, "rgba(210, 224, 240, 0.20)");
    ctx.fillStyle = protSheen;
    ctx.fill("evenodd");

    // Outer arc + baseline border
    ctx.beginPath();
    ctx.arc(0, 0, screenSize, Math.PI, 0, false);
    ctx.closePath();
    ctx.strokeStyle = "rgba(38, 63, 94, 0.84)";
    ctx.lineWidth = 1.65;
    ctx.stroke();

    // Inner cutout rim
    ctx.beginPath();
    ctx.arc(0, 0, innerR, Math.PI, 0, false);
    ctx.strokeStyle = "rgba(38, 63, 94, 0.42)";
    ctx.lineWidth = 1.1;
    ctx.stroke();

    // Active snap highlight
    if (snapState?.mode === "protractor_arc") {
      ctx.beginPath();
      ctx.arc(0, 0, screenSize, Math.PI, 0, false);
      ctx.strokeStyle = "#B84A32";
      ctx.lineWidth = 2.8;
      ctx.stroke();
    } else if (snapState?.mode === "protractor_base") {
      ctx.beginPath();
      ctx.moveTo(-screenSize, 0);
      ctx.lineTo(screenSize, 0);
      ctx.strokeStyle = "#B84A32";
      ctx.lineWidth = 2.8;
      ctx.stroke();
    }

    // Live swept sector shimmer when drawing an arc
    if (snapState?.mode === "protractor_arc" && snapState.sweptDeg > 0) {
      const a0 = snapState.startAngle;
      const a1 = snapState.lastAngle;
      ctx.beginPath();
      ctx.moveTo(0, 0);
      ctx.arc(0, 0, screenSize, Math.min(a0, a1), Math.max(a0, a1), false);
      ctx.closePath();
      ctx.fillStyle = "rgba(184, 74, 50, 0.16)";
      ctx.fill();
    }

    // Degree tick marks (every 5°, medium every 15°, major every 45°)
    ctx.strokeStyle = "rgba(38, 63, 94, 0.65)";
    ctx.beginPath();
    for (let deg = 0; deg <= 180; deg += 5) {
      const a = Math.PI + (deg * Math.PI) / 180;
      const isMajor = deg % 45 === 0;
      const isMid = !isMajor && deg % 15 === 0;
      const tickLen = isMajor ? 12 : isMid ? 8 : 4.5;
      const r0 = screenSize;
      const r1 = Math.max(innerR + 2, screenSize - tickLen);
      ctx.moveTo(Math.cos(a) * r0, Math.sin(a) * r0);
      ctx.lineTo(Math.cos(a) * r1, Math.sin(a) * r1);
    }
    ctx.lineWidth = 1.05;
    ctx.stroke();

    // Degree numerals when large enough to stay legible
    if (screenSize >= 90) {
      ctx.fillStyle = "rgba(38, 63, 94, 0.82)";
      ctx.font = "600 9.5px -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif";
      ctx.textAlign = "center";
      ctx.textBaseline = "middle";
      const labelR = Math.max(innerR + 12, screenSize - 21);
      for (const deg of [30, 60, 90, 120, 150]) {
        const a = Math.PI + (deg * Math.PI) / 180;
        ctx.fillText(`${deg}°`, Math.cos(a) * labelR, Math.sin(a) * labelR);
      }
    }

    // Center crosshair
    ctx.strokeStyle = "rgba(184, 74, 50, 0.55)";
    ctx.lineWidth = 1.1;
    ctx.beginPath();
    ctx.moveTo(-10, 0);
    ctx.lineTo(10, 0);
    ctx.moveTo(0, -10);
    ctx.lineTo(0, 6);
    ctx.stroke();

    ctx.restore();

    // Rotate stem
    const apex = localToScreen(0, -screenSize);
    ctx.beginPath();
    ctx.moveTo(apex.x, apex.y);
    ctx.lineTo(rotateHandle.x, rotateHandle.y);
    ctx.strokeStyle = "rgba(38, 63, 94, 0.72)";
    ctx.lineWidth = 1.8;
    ctx.stroke();

    // Badge above center inside cutout
    const badgePos = localToScreen(0, -Math.max(26, innerR * 0.54));
    const badgeText =
      snapState?.mode === "protractor_arc" && snapState.sweptDeg > 0
        ? `∠ ${snapState.sweptDeg}°`
        : `${displayAngle}°`;
    drawGuidePillBadge(ctx, badgePos.x, badgePos.y, badgeText, snapState?.mode === "protractor_arc" || isCardinal, w, h, frostedBlur, fastBlur);

    drawGuideHandleKnob(ctx, moveHandle.x, moveHandle.y, "#231F1C", "move");
    drawGuideHandleKnob(ctx, rotateHandle.x, rotateHandle.y, "#2D4B73", "rotate");
    drawGuideHandleKnob(ctx, resizeHandle.x, resizeHandle.y, "#C98E34", "resize", resizeAxisRad);
  } else {
    // Compass: dashed guide circle + live swept arc sector + brass radius arm + center pin
    ctx.save();

    if (snapState?.mode === "compass_arc" && snapState.sweptDeg > 0) {
      const startA = snapState.startAngle;
      const endA = snapState.unwrappedAngle;
      const sweep = Math.min(Math.PI * 2, Math.abs(endA - startA));
      const ccw = endA < startA;
      ctx.beginPath();
      ctx.moveTo(center.x, center.y);
      ctx.arc(center.x, center.y, screenSize, startA, startA + (ccw ? -sweep : sweep), ccw);
      ctx.closePath();
      ctx.fillStyle = "rgba(184, 74, 50, 0.12)";
      ctx.fill();
    }

    // Perimeter guide circle
    ctx.beginPath();
    ctx.arc(center.x, center.y, screenSize, 0, Math.PI * 2);
    ctx.setLineDash(snapState?.mode === "compass_arc" ? [] : [8, 6]);
    ctx.strokeStyle = snapState?.mode === "compass_arc" ? "#B84A32" : "rgba(38, 63, 94, 0.80)";
    ctx.lineWidth = snapState?.mode === "compass_arc" ? 2.4 : 1.75;
    ctx.stroke();
    ctx.setLineDash([]);

    // Subtle cardinal tick marks on circle rim
    ctx.strokeStyle = "rgba(38, 63, 94, 0.45)";
    ctx.lineWidth = 1.15;
    ctx.beginPath();
    for (let i = 0; i < 8; i++) {
      const a = (i * Math.PI) / 4;
      const tick = i % 2 === 0 ? 8 : 5;
      ctx.moveTo(center.x + Math.cos(a) * (screenSize - tick), center.y + Math.sin(a) * (screenSize - tick));
      ctx.lineTo(center.x + Math.cos(a) * (screenSize + 2), center.y + Math.sin(a) * (screenSize + 2));
    }
    ctx.stroke();

    // Brass drafting arm from center pin to radius handle
    ctx.beginPath();
    ctx.moveTo(center.x, center.y);
    ctx.lineTo(resizeHandle.x, resizeHandle.y);
    ctx.strokeStyle = "rgba(201, 142, 52, 0.88)";
    ctx.lineWidth = 2.6;
    ctx.stroke();
    ctx.beginPath();
    ctx.moveTo(center.x, center.y);
    ctx.lineTo(resizeHandle.x, resizeHandle.y);
    ctx.strokeStyle = "rgba(38, 63, 94, 0.55)";
    ctx.lineWidth = 1.0;
    ctx.stroke();

    ctx.restore();

    // Live radius or swept-angle pill badge
    const badgeLabel =
      snapState?.mode === "compass_arc" && snapState.sweptDeg > 0
        ? `${snapState.sweptDeg}°`
        : `R ${Math.round(Number(guide.size || 125))}`;
    drawGuidePillBadge(ctx, center.x, center.y - 28, badgeLabel, snapState?.mode === "compass_arc", w, h, frostedBlur, fastBlur);

    drawGuideHandleKnob(ctx, moveHandle.x, moveHandle.y, "#231F1C", "move");
    drawGuideHandleKnob(ctx, resizeHandle.x, resizeHandle.y, "#C98E34", "resize", resizeAxisRad);
  }
  ctx.restore();
}

function distToSegmentSq(px, py, ax, ay, bx, by) {
  const abx = bx - ax;
  const aby = by - ay;
  const lenSq = abx * abx + aby * aby;
  if (lenSq < 0.0001) {
    const dx = px - ax;
    const dy = py - ay;
    return dx * dx + dy * dy;
  }
  const t = Math.max(0, Math.min(1, ((px - ax) * abx + (py - ay) * aby) / lenSq));
  const dx = px - (ax + t * abx);
  const dy = py - (ay + t * aby);
  return dx * dx + dy * dy;
}

function segmentsIntersect(ax1, ay1, ax2, ay2, bx1, by1, bx2, by2) {
  const d1 = (bx2 - bx1) * (ay1 - by1) - (by2 - by1) * (ax1 - bx1);
  const d2 = (bx2 - bx1) * (ay2 - by1) - (by2 - by1) * (ax2 - bx1);
  const d3 = (ax2 - ax1) * (by1 - ay1) - (ay2 - ay1) * (bx1 - ax1);
  const d4 = (ax2 - ax1) * (by2 - ay1) - (ay2 - ay1) * (bx2 - ax1);
  return ((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0)) && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0));
}

function segmentsDistanceSq(ax1, ay1, ax2, ay2, bx1, by1, bx2, by2) {
  if (segmentsIntersect(ax1, ay1, ax2, ay2, bx1, by1, bx2, by2)) return 0;
  let best = distToSegmentSq(ax1, ay1, bx1, by1, bx2, by2);
  const d2 = distToSegmentSq(ax2, ay2, bx1, by1, bx2, by2);
  if (d2 < best) best = d2;
  const d3 = distToSegmentSq(bx1, by1, ax1, ay1, ax2, ay2);
  if (d3 < best) best = d3;
  const d4 = distToSegmentSq(bx2, by2, ax1, ay1, ax2, ay2);
  if (d4 < best) best = d4;
  return best;
}

function areStrokesNear(a, b, maxDist) {
  const countA = Math.min(a.pointsX?.length || 0, a.pointsY?.length || 0);
  const countB = Math.min(b.pointsX?.length || 0, b.pointsY?.length || 0);
  if (countA === 0 || countB === 0) return false;
  const maxDistSq = maxDist * maxDist;

  if (countA === 1 && countB === 1) {
    const dx = a.pointsX[0] - b.pointsX[0];
    const dy = a.pointsY[0] - b.pointsY[0];
    return dx * dx + dy * dy <= maxDistSq;
  }
  if (countA === 1) {
    const px = a.pointsX[0], py = a.pointsY[0];
    for (let j = 0; j < countB - 1; j++) {
      if (distToSegmentSq(px, py, b.pointsX[j], b.pointsY[j], b.pointsX[j + 1], b.pointsY[j + 1]) <= maxDistSq) {
        return true;
      }
    }
    return false;
  }
  if (countB === 1) {
    const px = b.pointsX[0], py = b.pointsY[0];
    for (let i = 0; i < countA - 1; i++) {
      if (distToSegmentSq(px, py, a.pointsX[i], a.pointsY[i], a.pointsX[i + 1], a.pointsY[i + 1]) <= maxDistSq) {
        return true;
      }
    }
    return false;
  }

  const stepA = Math.max(1, Math.floor((countA - 1) / 36));
  const stepB = Math.max(1, Math.floor((countB - 1) / 36));
  for (let i = 0; i < countA - 1; ) {
    const nextI = Math.min(countA - 1, i + stepA);
    const ax1 = a.pointsX[i], ay1 = a.pointsY[i];
    const ax2 = a.pointsX[nextI], ay2 = a.pointsY[nextI];
    const segAMinX = Math.min(ax1, ax2) - maxDist;
    const segAMaxX = Math.max(ax1, ax2) + maxDist;
    const segAMinY = Math.min(ay1, ay2) - maxDist;
    const segAMaxY = Math.max(ay1, ay2) + maxDist;

    if (segAMaxX >= b.minX && segAMinX <= b.maxX && segAMaxY >= b.minY && segAMinY <= b.maxY) {
      for (let j = 0; j < countB - 1; ) {
        const nextJ = Math.min(countB - 1, j + stepB);
        const bx1 = b.pointsX[j], by1 = b.pointsY[j];
        const bx2 = b.pointsX[nextJ], by2 = b.pointsY[nextJ];
        if (
          Math.max(bx1, bx2) >= segAMinX &&
          Math.min(bx1, bx2) <= segAMaxX &&
          Math.max(by1, by2) >= segAMinY &&
          Math.min(by1, by2) <= segAMaxY
        ) {
          if (segmentsDistanceSq(ax1, ay1, ax2, ay2, bx1, by1, bx2, by2) <= maxDistSq) {
            return true;
          }
        }
        j = nextJ;
      }
    }
    i = nextI;
  }
  return false;
}

/**
 * Finds the contiguous cluster of strokes by the same artist connected to `seedStroke`
 * (touching, intersecting, or within `maxGapWorld` world units).
 */
export function findContiguousStrokeIds(seedStroke, strokes, maxGapWorld = 34, maxClusterSize = 60) {
  if (!seedStroke || !seedStroke.id) return new Set();
  const sameArtist = strokes.filter((s) => s.userId === seedStroke.userId && s.id);
  const visited = new Set([seedStroke.id]);
  if (sameArtist.length <= 1) return visited;

  const queue = [seedStroke];
  let head = 0;
  while (head < queue.length && visited.size < maxClusterSize) {
    const current = queue[head++];
    for (const candidate of sameArtist) {
      if (visited.has(candidate.id)) continue;
      const pad = maxGapWorld + ((Number(current.strokeWidth || 4) + Number(candidate.strokeWidth || 4)) * 0.5);
      if (
        current.maxX + pad < candidate.minX ||
        candidate.maxX + pad < current.minX ||
        current.maxY + pad < candidate.minY ||
        candidate.maxY + pad < current.minY
      ) {
        continue;
      }
      if (areStrokesNear(current, candidate, pad)) {
        visited.add(candidate.id);
        queue.push(candidate);
        if (visited.size >= maxClusterSize) break;
      }
    }
  }
  return visited;
}

export function drawHighlightHalo(ctx, strokes, highlightedStrokeIds, w, h, camera) {
  if (!highlightedStrokeIds || highlightedStrokeIds.size === 0) return;
  const halfW = w * 0.5;
  const halfH = h * 0.5;
  const zoom = camera.zoom;

  ctx.save();
  ctx.lineCap = "round";
  ctx.lineJoin = "round";
  ctx.strokeStyle = "rgba(201, 142, 52, 0.45)";
  ctx.fillStyle = "rgba(201, 142, 52, 0.45)";

  for (const s of strokes) {
    if (!highlightedStrokeIds.has(s.id)) continue;
    const count = Math.min(s.pointsX.length, s.pointsY.length);
    if (count === 0) continue;
    const screenW = Math.max(3, s.strokeWidth * zoom);
    if (count === 1) {
      const sx = halfW + (s.pointsX[0] - camera.centerX) * zoom;
      const sy = halfH + (s.pointsY[0] - camera.centerY) * zoom;
      ctx.beginPath();
      ctx.arc(sx, sy, screenW + 8, 0, Math.PI * 2);
      ctx.fill();
    } else {
      ctx.lineWidth = screenW + 12;
      ctx.beginPath();
      ctx.moveTo(halfW + (s.pointsX[0] - camera.centerX) * zoom, halfH + (s.pointsY[0] - camera.centerY) * zoom);
      for (let i = 1; i < count; i++) {
        ctx.lineTo(halfW + (s.pointsX[i] - camera.centerX) * zoom, halfH + (s.pointsY[i] - camera.centerY) * zoom);
      }
      ctx.stroke();
    }
  }
  ctx.restore();
}

export function findNearestStroke(strokes, worldX, worldY, toleranceWorld, spatialIndex = null) {
  const candidates = spatialIndex ? spatialIndex.queryPoint(worldX, worldY, toleranceWorld + 32) : strokes;
  let best = null;
  let bestDistSq = Infinity;

  for (let idx = candidates.length - 1; idx >= 0; idx--) {
    const s = candidates[idx];
    const count = Math.min(s.pointsX.length, s.pointsY.length);
    if (count === 0) continue;
    const pad = toleranceWorld + (s.strokeWidth || 4) * 0.55;
    if (worldX < s.minX - pad || worldX > s.maxX + pad || worldY < s.minY - pad || worldY > s.maxY + pad) {
      continue;
    }
    const maxDistSq = pad * pad;
    let strokeMin = Infinity;
    for (let i = 0; i < count - 1; i++) {
      const ax = s.pointsX[i], ay = s.pointsY[i];
      const bx = s.pointsX[i + 1], by = s.pointsY[i + 1];
      const abx = bx - ax, aby = by - ay;
      const lenSq = abx * abx + aby * aby;
      let t = 0;
      if (lenSq > 0.0001) {
        t = Math.max(0, Math.min(1, ((worldX - ax) * abx + (worldY - ay) * aby) / lenSq));
      }
      const dx = worldX - (ax + t * abx);
      const dy = worldY - (ay + t * aby);
      const dSq = dx * dx + dy * dy;
      if (dSq < strokeMin) strokeMin = dSq;
    }
    if (strokeMin <= maxDistSq && strokeMin < bestDistSq) {
      bestDistSq = strokeMin;
      best = s;
    }
  }
  return best;
}

function segmentIntersectsRect(ax, ay, bx, by, rMinX, rMinY, rMaxX, rMaxY) {
  // Liang-Barsky line clipping against axis-aligned rectangle
  let t0 = 0;
  let t1 = 1;
  const dx = bx - ax;
  const dy = by - ay;
  const checks = [
    [-dx, ax - rMinX],
    [dx, rMaxX - ax],
    [-dy, ay - rMinY],
    [dy, rMaxY - ay]
  ];
  for (let i = 0; i < 4; i++) {
    const p = checks[i][0];
    const q = checks[i][1];
    if (Math.abs(p) < 1e-8) {
      if (q < 0) return false;
    } else {
      const r = q / p;
      if (p < 0) {
        if (r > t1) return false;
        if (r > t0) t0 = r;
      } else {
        if (r < t0) return false;
        if (r < t1) t1 = r;
      }
    }
  }
  return t0 <= t1;
}

export function findStrokesInRect(strokes, minX, minY, maxX, maxY, spatialIndex = null) {
  const rMinX = Math.min(minX, maxX);
  const rMaxX = Math.max(minX, maxX);
  const rMinY = Math.min(minY, maxY);
  const rMaxY = Math.max(minY, maxY);
  const candidates = spatialIndex
    ? spatialIndex.queryVisible(rMinX - 32, rMinY - 32, rMaxX + 32, rMaxY + 32)
    : strokes;

  const hits = [];
  for (let idx = 0; idx < candidates.length; idx++) {
    const s = candidates[idx];
    const count = Math.min(s.pointsX.length, s.pointsY.length);
    if (count === 0) continue;
    const pad = (s.strokeWidth || 4) * 0.5;
    if (s.maxX < rMinX - pad || s.minX > rMaxX + pad || s.maxY < rMinY - pad || s.minY > rMaxY + pad) {
      continue;
    }
    const exMinX = rMinX - pad;
    const exMaxX = rMaxX + pad;
    const exMinY = rMinY - pad;
    const exMaxY = rMaxY + pad;

    let matched = false;
    if (count === 1) {
      const px = s.pointsX[0];
      const py = s.pointsY[0];
      matched = px >= exMinX && px <= exMaxX && py >= exMinY && py <= exMaxY;
    } else {
      for (let i = 0; i < count - 1; i++) {
        if (
          segmentIntersectsRect(
            s.pointsX[i],
            s.pointsY[i],
            s.pointsX[i + 1],
            s.pointsY[i + 1],
            exMinX,
            exMinY,
            exMaxX,
            exMaxY
          )
        ) {
          matched = true;
          break;
        }
      }
    }
    if (matched) hits.push(s);
  }
  return hits;
}

export function computeMinimapFitBounds(strokes, camera, viewW, viewH) {
  const cx = camera.centerX;
  const cy = camera.centerY;
  const halfVw = (viewW * 0.5) / Math.max(0.05, camera.zoom);
  const halfVh = (viewH * 0.5) / Math.max(0.05, camera.zoom);

  // Always keep the minimap centered on the current viewport while expanding enough to show all strokes
  let maxDistX = Math.max(halfVw, Math.abs(cx));
  let maxDistY = Math.max(halfVh, Math.abs(cy));

  for (const s of strokes) {
    const dx1 = Math.abs(s.minX - cx);
    const dx2 = Math.abs(s.maxX - cx);
    const dy1 = Math.abs(s.minY - cy);
    const dy2 = Math.abs(s.maxY - cy);
    if (dx1 > maxDistX) maxDistX = dx1;
    if (dx2 > maxDistX) maxDistX = dx2;
    if (dy1 > maxDistY) maxDistY = dy1;
    if (dy2 > maxDistY) maxDistY = dy2;
  }

  const halfW = Math.max(maxDistX * 1.12 + 240, 1300);
  const halfH = Math.max(maxDistY * 1.12 + 240, 900);

  return {
    minX: cx - halfW,
    maxX: cx + halfW,
    minY: cy - halfH,
    maxY: cy + halfH,
    centerX: cx,
    centerY: cy,
    halfW,
    halfH
  };
}

const minimapStrokeLayerCache = new WeakMap();
let minimapFrontierOverlayCache = null;

function frontierCellKey(gx, gy) {
  return (gx + 16384) * 32768 + (gy + 16384);
}

export function computeFrontierSectorOverlay(strokes, strokeSig, frontierSectors) {
  const cacheKey = `${strokeSig}|${frontierSectors}`;
  if (minimapFrontierOverlayCache && minimapFrontierOverlayCache.cacheKey === cacheKey) {
    return minimapFrontierOverlayCache.data;
  }

  const anchors = new Map();
  for (let i = 0; i < strokes.length; i++) {
    const s = strokes[i];
    if (!s) continue;
    let ax = null;
    let ay = null;
    if (s.chunkId) {
      const parsed = parseSector(s.chunkId);
      if (parsed) {
        ax = parsed[0];
        ay = parsed[1];
      }
    }
    if (ax == null || ay == null) {
      const hasBounds = Number.isFinite(s.minX) && Number.isFinite(s.maxX) && Number.isFinite(s.minY) && Number.isFinite(s.maxY);
      const cx = hasBounds
        ? (s.minX + s.maxX) * 0.5
        : (Array.isArray(s.pointsX) && s.pointsX.length ? Number(s.pointsX[0]) || 0 : 0);
      const cy = hasBounds
        ? (s.minY + s.maxY) * 0.5
        : (Array.isArray(s.pointsY) && s.pointsY.length ? Number(s.pointsY[0]) || 0 : 0);
      ax = Math.floor(cx / WALL_SECTOR_SIZE);
      ay = Math.floor(cy / WALL_SECTOR_SIZE);
    }
    const aKey = frontierCellKey(ax, ay);
    if (!anchors.has(aKey)) anchors.set(aKey, [ax, ay]);
  }
  if (anchors.size === 0) {
    anchors.set(frontierCellKey(0, 0), [0, 0]);
  }

  const allowed = new Set();
  const cells = [];
  const rad = Math.max(0, Math.round(frontierSectors));
  for (const [ax, ay] of anchors.values()) {
    for (let dx = -rad; dx <= rad; dx++) {
      for (let dy = -rad; dy <= rad; dy++) {
        const gx = ax + dx;
        const gy = ay + dy;
        const k = frontierCellKey(gx, gy);
        if (!allowed.has(k)) {
          allowed.add(k);
          cells.push([gx, gy]);
        }
      }
    }
  }

  const edges = [];
  for (let i = 0; i < cells.length; i++) {
    const gx = cells[i][0];
    const gy = cells[i][1];
    const x0 = gx * WALL_SECTOR_SIZE;
    const x1 = (gx + 1) * WALL_SECTOR_SIZE;
    const y0 = gy * WALL_SECTOR_SIZE;
    const y1 = (gy + 1) * WALL_SECTOR_SIZE;
    if (!allowed.has(frontierCellKey(gx, gy - 1))) edges.push([x0, y0, x1, y0]);
    if (!allowed.has(frontierCellKey(gx, gy + 1))) edges.push([x0, y1, x1, y1]);
    if (!allowed.has(frontierCellKey(gx - 1, gy))) edges.push([x0, y0, x0, y1]);
    if (!allowed.has(frontierCellKey(gx + 1, gy))) edges.push([x1, y0, x1, y1]);
  }

  const data = { cells, edges };
  minimapFrontierOverlayCache = { cacheKey, data };
  return data;
}

export function drawMinimap(
  canvas,
  strokes,
  camera,
  viewW,
  viewH,
  freshPulses = [],
  lockedBounds = null,
  interactionState = null,
  spatialIndex = null,
  frontierSectors = 0
) {
  const ctx = canvas.getContext("2d");
  if (!ctx) return null;
  const dpr = window.devicePixelRatio || 1;
  const rect = canvas.getBoundingClientRect();
  const w = Math.max(120, Math.round(rect.width));
  const h = Math.max(90, Math.round(rect.height));
  if (canvas.width !== w * dpr || canvas.height !== h * dpr) {
    canvas.width = w * dpr;
    canvas.height = h * dpr;
  }
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  const showFrontier = frontierSectors > 0;
  ctx.fillStyle = showFrontier ? "#EAE2D4" : "#F6F1E7";
  ctx.fillRect(0, 0, w, h);

  const halfVw = (viewW * 0.5) / Math.max(0.05, camera.zoom);
  const halfVh = (viewH * 0.5) / Math.max(0.05, camera.zoom);
  let minX, maxX, minY, maxY;
  if (lockedBounds) {
    minX = lockedBounds.minX;
    maxX = lockedBounds.maxX;
    minY = lockedBounds.minY;
    maxY = lockedBounds.maxY;
  } else {
    const fit = computeMinimapFitBounds(strokes, camera, viewW, viewH);
    minX = fit.minX;
    maxX = fit.maxX;
    minY = fit.minY;
    maxY = fit.maxY;
  }

  const spanX = Math.max(1, maxX - minX);
  const spanY = Math.max(1, maxY - minY);
  const scale = Math.min(w / spanX, h / spanY);
  const offX = (w - spanX * scale) * 0.5;
  const offY = (h - spanY * scale) * 0.5;
  const toMx = (wx) => offX + (wx - minX) * scale;
  const toMy = (wy) => offY + (wy - minY) * scale;

  // Visible world bounds covering the full canvas (including letterbox margins)
  const visMinX = minX - offX / Math.max(1e-6, scale);
  const visMaxX = minX + (w - offX) / Math.max(1e-6, scale);
  const visMinY = minY - offY / Math.max(1e-6, scale);
  const visMaxY = minY + (h - offY) / Math.max(1e-6, scale);

  const lastId = strokes.length > 0 ? strokes[strokes.length - 1]?.id || "" : "";
  const firstId = strokes.length > 0 ? strokes[0]?.id || "" : "";
  const strokeSig = `${strokes.length}:${firstId}:${lastId}`;

  // Paint buildable frontier limestone island and dashed outer frontier border
  const frontierOverlay = showFrontier
    ? computeFrontierSectorOverlay(strokes, strokeSig, frontierSectors)
    : null;
  if (frontierOverlay) {
    ctx.fillStyle = "#F6F1E7";
    const cellPx = WALL_SECTOR_SIZE * scale;
    const drawCellPx = cellPx + 0.5;
    for (let i = 0; i < frontierOverlay.cells.length; i++) {
      const gx = frontierOverlay.cells[i][0];
      const gy = frontierOverlay.cells[i][1];
      const wx0 = gx * WALL_SECTOR_SIZE;
      const wy0 = gy * WALL_SECTOR_SIZE;
      if (wx0 + WALL_SECTOR_SIZE < visMinX || wx0 > visMaxX || wy0 + WALL_SECTOR_SIZE < visMinY || wy0 > visMaxY) {
        continue;
      }
      ctx.fillRect(toMx(wx0), toMy(wy0), drawCellPx, drawCellPx);
    }
  }

  // Subtle dashed sector grid (auto-strides when zoomed far out so it stays clean)
  const sectorPx = WALL_SECTOR_SIZE * scale;
  const sectorStride = Math.max(1, Math.ceil(22 / Math.max(0.001, sectorPx)));
  const gridStep = WALL_SECTOR_SIZE * sectorStride;
  const startSx = Math.floor(visMinX / gridStep) * gridStep;
  const startSy = Math.floor(visMinY / gridStep) * gridStep;

  ctx.save();
  ctx.strokeStyle = "rgba(155, 138, 118, 0.34)";
  ctx.lineWidth = 0.85;
  ctx.setLineDash([3, 3]);
  ctx.beginPath();
  for (let wx = startSx; wx <= visMaxX; wx += gridStep) {
    const sx = toMx(wx);
    ctx.moveTo(sx, 0);
    ctx.lineTo(sx, h);
  }
  for (let wy = startSy; wy <= visMaxY; wy += gridStep) {
    const sy = toMy(wy);
    ctx.moveTo(0, sy);
    ctx.lineTo(w, sy);
  }
  ctx.stroke();
  ctx.setLineDash([]);

  if (frontierOverlay && frontierOverlay.edges.length > 0) {
    ctx.strokeStyle = "rgba(184, 74, 50, 0.44)";
    ctx.lineWidth = 1.2;
    ctx.setLineDash([4, 3]);
    ctx.beginPath();
    for (let i = 0; i < frontierOverlay.edges.length; i++) {
      const e = frontierOverlay.edges[i];
      if (
        Math.max(e[0], e[2]) < visMinX ||
        Math.min(e[0], e[2]) > visMaxX ||
        Math.max(e[1], e[3]) < visMinY ||
        Math.min(e[1], e[3]) > visMaxY
      ) {
        continue;
      }
      ctx.moveTo(toMx(e[0]), toMy(e[1]));
      ctx.lineTo(toMx(e[2]), toMy(e[3]));
    }
    ctx.stroke();
    ctx.setLineDash([]);
  }

  // Origin (0,0) brass/terracotta crosshair
  const ox = toMx(0);
  const oy = toMy(0);
  if (ox >= -10 && ox <= w + 10 && oy >= -10 && oy <= h + 10) {
    ctx.strokeStyle = "rgba(184, 74, 50, 0.45)";
    ctx.lineWidth = 1.1;
    ctx.beginPath();
    ctx.moveTo(ox - 5, oy);
    ctx.lineTo(ox + 5, oy);
    ctx.moveTo(ox, oy - 5);
    ctx.lineTo(ox, oy + 5);
    ctx.stroke();
  }
  ctx.restore();

  // Padded offscreen stroke-layer cache (2× size) + SpatialStrokeIndex culling:
  // panning across the wall blits 1 cached minimap stroke bitmap instead of looping all strokes!
  let layerCache = minimapStrokeLayerCache.get(canvas);
  const scaleMatches = layerCache && Math.abs(layerCache.scale - scale) / Math.max(1e-6, scale) < 0.008;
  const boundsCovered =
    layerCache &&
    visMinX >= layerCache.minX &&
    visMaxX <= layerCache.maxX &&
    visMinY >= layerCache.minY &&
    visMaxY <= layerCache.maxY;

  if (
    !layerCache ||
    layerCache.strokeSig !== strokeSig ||
    layerCache.dpr !== dpr ||
    !scaleMatches ||
    !boundsCovered
  ) {
    const padW = w * 2;
    const padH = h * 2;
    const offCanvas = layerCache?.canvas || document.createElement("canvas");
    const targetPxW = Math.round(padW * dpr);
    const targetPxH = Math.round(padH * dpr);
    if (offCanvas.width !== targetPxW || offCanvas.height !== targetPxH) {
      offCanvas.width = targetPxW;
      offCanvas.height = targetPxH;
    }
    const octx = offCanvas.getContext("2d");
    const cWorldX = (visMinX + visMaxX) * 0.5;
    const cWorldY = (visMinY + visMaxY) * 0.5;
    const padHalfWorldW = (padW * 0.5) / Math.max(1e-6, scale);
    const padHalfWorldH = (padH * 0.5) / Math.max(1e-6, scale);
    const cMinX = cWorldX - padHalfWorldW;
    const cMaxX = cWorldX + padHalfWorldW;
    const cMinY = cWorldY - padHalfWorldH;
    const cMaxY = cWorldY + padHalfWorldH;

    if (octx) {
      octx.setTransform(dpr, 0, 0, dpr, 0, 0);
      octx.clearRect(0, 0, padW, padH);
      octx.lineCap = "round";
      octx.lineJoin = "round";
      const candidates = spatialIndex
        ? spatialIndex.queryVisible(cMinX, cMinY, cMaxX, cMaxY)
        : strokes;
      for (const s of candidates) {
        const count = Math.min(s.pointsX.length, s.pointsY.length);
        if (count < 2) continue;
        if (s.maxX < cMinX || s.minX > cMaxX || s.maxY < cMinY || s.minY > cMaxY) continue;
        octx.strokeStyle = argbToRgba(s.colorArgb, 0.84);
        octx.lineWidth = Math.max(1.15, Math.min(5.2, s.strokeWidth * scale * 1.35));
        const step = count > 28 ? Math.max(1, Math.floor(count / 22)) : 1;
        octx.beginPath();
        octx.moveTo((s.pointsX[0] - cMinX) * scale, (s.pointsY[0] - cMinY) * scale);
        for (let i = step; i < count; i += step) {
          octx.lineTo((s.pointsX[i] - cMinX) * scale, (s.pointsY[i] - cMinY) * scale);
        }
        if ((count - 1) % step !== 0) {
          octx.lineTo((s.pointsX[count - 1] - cMinX) * scale, (s.pointsY[count - 1] - cMinY) * scale);
        }
        octx.stroke();
      }
    }

    layerCache = {
      canvas: offCanvas,
      strokeSig,
      dpr,
      scale,
      minX: cMinX,
      maxX: cMaxX,
      minY: cMinY,
      maxY: cMaxY,
      cssW: padW,
      cssH: padH
    };
    minimapStrokeLayerCache.set(canvas, layerCache);
  }

  if (layerCache?.canvas) {
    const drawX = (layerCache.minX - visMinX) * scale;
    const drawY = (layerCache.minY - visMinY) * scale;
    ctx.drawImage(layerCache.canvas, drawX, drawY, layerCache.cssW, layerCache.cssH);
  }

  // Live "Fresh Ink" golden pulse ripples for newly arriving strokes
  if (freshPulses && freshPulses.length) {
    const now = Date.now();
    for (const p of freshPulses) {
      const age = Math.max(0, now - p.createdAtMs);
      if (age >= 12000) continue;
      const life = Math.max(0, 1 - age / 12000);
      const cycle = (age % 1500) / 1500;
      const px = toMx(p.worldX);
      const py = toMy(p.worldY);
      if (px < -24 || px > w + 24 || py < -24 || py > h + 24) continue;
      ctx.save();
      ctx.strokeStyle = `rgba(201, 142, 52, ${((1 - cycle) * 0.78 * life).toFixed(3)})`;
      ctx.lineWidth = 1.8;
      ctx.beginPath();
      ctx.arc(px, py, 4 + cycle * 14, 0, Math.PI * 2);
      ctx.stroke();
      ctx.fillStyle = `rgba(201, 142, 52, ${(0.95 * life).toFixed(3)})`;
      ctx.beginPath();
      ctx.arc(px, py, 3, 0, Math.PI * 2);
      ctx.fill();
      ctx.restore();
    }
  }

  // Viewport rectangle + center reticle dot (with tactile hover/grab highlight)
  const cx = toMx(camera.centerX);
  const cy = toMy(camera.centerY);
  const vw = Math.max(10, (halfVw * 2) * scale);
  const vh = Math.max(10, (halfVh * 2) * scale);
  const vx = cx - vw * 0.5;
  const vy = cy - vh * 0.5;
  const isGrabbingVp = Boolean(interactionState?.draggingViewport);
  const isHoveringVp = Boolean(interactionState?.hoveringViewport);

  ctx.save();
  if (isGrabbingVp) {
    ctx.strokeStyle = "rgba(184, 74, 50, 0.28)";
    ctx.lineWidth = 5;
    ctx.strokeRect(vx, vy, vw, vh);
  }
  ctx.fillStyle = isGrabbingVp
    ? "rgba(184, 74, 50, 0.24)"
    : isHoveringVp
      ? "rgba(184, 74, 50, 0.19)"
      : "rgba(184, 74, 50, 0.13)";
  ctx.strokeStyle = "#B84A32";
  ctx.lineWidth = isGrabbingVp ? 2.1 : isHoveringVp ? 1.9 : 1.6;
  ctx.fillRect(vx, vy, vw, vh);
  ctx.strokeRect(vx, vy, vw, vh);

  ctx.fillStyle = "#231D19";
  ctx.beginPath();
  ctx.arc(cx, cy, isGrabbingVp ? 2.7 : 2.3, 0, Math.PI * 2);
  ctx.fill();
  ctx.fillStyle = "#FFFFFF";
  ctx.beginPath();
  ctx.arc(cx, cy, 1.0, 0, Math.PI * 2);
  ctx.fill();
  ctx.restore();

  return {
    minX,
    maxX,
    minY,
    maxY,
    scale,
    offX,
    offY,
    width: w,
    height: h,
    vpRect: { x: vx, y: vy, w: vw, h: vh, cx, cy }
  };
}

export function drawArtistThumbnail(canvas, strokes) {
  const ctx = canvas.getContext("2d");
  if (!ctx || !strokes || strokes.length === 0) return;
  const dpr = window.devicePixelRatio || 1;
  const w = 68, h = 68;
  canvas.width = w * dpr;
  canvas.height = h * dpr;
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  ctx.fillStyle = "#FBF8F2";
  ctx.fillRect(0, 0, w, h);

  let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
  for (const s of strokes) {
    if (s.minX < minX) minX = s.minX;
    if (s.minY < minY) minY = s.minY;
    if (s.maxX > maxX) maxX = s.maxX;
    if (s.maxY > maxY) maxY = s.maxY;
  }
  const pad = 6;
  const spanW = Math.max(24, maxX - minX);
  const spanH = Math.max(24, maxY - minY);
  const scale = Math.min((w - pad * 2) / spanW, (h - pad * 2) / spanH);
  const ox = (w - spanW * scale) * 0.5;
  const oy = (h - spanH * scale) * 0.5;

  ctx.lineCap = "round";
  ctx.lineJoin = "round";
  for (const s of strokes) {
    const count = Math.min(s.pointsX.length, s.pointsY.length);
    if (count < 2) continue;
    ctx.strokeStyle = argbToRgba(s.colorArgb, Math.max(0.5, s.opacity || 0.85));
    ctx.lineWidth = Math.max(1.5, Math.min(5, (s.strokeWidth || 4) * scale));
    ctx.beginPath();
    ctx.moveTo(ox + (s.pointsX[0] - minX) * scale, oy + (s.pointsY[0] - minY) * scale);
    for (let i = 1; i < count; i++) {
      ctx.lineTo(ox + (s.pointsX[i] - minX) * scale, oy + (s.pointsY[i] - minY) * scale);
    }
    ctx.stroke();
  }
}

/**
 * Renders a live, tactile miniature brush stroke preview onto a small canvas inside the Pigment Drawer.
 * Uses the real tactile stroke renderer with a subtle light -> firm -> light pressure curve so the user
 * immediately feels tool texture, tip size, pigment, opacity, and blend mode before touching the wall.
 */
export function renderNibPreview(canvas, opts = {}) {
  if (!canvas) return;
  const ctx = canvas.getContext("2d");
  if (!ctx) return;
  const dpr = Math.min(2, window.devicePixelRatio || 1);
  const w = Math.max(120, Math.round(canvas.clientWidth || 220));
  const h = Math.max(36, Math.round(canvas.clientHeight || 44));
  if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
    canvas.width = Math.round(w * dpr);
    canvas.height = Math.round(h * dpr);
  }
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

  const toneKey = opts.surfaceTone || "limestone";
  const toneBg = {
    limestone: "#F3EFE6",
    paper: "#FAF7F0",
    slate: "#232528",
    blueprint: "#1B3654"
  }[toneKey] || "#F3EFE6";
  const isDarkTone = toneKey === "slate" || toneKey === "blueprint";
  ctx.fillStyle = toneBg;
  ctx.fillRect(0, 0, w, h);

  // Subtle reference rule line so light pigments & multiply/screen blend modes stay legible
  ctx.strokeStyle = isDarkTone ? "rgba(247,241,232,0.16)" : "rgba(46,36,31,0.09)";
  ctx.lineWidth = 1;
  ctx.beginPath();
  ctx.moveTo(12, h * 0.5);
  ctx.lineTo(w - 12, h * 0.5);
  ctx.stroke();

  const steps = 28;
  const padX = Math.max(18, Math.min(30, (Number(opts.strokeWidth) || 6) * 0.8 + 14));
  const spanX = Math.max(40, w - padX * 2);
  const ampY = Math.max(5, Math.min(11, h * 0.22));
  const pointsX = [];
  const pointsY = [];
  const pointsP = [];
  for (let i = 0; i <= steps; i++) {
    const t = i / steps;
    const x = padX + t * spanX;
    const y = h * 0.5 + Math.sin(t * Math.PI * 2 - Math.PI * 0.15) * ampY;
    const p = 0.24 + 0.72 * Math.sin(t * Math.PI);
    pointsX.push(x);
    pointsY.push(y);
    pointsP.push(Number(p.toFixed(2)));
  }

  const previewStrokeWidth = Math.max(1.5, Math.min(26, (Number(opts.strokeWidth) || 5) * 0.72));
  const sampleStroke = {
    id: null,
    toolId: opts.toolId || "graphite_pencil",
    colorArgb: Number(opts.colorArgb ?? 0xff2e241f),
    strokeWidth: previewStrokeWidth,
    opacity: Math.max(0.12, Math.min(1, Number(opts.opacity ?? 0.85))),
    blendMode: opts.blendMode || "normal",
    seed: 1337,
    pointsX,
    pointsY,
    pointsP: opts.simulatePressure ? pointsP : undefined,
    minX: 0,
    minY: 0,
    maxX: w,
    maxY: h
  };

  drawStrokeTactile(
    ctx,
    sampleStroke,
    w,
    h,
    { centerX: w * 0.5, centerY: h * 0.5, zoom: 1 },
    1.0,
    true
  );
}

