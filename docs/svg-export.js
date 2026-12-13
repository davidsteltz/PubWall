// Clean vector SVG exporter for PubWall selected strokes.
// Converts PubWall vector strokes into smooth quadratic Bezier paths,
// variable-width tapered ribbon polygons (pressure / Sumi Brush),
// and soft aerosol-filtered paths (Spray Caps), grouped by artist layer.

function escapeXml(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;");
}

function fmt(n) {
  if (!Number.isFinite(n)) return "0";
  const rounded = Math.round(n * 100) / 100;
  return Object.is(rounded, -0) ? "0" : String(rounded);
}

function argbToHex(argb) {
  const v = Number(argb) >>> 0;
  const r = (v >> 16) & 255;
  const g = (v >> 8) & 255;
  const b = v & 255;
  return (
    "#" +
    r.toString(16).padStart(2, "0") +
    g.toString(16).padStart(2, "0") +
    b.toString(16).padStart(2, "0")
  );
}

function sanitizeBlendMode(raw) {
  const m = String(raw || "normal").toLowerCase();
  if (m === "multiply" || m === "screen" || m === "overlay") return m;
  return "normal";
}

function sanitizeSvgId(raw, fallback = "layer") {
  const clean = String(raw || "")
    .toLowerCase()
    .replace(/[^a-z0-9_-]+/g, "-")
    .replace(/-{2,}/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 48);
  return clean || fallback;
}

function pressureWidthScale(p) {
  const clamped = Math.max(0.05, Math.min(1, Number(p) || 0.5));
  return 0.30 + 1.05 * Math.pow(clamped, 0.85);
}

function extractStrokePoints(stroke) {
  const px = Array.isArray(stroke?.pointsX) ? stroke.pointsX : [];
  const py = Array.isArray(stroke?.pointsY) ? stroke.pointsY : [];
  const pp = Array.isArray(stroke?.pointsP) ? stroke.pointsP : null;
  const count = Math.min(px.length, py.length);
  const pts = [];
  const hasPressure = Boolean(pp && pp.length === count);
  for (let i = 0; i < count; i++) {
    const x = Number(px[i]);
    const y = Number(py[i]);
    if (!Number.isFinite(x) || !Number.isFinite(y)) continue;
    const p = hasPressure && Number.isFinite(Number(pp[i])) ? Number(pp[i]) : null;
    pts.push({ x, y, p });
  }
  return { pts, hasPressure };
}

function buildSmoothCenterlineD(pts, ox, oy) {
  if (pts.length === 0) return "";
  if (pts.length === 1) {
    const x = fmt(pts[0].x - ox);
    const y = fmt(pts[0].y - oy);
    return `M ${x} ${y} L ${fmt(pts[0].x - ox + 0.01)} ${y}`;
  }
  if (pts.length === 2) {
    return `M ${fmt(pts[0].x - ox)} ${fmt(pts[0].y - oy)} L ${fmt(pts[1].x - ox)} ${fmt(pts[1].y - oy)}`;
  }
  let d = `M ${fmt(pts[0].x - ox)} ${fmt(pts[0].y - oy)}`;
  for (let i = 1; i < pts.length - 1; i++) {
    const cx = pts[i].x - ox;
    const cy = pts[i].y - oy;
    const mx = (pts[i].x + pts[i + 1].x) * 0.5 - ox;
    const my = (pts[i].y + pts[i + 1].y) * 0.5 - oy;
    d += ` Q ${fmt(cx)} ${fmt(cy)} ${fmt(mx)} ${fmt(my)}`;
  }
  const last = pts[pts.length - 1];
  d += ` L ${fmt(last.x - ox)} ${fmt(last.y - oy)}`;
  return d;
}

