/**
 * Pure Gallery Stroll waypoint planner & stall detector for PubWall.
 *
 * Solves Stroll getting trapped wandering inside one sector by:
 * 1. Drawing candidates across the FULL painted wall (`seedIndex.sectors` + chunk bounding boxes)
 *    merged with any currently loaded live clusters (`activeStrokes()`).
 * 2. Maintaining a rolling visited-sector cooldown list (default last 10 sectors) rather than
 *    wiping history prematurely or only tracking tiny sub-clusters inside the loaded chunk.
 * 3. Enforcing a viewport-aware minimum hop distance (>= 1.5–2x viewport world width) so each
 *    glide travels to a meaningfully distinct neighborhood.
 * 4. Mixing dense/active multi-artist clusters (~70%) with fresh exploratory hops (~30%) across
 *    lesser-visited sectors so Stroll tours the entire wall organically.
 * 5. Detecting negligible camera movement (stalls/boundary clamping) so Stroll escapes to a fresh
 *    unvisited sector immediately.
 */

export const DEFAULT_STROLL_SECTOR_SIZE = 1200;
export const DEFAULT_STROLL_COOLDOWN_SIZE = 10;

function parseSectorKeyCoords(sectorKey) {
  if (typeof sectorKey !== "string") return null;
  const m = /^c_(-?\d+)_(-?\d+)$/.exec(sectorKey.trim());
  if (!m) return null;
  const ax = Number(m[1]);
  const ay = Number(m[2]);
  if (!Number.isFinite(ax) || !Number.isFinite(ay)) return null;
  return [ax, ay];
}

export function resolveSectorKeyForWorldPoint(x, y, sectorSize = DEFAULT_STROLL_SECTOR_SIZE) {
  const safeSize = Number.isFinite(Number(sectorSize)) && Number(sectorSize) > 0
    ? Number(sectorSize)
    : DEFAULT_STROLL_SECTOR_SIZE;
  const ax = Math.floor((Number(x) || 0) / safeSize);
  const ay = Math.floor((Number(y) || 0) / safeSize);
  return `c_${ax}_${ay}`;
}

function resolveLogicalSectorKeyFromStroke(stroke, sectorSize) {
  if (stroke && typeof stroke.chunkId === "string") {
    const parsed = parseSectorKeyCoords(stroke.chunkId);
    if (parsed) return `c_${parsed[0]}_${parsed[1]}`;
  }
  const px0 = Array.isArray(stroke?.pointsX) && stroke.pointsX.length > 0 ? Number(stroke.pointsX[0]) : NaN;
  const py0 = Array.isArray(stroke?.pointsY) && stroke.pointsY.length > 0 ? Number(stroke.pointsY[0]) : NaN;
  if (Number.isFinite(px0) && Number.isFinite(py0)) {
    return resolveSectorKeyForWorldPoint(px0, py0, sectorSize);
  }
  const cx = ((Number(stroke?.minX) || 0) + (Number(stroke?.maxX) || 0)) * 0.5;
  const cy = ((Number(stroke?.minY) || 0) + (Number(stroke?.maxY) || 0)) * 0.5;
  return resolveSectorKeyForWorldPoint(cx, cy, sectorSize);
}

/**
 * Builds normalized stroll stops from currently loaded strokes (`activeStrokes`) plus optional
 * full-wall `seedIndex` sectors/chunks.
 *
 * Notice: no destructured `{}` parameter object so `scripts/health-check.mjs` bare-call parser stays happy.
 */
