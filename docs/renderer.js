export const MAX_STROKES_PER_HOUR = 30;
export const WALL_SECTOR_SIZE = 1200;

export const DRAWING_TOOLS = [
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
    defaultOpacity: 0.88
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
    defaultOpacity: 0.78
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
    defaultOpacity: 0.74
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
    defaultOpacity: 0.62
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
    defaultOpacity: 0.92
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
    defaultOpacity: 0.96
  }
];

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

export function toolById(id) {
  return DRAWING_TOOLS.find((t) => t.id === id) || DRAWING_TOOLS[1];
}

export function isToolUnlocked(tool, totalStrokes, activeDays) {
  if (tool.requiredStrokes === 0 && tool.requiredDays === 0) return true;
  return totalStrokes >= tool.requiredStrokes || activeDays >= tool.requiredDays;
}

export function toolProgress(tool, totalStrokes, activeDays) {
  if (isToolUnlocked(tool, totalStrokes, activeDays)) return 1;
  const sp = tool.requiredStrokes > 0 ? Math.min(1, totalStrokes / tool.requiredStrokes) : 0;
  const dp = tool.requiredDays > 0 ? Math.min(1, activeDays / tool.requiredDays) : 0;
  return Math.max(sp, dp);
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

function seededRand(seed) {
  let s = (Number(seed) || 1) % 2147483647;
  if (s <= 0) s += 2147483646;
  return () => {
    s = (s * 16807) % 2147483647;
    return (s - 1) / 2147483646;
  };
}

export function drawInfiniteWallSurface(ctx, w, h, camera, richSurfaceGrain = true) {
  ctx.fillStyle = "#F6F1E7";
  ctx.fillRect(0, 0, w, h);

  const halfW = w * 0.5;
  const halfH = h * 0.5;
  const zoom = camera.zoom;

  const worldLeft = camera.centerX - halfW / zoom;
  const worldRight = camera.centerX + halfW / zoom;
  const worldTop = camera.centerY - halfH / zoom;
  const worldBottom = camera.centerY + halfH / zoom;

  // Fine architectural dot grid when rich surface grain is enabled and zoomed in enough
  const dotStep = !richSurfaceGrain ? 0 : zoom >= 0.45 ? 100 : zoom >= 0.12 ? 300 : zoom >= 0.04 ? 1200 : 0;
  if (dotStep > 0 && dotStep * zoom >= 12) {
    const startDotX = Math.floor(worldLeft / dotStep) * dotStep;
    const startDotY = Math.floor(worldTop / dotStep) * dotStep;

    ctx.fillStyle = "rgba(35, 29, 25, 0.11)";
    for (let wx = startDotX; wx <= worldRight; wx += dotStep) {
      const sx = halfW + (wx - camera.centerX) * zoom;
      for (let wy = startDotY; wy <= worldBottom; wy += dotStep) {
        const sy = halfH + (wy - camera.centerY) * zoom;
        ctx.fillRect(sx - 1, sy - 1, 2, 2);
      }
    }
  }

  // Subtle sector boundary lines (stride automatically when zoomed far out so grid never crowds artwork)
  const sectorStride = Math.max(1, Math.ceil(64 / Math.max(0.0001, WALL_SECTOR_SIZE * zoom)));
  const gridStep = WALL_SECTOR_SIZE * sectorStride;
  const startSecX = Math.floor(worldLeft / gridStep) * gridStep;
  const startSecY = Math.floor(worldTop / gridStep) * gridStep;

  ctx.strokeStyle = "rgba(184, 74, 50, 0.12)";
  ctx.lineWidth = 1;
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

  // Origin crosshair
  const ox = halfW + (0 - camera.centerX) * zoom;
  const oy = halfH + (0 - camera.centerY) * zoom;
  if (ox >= -20 && ox <= w + 20 && oy >= -20 && oy <= h + 20) {
    ctx.strokeStyle = "rgba(184, 74, 50, 0.32)";
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    ctx.moveTo(ox - 12, oy);
    ctx.lineTo(ox + 12, oy);
    ctx.moveTo(ox, oy - 12);
    ctx.lineTo(ox, oy + 12);
    ctx.stroke();
  }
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

  const pts = new Array(count);
  for (let i = 0; i < count; i++) {
    pts[i] = [
      halfW + (xs[i] - camera.centerX) * zoom,
      halfH + (ys[i] - camera.centerY) * zoom
    ];
  }

  const sw = Math.max(minStrokePx, stroke.strokeWidth * zoom);
  const opacity = Number(stroke.opacity) || 0.85;
  const toolId = stroke.toolId || "graphite_pencil";
  const rand = seededRand(stroke.seed || 7);

  ctx.save();
  ctx.lineCap = "round";
  ctx.lineJoin = "round";

  const tracePath = (dx = 0, dy = 0) => {
    ctx.beginPath();
    ctx.moveTo(pts[0][0] + dx, pts[0][1] + dy);
    for (let i = 1; i < count; i++) {
      ctx.lineTo(pts[i][0] + dx, pts[i][1] + dy);
    }
  };

  if (!richSurfaceGrain) {
    // Lightweight single-pass rendering when Paper & Brush Grain is off
    if (toolId === "felt_marker") ctx.lineCap = "square";
    tracePath(0, 0);
    ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
    ctx.lineWidth = sw;
    ctx.stroke();
    ctx.restore();
    return;
  }

  if (toolId === "stone_scratch") {
    // Sunlit limestone bevel highlight + sharp incised groove
    tracePath(sw * 0.45, sw * 0.45);
    ctx.strokeStyle = "rgba(255, 253, 248, 0.72)";
    ctx.lineWidth = sw * 0.9;
    ctx.stroke();

    tracePath(0, 0);
    ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
    ctx.lineWidth = sw * 0.78;
    ctx.stroke();
  } else if (toolId === "graphite_pencil") {
    // Dry multi-grain lead passes
    for (let p = 0; p < 3; p++) {
      const ox = (rand() - 0.5) * sw * 0.38;
      const oy = (rand() - 0.5) * sw * 0.38;
      tracePath(ox, oy);
      ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * (p === 0 ? 0.58 : 0.32));
      ctx.lineWidth = sw * (p === 0 ? 0.92 : 0.56);
      ctx.stroke();
    }
  } else if (toolId === "vine_charcoal") {
    tracePath(0, 0);
    ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * 0.55);
    ctx.lineWidth = sw * 1.12;
    ctx.stroke();

    tracePath(0, 0);
    ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity * 0.4);
    ctx.lineWidth = sw * 0.65;
    ctx.stroke();

    // Powdery stipple dust along path
    ctx.fillStyle = argbToRgba(stroke.colorArgb, opacity * 0.45);
    const step = Math.max(1, Math.floor(count / 45));
    for (let i = 0; i < count; i += step) {
      for (let d = 0; d < 3; d++) {
        const rx = pts[i][0] + (rand() - 0.5) * sw * 1.35;
        const ry = pts[i][1] + (rand() - 0.5) * sw * 1.35;
        const r = Math.max(0.7, rand() * sw * 0.22);
        ctx.beginPath();
        ctx.arc(rx, ry, r, 0, Math.PI * 2);
        ctx.fill();
      }
    }
  } else if (toolId === "felt_marker") {
    ctx.lineCap = "square";
    tracePath(0, 0);
    ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
    ctx.lineWidth = sw;
    ctx.stroke();
  } else if (toolId === "sumi_brush") {
    // Velocity-tapered ink segments
    ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
    for (let i = 0; i < count - 1; i++) {
      const dx = pts[i + 1][0] - pts[i][0];
      const dy = pts[i + 1][1] - pts[i][1];
      const dist = Math.hypot(dx, dy);
      const t = i / Math.max(1, count - 1);
      const endTaper = Math.sin(Math.min(1, t * 4) * Math.PI * 0.5) * Math.sin(Math.min(1, (1 - t) * 4) * Math.PI * 0.5);
      const speedFactor = Math.max(0.35, 1.15 - dist / (sw * 3.5 + 14));
      ctx.lineWidth = Math.max(1.2, sw * speedFactor * (0.35 + 0.75 * endTaper));
      ctx.beginPath();
      ctx.moveTo(pts[i][0], pts[i][1]);
      ctx.lineTo(pts[i + 1][0], pts[i + 1][1]);
      ctx.stroke();
    }
  } else {
    // Atelier Gouache impasto body + top highlight ridge
    tracePath(0, 0);
    ctx.strokeStyle = argbToRgba(stroke.colorArgb, opacity);
    ctx.lineWidth = sw;
    ctx.stroke();

    tracePath(-sw * 0.14, -sw * 0.14);
    ctx.strokeStyle = "rgba(255, 252, 245, 0.22)";
    ctx.lineWidth = sw * 0.34;
    ctx.stroke();
  }

  ctx.restore();
}