function buildTaperedRibbonD(pts, baseWidth, isSumi, hasPressure, ox, oy) {
  const n = pts.length;
  if (n < 2) return "";
  const left = [];
  const right = [];
  for (let i = 0; i < n; i++) {
    const prev = pts[Math.max(0, i - 1)];
    const next = pts[Math.min(n - 1, i + 1)];
    let dx = next.x - prev.x;
    let dy = next.y - prev.y;
    let len = Math.hypot(dx, dy);
    if (len < 1e-4) {
      dx = 1;
      dy = 0;
      len = 1;
    }
    const nx = -dy / len;
    const ny = dx / len;

    let halfW = baseWidth * 0.5;
    if (hasPressure && pts[i].p !== null) {
      halfW *= pressureWidthScale(pts[i].p);
    } else if (isSumi) {
      const t = i / (n - 1);
      const edgeTaper = Math.sin(Math.min(1, Math.max(0, t)) * Math.PI);
      const segDist = i > 0 ? Math.hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y) : 0;
      const velScale = Math.max(0.45, Math.min(1.18, 1.12 - segDist * 0.015));
      halfW *= (0.28 + 0.78 * Math.pow(edgeTaper, 0.45)) * velScale;
    }
    halfW = Math.max(0.45, halfW);
    left.push({ x: pts[i].x - ox + nx * halfW, y: pts[i].y - oy + ny * halfW });
    right.push({ x: pts[i].x - ox - nx * halfW, y: pts[i].y - oy - ny * halfW });
  }

  let d = `M ${fmt(left[0].x)} ${fmt(left[0].y)}`;
  for (let i = 1; i < n; i++) {
    d += ` L ${fmt(left[i].x)} ${fmt(left[i].y)}`;
  }
  for (let i = n - 1; i >= 0; i--) {
    d += ` L ${fmt(right[i].x)} ${fmt(right[i].y)}`;
  }
  d += " Z";
  return d;
}

export function buildSelectionSvg(strokes, options = {}) {
  const valid = [];
  let minX = Infinity;
  let minY = Infinity;
  let maxX = -Infinity;
  let maxY = -Infinity;
  let maxStrokeWidth = 8;
  let usesSprayFine = false;
  let usesSpraySoft = false;

  for (const s of strokes || []) {
    const { pts, hasPressure } = extractStrokePoints(s);
    if (pts.length === 0) continue;
    const sw = Math.max(0.8, Math.min(120, Number(s.strokeWidth) || 4));
    if (sw > maxStrokeWidth) maxStrokeWidth = sw;
    for (const p of pts) {
      if (p.x < minX) minX = p.x;
      if (p.y < minY) minY = p.y;
      if (p.x > maxX) maxX = p.x;
      if (p.y > maxY) maxY = p.y;
    }
    const toolId = String(s.toolId || "graphite_pencil");
    if (toolId === "spray_fine") usesSprayFine = true;
    if (toolId === "spray_mist" || toolId === "spray_fat") usesSpraySoft = true;
    valid.push({ stroke: s, pts, hasPressure, sw, toolId });
  }

  if (valid.length === 0 || !Number.isFinite(minX)) {
    return null;
  }

  const pad = Math.max(24, Math.ceil(maxStrokeWidth * 1.6));
  const originX = minX - pad;
  const originY = minY - pad;
  const width = Math.max(16, maxX - minX + pad * 2);
  const height = Math.max(16, maxY - minY + pad * 2);

  const title = escapeXml(options.title || "PubWall Vector Selection");
  const desc = escapeXml(
    options.description ||
      `Exported ${valid.length} stroke${valid.length === 1 ? "" : "s"} from PubWall (${options.sectorLabel || "pubwall.art"})`
  );

  // Preserve chronological draw order while tagging consecutive runs by artist
  const lines = [];
  lines.push(`<?xml version="1.0" encoding="UTF-8"?>`);
  lines.push(
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${fmt(width)} ${fmt(height)}" width="${fmt(width)}" height="${fmt(height)}">`
  );
  lines.push(`  <title>${title}</title>`);
  lines.push(`  <desc>${desc}</desc>`);

  if (usesSprayFine || usesSpraySoft) {
    lines.push(`  <defs>`);
    if (usesSprayFine) {
      lines.push(
        `    <filter id="pubwall-spray-fine" x="-25%" y="-25%" width="150%" height="150%"><feGaussianBlur stdDeviation="2.2"/></filter>`
      );
    }
    if (usesSpraySoft) {
      lines.push(
        `    <filter id="pubwall-spray-soft" x="-35%" y="-35%" width="170%" height="170%"><feGaussianBlur stdDeviation="5.5"/></filter>`
      );
    }
    lines.push(`  </defs>`);
  }

  // Group by artist preserving stable layer order (ordered by earliest stroke appearance)
  const artistGroups = new Map();
  for (const item of valid) {
    const uid = String(item.stroke.userId || "artist");
    const authorName = String(item.stroke.authorName || "Wall Artist").trim() || "Wall Artist";
    if (!artistGroups.has(uid)) {
      artistGroups.set(uid, { uid, authorName, items: [] });
    }
    artistGroups.get(uid).items.push(item);
  }

  let groupIdx = 0;
  for (const group of artistGroups.values()) {
    groupIdx += 1;
    const gid = `artist-${groupIdx}-${sanitizeSvgId(group.authorName, "layer")}`;
    lines.push(`  <g id="${escapeXml(gid)}" data-artist="${escapeXml(group.authorName)}">`);
    for (const item of group.items) {
      const { stroke, pts, hasPressure, sw, toolId } = item;
      const hex = argbToHex(stroke.colorArgb);
      const opacity = Math.max(0.05, Math.min(1, Number(stroke.opacity ?? 0.9)));
      const blend = sanitizeBlendMode(stroke.blendMode);
      const blendAttr = blend !== "normal" ? ` style="mix-blend-mode:${blend}"` : "";
      const toolAttr = ` data-tool="${escapeXml(toolId)}"`;
      const isSpray = toolId === "spray_fine" || toolId === "spray_mist" || toolId === "spray_fat";
      const isSumi = toolId === "sumi_brush";

      if (pts.length === 1) {
        const r = Math.max(0.8, sw * 0.5);
        const filterAttr = isSpray
          ? ` filter="url(#${toolId === "spray_fine" ? "pubwall-spray-fine" : "pubwall-spray-soft"})"`
          : "";
        lines.push(
          `    <circle cx="${fmt(pts[0].x - originX)}" cy="${fmt(pts[0].y - originY)}" r="${fmt(r)}" fill="${hex}" fill-opacity="${fmt(opacity)}"${filterAttr}${blendAttr}${toolAttr}/>`
        );
        continue;
      }

      if (!isSpray && (hasPressure || isSumi)) {
        const d = buildTaperedRibbonD(pts, sw, isSumi, hasPressure, originX, originY);
        if (d) {
          lines.push(
            `    <path d="${d}" fill="${hex}" fill-opacity="${fmt(opacity)}" stroke="none"${blendAttr}${toolAttr}/>`
          );
        }
      } else {
        const d = buildSmoothCenterlineD(pts, originX, originY);
        if (d) {
          const effectiveWidth = isSpray ? sw * (toolId === "spray_fine" ? 0.72 : 0.88) : sw;
          const effectiveOpacity = isSpray ? Math.min(opacity, toolId === "spray_mist" ? 0.55 : 0.78) : opacity;
          const filterAttr = isSpray
            ? ` filter="url(#${toolId === "spray_fine" ? "pubwall-spray-fine" : "pubwall-spray-soft"})"`
            : "";
          lines.push(
            `    <path d="${d}" fill="none" stroke="${hex}" stroke-width="${fmt(effectiveWidth)}" stroke-opacity="${fmt(effectiveOpacity)}" stroke-linecap="round" stroke-linejoin="round"${filterAttr}${blendAttr}${toolAttr}/>`
          );
        }
      }
    }
    lines.push(`  </g>`);
  }

  lines.push(`</svg>`);
  return {
    svg: lines.join("\n"),
    strokeCount: valid.length,
    artistCount: artistGroups.size,
    width: Math.round(width),
    height: Math.round(height)
  };
}