export function buildGalleryStrollStopPool(opts) {
  const o = opts || {};
  const strokes = Array.isArray(o.strokes) ? o.strokes : [];
  const seedIndex = o.useSeedIndex !== false ? (o.seedIndex || null) : null;
  const sectorSize = Number.isFinite(Number(o.sectorSize)) && Number(o.sectorSize) > 0
    ? Number(o.sectorSize)
    : DEFAULT_STROLL_SECTOR_SIZE;

  const stopsByKey = new Map();

  // 1. Seed full-wall candidates from `seedIndex.sectors` enriched with exact chunk bboxes when available
  if (seedIndex && Array.isArray(seedIndex.sectors) && seedIndex.sectors.length > 0) {
    const chunkBoundsById = new Map();
    if (Array.isArray(seedIndex.chunks)) {
      for (let i = 0; i < seedIndex.chunks.length; i++) {
        const ch = seedIndex.chunks[i];
        if (!ch || !ch.id || !Array.isArray(ch.b) || ch.b.length < 4) continue;
        chunkBoundsById.set(String(ch.id), ch.b);
      }
    }

    for (let i = 0; i < seedIndex.sectors.length; i++) {
      const sec = seedIndex.sectors[i];
      if (!sec || !sec.id || Number(sec.n || 0) <= 0) continue;
      const parsed = parseSectorKeyCoords(sec.id);
      if (!parsed) continue;
      const key = `c_${parsed[0]}_${parsed[1]}`;
      const bbox = chunkBoundsById.get(key);
      let minX;
      let minY;
      let maxX;
      let maxY;
      if (bbox) {
        minX = Number(bbox[0]);
        minY = Number(bbox[1]);
        maxX = Number(bbox[2]);
        maxY = Number(bbox[3]);
      } else {
        minX = parsed[0] * sectorSize + sectorSize * 0.15;
        minY = parsed[1] * sectorSize + sectorSize * 0.15;
        maxX = (parsed[0] + 1) * sectorSize - sectorSize * 0.15;
        maxY = (parsed[1] + 1) * sectorSize - sectorSize * 0.15;
      }
      if (![minX, minY, maxX, maxY].every(Number.isFinite)) continue;
      stopsByKey.set(key, {
        key,
        sectorKey: key,
        cx: (minX + maxX) * 0.5,
        cy: (minY + maxY) * 0.5,
        minX,
        minY,
        maxX,
        maxY,
        count: Math.max(1, Number(sec.n || 1)),
        artistCount: Math.max(1, Number(sec.a || 1)),
        source: "seed"
      });
    }
  }

  // 2. Group loaded/live strokes into sector-aware clusters so newly painted strokes & private studios are covered too
  if (strokes.length > 0) {
    const liveClusters = [];
    for (let i = 0; i < strokes.length; i++) {
      const s = strokes[i];
      if (!s) continue;
      const sMinX = Number(s.minX) || 0;
      const sMaxX = Number(s.maxX) || 0;
      const sMinY = Number(s.minY) || 0;
      const sMaxY = Number(s.maxY) || 0;
      const cx = (sMinX + sMaxX) * 0.5;
      const cy = (sMinY + sMaxY) * 0.5;
      if (!Number.isFinite(cx) || !Number.isFinite(cy)) continue;
      const sectorKey = resolveLogicalSectorKeyFromStroke(s, sectorSize);

      let found = null;
      for (let j = 0; j < liveClusters.length; j++) {
        const cl = liveClusters[j];
        if (cl.sectorKey === sectorKey && Math.hypot(cl.cx - cx, cl.cy - cy) <= 420) {
          found = cl;
          break;
        }
      }
      if (found) {
        found.count += 1;
        found.minX = Math.min(found.minX, sMinX);
        found.maxX = Math.max(found.maxX, sMaxX);
        found.minY = Math.min(found.minY, sMinY);
        found.maxY = Math.max(found.maxY, sMaxY);
        found.cx = (found.minX + found.maxX) * 0.5;
        found.cy = (found.minY + found.maxY) * 0.5;
        if (s.userId) found.artists.add(String(s.userId));
        found.artistCount = Math.max(1, found.artists.size);
      } else {
        const artists = new Set();
        if (s.userId) artists.add(String(s.userId));
        liveClusters.push({
          key: `${sectorKey}#${liveClusters.length}`,
          sectorKey,
          cx,
          cy,
          minX: sMinX,
          minY: sMinY,
          maxX: sMaxX,
          maxY: sMaxY,
          count: 1,
          artists,
          artistCount: Math.max(1, artists.size),
          source: "live"
        });
      }
    }

    // For sectors that only live in activeStrokes (private studios, local strokes, or fresh post-snapshot sectors),
    // or to refine a currently loaded seed sector to its densest local cluster:
    const bestLiveBySector = new Map();
    for (let i = 0; i < liveClusters.length; i++) {
      const cl = liveClusters[i];
      const prev = bestLiveBySector.get(cl.sectorKey);
      if (!prev || cl.count > prev.count) {
        bestLiveBySector.set(cl.sectorKey, cl);
      }
    }

    if (stopsByKey.size === 0) {
      // No seedIndex (Private Studio or Local Mode): keep multiple distinct clusters if the whole wall is tiny,
      // otherwise coalesce cleanly while preserving distinct sub-clusters inside a small studio.
      const rich = liveClusters.filter((c) => c.count >= 2);
      const chosen = rich.length >= 2 ? rich : liveClusters;
      for (let i = 0; i < chosen.length; i++) {
        const cl = chosen[i];
        stopsByKey.set(cl.key, {
          key: cl.key,
          sectorKey: cl.sectorKey,
          cx: cl.cx,
          cy: cl.cy,
          minX: cl.minX,
          minY: cl.minY,
          maxX: cl.maxX,
          maxY: cl.maxY,
          count: cl.count,
          artistCount: cl.artistCount,
          source: cl.source
        });
      }
    } else {
      for (const [sectorKey, cl] of bestLiveBySector.entries()) {
        const existing = stopsByKey.get(sectorKey);
        if (!existing) {
          stopsByKey.set(sectorKey, {
            key: sectorKey,
            sectorKey,
            cx: cl.cx,
            cy: cl.cy,
            minX: cl.minX,
            minY: cl.minY,
            maxX: cl.maxX,
            maxY: cl.maxY,
            count: cl.count,
            artistCount: cl.artistCount,
            source: "live"
          });
        } else if (cl.count >= 2) {
          // Refine center/bounds to the loaded cluster so the camera frames real strokes nicely
          existing.cx = cl.cx;
          existing.cy = cl.cy;
          existing.minX = cl.minX;
          existing.minY = cl.minY;
          existing.maxX = cl.maxX;
          existing.maxY = cl.maxY;
          existing.count = Math.max(existing.count, cl.count);
          existing.artistCount = Math.max(existing.artistCount, cl.artistCount);
        }
      }
    }
  }

  return Array.from(stopsByKey.values());
}