export function drawHighlightHalo(ctx, strokes, highlightedUserId, w, h, camera) {
  if (!highlightedUserId) return;
  const halfW = w * 0.5;
  const halfH = h * 0.5;
  const zoom = camera.zoom;

  ctx.save();
  ctx.lineCap = "round";
  ctx.lineJoin = "round";
  ctx.strokeStyle = "rgba(201, 142, 52, 0.45)";

  for (const s of strokes) {
    if (s.userId !== highlightedUserId) continue;
    const count = Math.min(s.pointsX.length, s.pointsY.length);
    if (count < 2) continue;
    ctx.lineWidth = Math.max(3, s.strokeWidth * zoom) + 12;
    ctx.beginPath();
    ctx.moveTo(halfW + (s.pointsX[0] - camera.centerX) * zoom, halfH + (s.pointsY[0] - camera.centerY) * zoom);
    for (let i = 1; i < count; i++) {
      ctx.lineTo(halfW + (s.pointsX[i] - camera.centerX) * zoom, halfH + (s.pointsY[i] - camera.centerY) * zoom);
    }
    ctx.stroke();
  }
  ctx.restore();
}

export function findNearestStroke(strokes, worldX, worldY, toleranceWorld) {
  let best = null;
  let bestDistSq = Infinity;

  for (let idx = strokes.length - 1; idx >= 0; idx--) {
    const s = strokes[idx];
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

export function drawMinimap(canvas, strokes, camera, viewW, viewH, freshPulses = [], lockedBounds = null) {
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
  ctx.fillStyle = "#F6F1E7";
  ctx.fillRect(0, 0, w, h);

  const halfVw = (viewW * 0.5) / camera.zoom;
  const halfVh = (viewH * 0.5) / camera.zoom;
  let minX, maxX, minY, maxY;
  if (lockedBounds) {
    minX = lockedBounds.minX;
    maxX = lockedBounds.maxX;
    minY = lockedBounds.minY;
    maxY = lockedBounds.maxY;
  } else {
    minX = Math.min(-600, camera.centerX - halfVw);
    maxX = Math.max(600, camera.centerX + halfVw);
    minY = Math.min(-600, camera.centerY - halfVh);
    maxY = Math.max(600, camera.centerY + halfVh);

    for (const s of strokes) {
      if (s.minX < minX) minX = s.minX;
      if (s.maxX > maxX) maxX = s.maxX;
      if (s.minY < minY) minY = s.minY;
      if (s.maxY > maxY) maxY = s.maxY;
    }
    const padX = (maxX - minX) * 0.12 + 120;
    const padY = (maxY - minY) * 0.12 + 120;
    minX -= padX; maxX += padX; minY -= padY; maxY += padY;
  }

  const scale = Math.min(w / Math.max(1, maxX - minX), h / Math.max(1, maxY - minY));
  const offX = (w - (maxX - minX) * scale) * 0.5;
  const offY = (h - (maxY - minY) * scale) * 0.5;
  const toMx = (wx) => offX + (wx - minX) * scale;
  const toMy = (wy) => offY + (wy - minY) * scale;

  ctx.lineCap = "round";
  ctx.lineJoin = "round";
  for (const s of strokes) {
    const count = Math.min(s.pointsX.length, s.pointsY.length);
    if (count < 2) continue;
    ctx.strokeStyle = argbToRgba(s.colorArgb, 0.8);
    ctx.lineWidth = Math.max(1.2, s.strokeWidth * scale * 1.4);
    ctx.beginPath();
    ctx.moveTo(toMx(s.pointsX[0]), toMy(s.pointsY[0]));
    for (let i = 1; i < count; i += 2) {
      ctx.lineTo(toMx(s.pointsX[i]), toMy(s.pointsY[i]));
    }
    ctx.stroke();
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

  // Viewport rectangle + center reticle dot
  const cx = toMx(camera.centerX);
  const cy = toMy(camera.centerY);
  const vw = Math.max(10, (halfVw * 2) * scale);
  const vh = Math.max(10, (halfVh * 2) * scale);
  const vx = cx - vw * 0.5;
  const vy = cy - vh * 0.5;
  ctx.fillStyle = "rgba(184, 74, 50, 0.14)";
  ctx.strokeStyle = "#B84A32";
  ctx.lineWidth = 1.6;
  ctx.fillRect(vx, vy, vw, vh);
  ctx.strokeRect(vx, vy, vw, vh);

  ctx.fillStyle = "#231D19";
  ctx.beginPath();
  ctx.arc(cx, cy, 2.3, 0, Math.PI * 2);
  ctx.fill();
  ctx.fillStyle = "#FFFFFF";
  ctx.beginPath();
  ctx.arc(cx, cy, 1.0, 0, Math.PI * 2);
  ctx.fill();

  return { minX, maxX, minY, maxY, scale, offX, offY };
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