export function prepareSelectionSvgDownload(strokes, options = {}) {
  const built = buildSelectionSvg(strokes, options);
  if (!built) return { ok: false, reason: "empty" };
  const slug = sanitizeSvgId(options.slug || "pubwall-selection", "pubwall-selection");
  const filename = `${slug}.svg`;
  const blob = new Blob([built.svg], { type: "image/svg+xml;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  return {
    ok: true,
    svg: built.svg,
    blob,
    url,
    filename,
    strokeCount: built.strokeCount,
    artistCount: built.artistCount,
    width: built.width,
    height: built.height,
    byteSize: blob.size
  };
}

export function exportStrokesAsSvg(strokes, options = {}) {
  const prepared = prepareSelectionSvgDownload(strokes, options);
  if (!prepared.ok) return prepared;
  try {
    const a = document.createElement("a");
    a.href = prepared.url;
    a.download = prepared.filename;
    a.style.display = "none";
    document.body.appendChild(a);
    a.click();
    setTimeout(() => {
      try { a.remove(); } catch {}
      try { URL.revokeObjectURL(prepared.url); } catch {}
    }, 1500);
    return { ok: true, shared: false, strokeCount: prepared.strokeCount, filename: prepared.filename };
  } catch (err) {
    try { URL.revokeObjectURL(prepared.url); } catch {}
    return { ok: false, reason: err?.message || "export_failed" };
  }
}