export function pushVisitedSectorCooldown(visitedQueue, sectorKey, cooldownSize = DEFAULT_STROLL_COOLDOWN_SIZE) {
  const maxLen = Math.max(1, Math.round(Number(cooldownSize) || DEFAULT_STROLL_COOLDOWN_SIZE));
  const list = Array.isArray(visitedQueue) ? visitedQueue.filter(Boolean) : [];
  if (!sectorKey) return list.slice(-maxLen);
  const filtered = list.filter((k) => k !== sectorKey);
  filtered.push(sectorKey);
  return filtered.slice(-maxLen);
}

function pickWeightedStop(pool, randomFn) {
  if (!pool || pool.length === 0) return null;
  if (pool.length === 1) return pool[0];
  const r = typeof randomFn === "function" ? randomFn : Math.random;

  // Mix ~70% density/artist-weighted selection with ~30% uniform exploratory hop across the full wall
  if (r() < 0.30) {
    const idx = Math.min(pool.length - 1, Math.floor(r() * pool.length));
    return pool[idx];
  }

  let totalWeight = 0;
  const weights = new Array(pool.length);
  for (let i = 0; i < pool.length; i++) {
    const item = pool[i];
    const strokeScore = Math.sqrt(Math.max(1, Number(item.count || 1)));
    const artistBonus = 1 + 0.35 * Math.max(0, Number(item.artistCount || 1) - 1);
    const w = strokeScore * artistBonus;
    weights[i] = w;
    totalWeight += w;
  }
  if (!(totalWeight > 0)) {
    return pool[Math.floor(r() * pool.length)];
  }
  let roll = r() * totalWeight;
  for (let i = 0; i < pool.length; i++) {
    roll -= weights[i];
    if (roll <= 0) return pool[i];
  }
  return pool[pool.length - 1];
}

/**
 * Selects the next Gallery Stroll stop and updates the rolling visited-sector cooldown list.
 */
export function selectNextGalleryStrollStop(opts) {
  const o = opts || {};
  const stops = Array.isArray(o.stops) ? o.stops : [];
  if (!stops.length) {
    return { target: null, nextVisited: Array.isArray(o.visitedSectors) ? o.visitedSectors.slice() : [], minHopWorld: 0 };
  }

  const sectorSize = Number.isFinite(Number(o.sectorSize)) && Number(o.sectorSize) > 0
    ? Number(o.sectorSize)
    : DEFAULT_STROLL_SECTOR_SIZE;
  const cooldownSize = Math.max(4, Math.min(20, Math.round(Number(o.cooldownSize) || DEFAULT_STROLL_COOLDOWN_SIZE)));
  const currentX = Number(o.currentX) || 0;
  const currentY = Number(o.currentY) || 0;
  const currentZoom = Math.max(0.15, Number(o.zoom) || 1);
  const viewW = Math.max(320, Number(o.viewW) || 1280);
  const viewportWorldW = viewW / currentZoom;

  // Require at least ~1.6x viewport width (within 1.5–2x viewport width) OR at least 1.25 sectors,
  // capped sensibly on tiny walls via the fallback ladder below.
  const minHopWorld = Math.max(viewportWorldW * 1.6, sectorSize * 1.25);
  const currentSectorKey = resolveSectorKeyForWorldPoint(currentX, currentY, sectorSize);

  let visitedList = Array.isArray(o.visitedSectors) ? o.visitedSectors.filter(Boolean) : [];
  if (!visitedList.includes(currentSectorKey)) {
    visitedList = pushVisitedSectorCooldown(visitedList, currentSectorKey, cooldownSize);
  } else {
    visitedList = visitedList.slice(-cooldownSize);
  }
  const cooldownSet = new Set(visitedList);

  const withDist = stops.map((s) => ({
    stop: s,
    dist: Math.hypot((Number(s.cx) || 0) - currentX, (Number(s.cy) || 0) - currentY)
  }));

  // 1. Ideal: not on cooldown AND >= minHopWorld away
  let pool = withDist
    .filter((item) => !cooldownSet.has(item.stop.sectorKey) && item.stop.key !== currentSectorKey && item.dist >= minHopWorld)
    .map((item) => item.stop);

  // 2. Fallback: not on cooldown AND >= 0.85 * viewportWorldW (or >= 420 world units)
  if (!pool.length) {
    const midHop = Math.max(420, viewportWorldW * 0.85);
    pool = withDist
      .filter((item) => !cooldownSet.has(item.stop.sectorKey) && item.dist >= midHop)
      .map((item) => item.stop);
  }

  // 3. Fallback: any sector/cluster not on cooldown outside immediate radius
  if (!pool.length) {
    pool = withDist
      .filter((item) => !cooldownSet.has(item.stop.sectorKey) && item.dist >= 180)
      .map((item) => item.stop);
  }

  // 4. Small-wall fallback: only if total distinct sectors are exhausted by cooldown,
  // trim the oldest half of cooldown (preserving the most recent stops + currentSectorKey!) rather than wiping all memory.
  if (!pool.length) {
    const recentKeepCount = visitedList.length <= 2
      ? visitedList.length
      : Math.max(1, Math.min(visitedList.length - 1, Math.floor(visitedList.length * 0.5), Math.floor(cooldownSize * 0.4)));
    const recentSet = new Set(visitedList.slice(-recentKeepCount));
    recentSet.add(currentSectorKey);
    pool = withDist
      .filter((item) => !recentSet.has(item.stop.sectorKey) && item.dist >= Math.min(minHopWorld, 420))
      .map((item) => item.stop);
  }

  // 5. Ultra-tiny wall fallback (1-2 sectors total): avoid current exact spot if another exists
  if (!pool.length) {
    pool = withDist
      .filter((item) => item.dist >= 180)
      .map((item) => item.stop);
  }
  if (!pool.length) {
    pool = stops;
  }

  const target = pickWeightedStop(pool, o.randomFn);
  const nextVisited = pushVisitedSectorCooldown(visitedList, target?.sectorKey || "", cooldownSize);

  return {
    target,
    nextVisited,
    minHopWorld
  };
}

/**
 * Tracks consecutive glide frames and flags a stall if camera displacement stays negligible
 * while still meaningfully short of the intended Stroll target.
 */
export function createStrollStallMonitor(opts) {
  const o = opts || {};
  const minMoveWorld = Number.isFinite(Number(o.minMoveWorld)) ? Number(o.minMoveWorld) : 0.75;
  const minZoomDelta = Number.isFinite(Number(o.minZoomDelta)) ? Number(o.minZoomDelta) : 0.0015;
  const graceMs = Number.isFinite(Number(o.graceMs)) ? Number(o.graceMs) : 140;
  const maxStallFrames = Math.max(3, Math.round(Number(o.maxStallFrames) || 6));

  let prevX = Number(o.startX) || 0;
  let prevY = Number(o.startY) || 0;
  let prevZ = Number(o.startZoom) || 1;
  const targetX = Number(o.targetX) || 0;
  let targetY = Number(o.targetY) || 0;
  let stallFrames = 0;

  return {
    sample(curX, curY, curZ, elapsedMs, progressT) {
      const movedWorld = Math.hypot((Number(curX) || 0) - prevX, (Number(curY) || 0) - prevY);
      const zoomChanged = Math.abs((Number(curZ) || 1) - prevZ);
      prevX = Number(curX) || 0;
      prevY = Number(curY) || 0;
      prevZ = Number(curZ) || 1;

      const remainingWorld = Math.hypot(targetX - prevX, targetY - prevY);
      if (elapsedMs < graceMs || progressT >= 0.94 || remainingWorld < 28) {
        stallFrames = 0;
        return false;
      }
      if (movedWorld < minMoveWorld && zoomChanged < minZoomDelta) {
        stallFrames += 1;
      } else {
        stallFrames = 0;
      }
      return stallFrames >= maxStallFrames;
    }
  };
}
