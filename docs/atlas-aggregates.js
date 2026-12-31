/**
 * Pure Wall Atlas logical-sector aggregation and chunk-hydration reconciliation.
 *
 * Spatial archive download chunks (`c_<sx>_<sy>`, `m_<mx>_<my>`, `m_global`) partition
 * strokes by bounding-box midpoint/span for fast viewport downloading. Wall Atlas
 * aggregates, however, belong to each stroke's original logical sector (`stroke.chunkId`,
 * derived from the stroke's starting point). This module decouples Atlas sector counts,
 * distinct artist counts, and sorting from spatial chunk boundaries so progressive chunk
 * hydration in any order never perturbs Atlas totals, while verified post-snapshot live
 * additions and deletions are layered on top exactly once.
 */

export const DEFAULT_WALL_SECTOR_SIZE = 1200;

export function parseLogicalSectorCoords(chunkId) {
  if (typeof chunkId !== "string") return null;
  const match = /^c_(-?\d+)_(-?\d+)$/.exec(chunkId.trim());
  if (!match) return null;
  const ax = Number(match[1]);
  const ay = Number(match[2]);
  if (!Number.isFinite(ax) || !Number.isFinite(ay)) return null;
  return [ax, ay];
}

export function strokeTimestampMsValue(stroke) {
  if (Number.isFinite(Number(stroke?.createdAtMs)) && Number(stroke.createdAtMs) > 0) {
    return Number(stroke.createdAtMs);
  }
  const ts = stroke?.createdAt;
  if (!ts) return Number.MAX_SAFE_INTEGER;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  if (typeof ts.seconds === "number") return ts.seconds * 1000 + Math.floor((ts.nanoseconds || 0) / 1e6);
  if (typeof ts === "number") return ts;
  const parsed = Date.parse(String(ts));
  return Number.isFinite(parsed) ? parsed : 0;
}

export function resolveStrokeLogicalSectorId(stroke, sectorSize = DEFAULT_WALL_SECTOR_SIZE) {
  if (!stroke || typeof stroke !== "object") return "c_0_0";
  const parsed = parseLogicalSectorCoords(stroke.chunkId);
  if (parsed) {
    return `c_${parsed[0]}_${parsed[1]}`;
  }
  const px0 = Array.isArray(stroke.pointsX) && stroke.pointsX.length > 0 ? Number(stroke.pointsX[0]) : NaN;
  const py0 = Array.isArray(stroke.pointsY) && stroke.pointsY.length > 0 ? Number(stroke.pointsY[0]) : NaN;
  if (Number.isFinite(px0) && Number.isFinite(py0)) {
    return `c_${Math.floor(px0 / sectorSize)}_${Math.floor(py0 / sectorSize)}`;
  }
  const minX = Number(stroke.minX);
  const maxX = Number(stroke.maxX);
  const minY = Number(stroke.minY);
  const maxY = Number(stroke.maxY);
  if (Number.isFinite(minX) && Number.isFinite(maxX) && Number.isFinite(minY) && Number.isFinite(maxY)) {
    const mx = (minX + maxX) * 0.5;
    const my = (minY + maxY) * 0.5;
    return `c_${Math.floor(mx / sectorSize)}_${Math.floor(my / sectorSize)}`;
  }
  return "c_0_0";
}

export function isSnapshotSeedStroke(stroke, seedIndex) {
  if (!stroke || !seedIndex) return false;
  if (typeof stroke._seedChunkKey === "string" && stroke._seedChunkKey) {
    return true;
  }
  if (typeof stroke.seedChunkKey === "string" && stroke.seedChunkKey) {
    return true;
  }
  const indexLatestMs = Number(seedIndex.latestCreatedAtMs || 0);
  if (indexLatestMs <= 0) return false;
  const ms = strokeTimestampMsValue(stroke);
  if (!Number.isFinite(ms) || ms <= 0 || ms >= Number.MAX_SAFE_INTEGER) {
    return false;
  }
  if (ms < indexLatestMs) return true;
  if (ms > indexLatestMs) return false;
  const latestId = String(seedIndex.latestStrokeId || "");
  if (!latestId) return true;
  const sid = String(stroke.id || "");
  return Boolean(sid) && sid <= latestId;
}

export function createDeletedSnapshotStrokeRecord(
  stroke,
  seedChunkKey = "",
  seedIndex = null,
  sectorSize = DEFAULT_WALL_SECTOR_SIZE
) {
  if (!stroke || !stroke.id) return null;
  const resolvedSeedChunk = String(seedChunkKey || stroke._seedChunkKey || stroke.seedChunkKey || "");
  const ms = strokeTimestampMsValue(stroke);
  return {
    id: String(stroke.id),
    chunkId: resolveStrokeLogicalSectorId(stroke, sectorSize),
    seedChunkKey: resolvedSeedChunk,
    userId: String(stroke.userId || ""),
    createdAtMs: Number.isFinite(ms) && ms > 0 && ms < Number.MAX_SAFE_INTEGER ? ms : 0,
    seedGeneratedAt: String(seedIndex?.generatedAt || stroke.seedGeneratedAt || "")
  };
}

export function compareAtlasSectors(a, b) {
  return (b.count - a.count) || (a.ax - b.ax) || (a.ay - b.ay);
}

/**
 * Generates compact logical sector summaries from the canonical snapshot stroke list
 * without relying on spatial download chunk assignment (`classifyStrokeSpatialChunk`).
 */
export function buildLogicalSectorSummaries(strokes, sectorSize = DEFAULT_WALL_SECTOR_SIZE) {
  const allArtists = new Set();
  const byLogicalId = new Map();

  for (const raw of strokes || []) {
    if (!raw || !raw.id) continue;
    const lid = resolveStrokeLogicalSectorId(raw, sectorSize);
    const uid = String(raw.userId || "");
    if (uid) allArtists.add(uid);

    let sec = byLogicalId.get(lid);
    if (!sec) {
      const parsed = parseLogicalSectorCoords(lid) || [0, 0];
      sec = {
        id: lid,
        ax: parsed[0],
        ay: parsed[1],
        n: 0,
        artistCounts: new Map(),
        t: 0
      };
      byLogicalId.set(lid, sec);
    }
    sec.n += 1;
    if (uid) {
      sec.artistCounts.set(uid, (sec.artistCounts.get(uid) || 0) + 1);
    }
    const ts = strokeTimestampMsValue(raw);
    if (Number.isFinite(ts) && ts > 0 && ts < Number.MAX_SAFE_INTEGER && ts > sec.t) {
      sec.t = ts;
    }
  }

  const artists = Array.from(allArtists).sort();
  const artistIndexById = new Map();
  for (let i = 0; i < artists.length; i++) {
    artistIndexById.set(artists[i], i);
  }

  const sortedSectors = Array.from(byLogicalId.values()).sort(
    (a, b) => (b.n - a.n) || (a.ax - b.ax) || (a.ay - b.ay)
  );
  const sectors = sortedSectors.map((sec) => {
    const pairs = [];
    for (const [uid, cnt] of sec.artistCounts.entries()) {
      const idx = artistIndexById.get(uid);
      if (idx !== undefined && cnt > 0) pairs.push([idx, cnt]);
    }
    pairs.sort((p1, p2) => p1[0] - p2[0]);
    const ac = [];
    for (let i = 0; i < pairs.length; i++) {
      ac.push(pairs[i][0], pairs[i][1]);
    }
    return {
      id: sec.id,
      n: sec.n,
      a: sec.artistCounts.size,
      ac,
      t: sec.t
    };
  });

  return { artists, sectors };
}

function getOrCreateAtlasSectorRecord(byChunkId, key) {
  let rec = byChunkId.get(key);
  if (!rec) {
    const parsed = parseLogicalSectorCoords(key) || [0, 0];
    rec = {
      chunkId: key,
      ax: parsed[0],
      ay: parsed[1],
      count: 0,
      artists: new Set(),
      artistCounts: new Map(),
      hasExactArtistMap: true,
      artistCount: 0,
      lastCreatedAtMs: 0,
      _fromSeedIndex: false
    };
    byChunkId.set(key, rec);
  }
  return rec;
}

function applyLiveStrokeToAtlasBucket(acc, s) {
  if (!s) return false;
  const sid = String(s.id || "");
  if (sid) {
    if (acc.excludedIds.has(sid) || acc.seenLiveIds.has(sid)) {
      return false;
    }
  }
  if (acc.useLogicalSeedSectors && isSnapshotSeedStroke(s, acc.seedIndex)) {
    return false;
  }
  if (sid) {
    acc.seenLiveIds.add(sid);
  }
  const key = resolveStrokeLogicalSectorId(s, acc.sectorSize);
  const prevSize = acc.byChunkId.size;
  const rec = getOrCreateAtlasSectorRecord(acc.byChunkId, key);
  const prevCount = rec.count;
  rec.count += 1;
  const uid = String(s.userId || "");
  if (uid) {
    if (rec.hasExactArtistMap) {
      rec.artistCounts.set(uid, (rec.artistCounts.get(uid) || 0) + 1);
      rec.artists.add(uid);
      rec.artistCount = rec.artistCounts.size;
    } else if (!rec.artists.has(uid)) {
      rec.artists.add(uid);
      rec.artistCount += 1;
    }
  }
  const ts = strokeTimestampMsValue(s);
  if (Number.isFinite(ts) && ts > 0 && ts < Number.MAX_SAFE_INTEGER && ts > rec.lastCreatedAtMs) {
    rec.lastCreatedAtMs = ts;
  }
  return acc.byChunkId.size !== prevSize || prevCount === 0 || true;
}

/**
 * Computes Wall Atlas sector aggregates cleanly across partial or complete chunk hydration.
 * `opts` keys:
 *  - strokes: Array of currently loaded strokes (typically `activeStrokes()`)
 *  - seedIndex: Parsed `seed-index.json` object (with `sectors` + optional `artists`)
 *  - deletedSnapshotStrokes: Map or Iterable of verified deleted snapshot stroke descriptors
 *  - deletedStrokeIds: Set or Iterable of deleted stroke IDs
 *  - useSeedIndex: Boolean (false in Private Studios)
 *  - sectorSize: Numeric sector size (default 1200)
 */
export function aggregateAtlasSectors(opts) {
  const o = opts || {};
  const strokes = Array.isArray(o.strokes) ? o.strokes : [];
  const seedIndex = o.seedIndex || null;
  const sectorSize = Number.isFinite(Number(o.sectorSize)) && Number(o.sectorSize) > 0
    ? Number(o.sectorSize)
    : DEFAULT_WALL_SECTOR_SIZE;
  const useLogicalSeedSectors = Boolean(
    o.useSeedIndex !== false &&
    seedIndex &&
    Array.isArray(seedIndex.sectors)
  );

  const byChunkId = new Map();
  const excludedIds = new Set();
  if (o.deletedStrokeIds) {
    for (const id of o.deletedStrokeIds) {
      if (id) excludedIds.add(String(id));
    }
  }

  if (useLogicalSeedSectors) {
    const artistsTable = Array.isArray(seedIndex.artists) ? seedIndex.artists : [];
    for (const sec of seedIndex.sectors) {
      if (!sec || !sec.id) continue;
      const parsed = parseLogicalSectorCoords(sec.id);
      const ax = parsed ? parsed[0] : 0;
      const ay = parsed ? parsed[1] : 0;
      const key = parsed ? `c_${ax}_${ay}` : String(sec.id);
      const artistCounts = new Map();
      const artists = new Set();
      const hasExactArtistMap = Array.isArray(sec.ac);
      if (hasExactArtistMap) {
        for (let i = 0; i + 1 < sec.ac.length; i += 2) {
          const uid = artistsTable[sec.ac[i]];
          const cnt = Number(sec.ac[i + 1] || 0);
          if (uid && cnt > 0) {
            artistCounts.set(uid, cnt);
            artists.add(uid);
          }
        }
      }
      byChunkId.set(key, {
        chunkId: key,
        ax,
        ay,
        count: Math.max(0, Number(sec.n || 0)),
        artists,
        artistCounts,
        hasExactArtistMap,
        artistCount: hasExactArtistMap ? artistCounts.size : Math.max(0, Number(sec.a || 0)),
        lastCreatedAtMs: Number(sec.t || 0),
        _fromSeedIndex: true
      });
    }

    // Apply verified snapshot deletions at most once per unique snapshot stroke ID
    if (o.deletedSnapshotStrokes) {
      const iterable = o.deletedSnapshotStrokes instanceof Map
        ? o.deletedSnapshotStrokes.values()
        : o.deletedSnapshotStrokes;
      const appliedDeleted = new Set();
      for (const del of iterable) {
        const delId = String(del?.id || "");
        if (!delId || appliedDeleted.has(delId)) continue;
        if (!isSnapshotSeedStroke(del, seedIndex)) continue;
        appliedDeleted.add(delId);
        excludedIds.add(delId);

        const key = resolveStrokeLogicalSectorId(del, sectorSize);
        const rec = byChunkId.get(key);
        if (!rec || rec.count <= 0) continue;
        rec.count = Math.max(0, rec.count - 1);
        const uid = String(del.userId || "");
        if (uid) {
          if (rec.hasExactArtistMap) {
            const nextCnt = (rec.artistCounts.get(uid) || 0) - 1;
            if (nextCnt > 0) {
              rec.artistCounts.set(uid, nextCnt);
            } else {
              rec.artistCounts.delete(uid);
              rec.artists.delete(uid);
            }
            rec.artistCount = rec.artistCounts.size;
          } else if (rec.count === 0) {
            rec.artistCount = 0;
          }
        }
      }
    }
  }

  const acc = {
    byChunkId,
    excludedIds,
    seenLiveIds: new Set(),
    useLogicalSeedSectors,
    seedIndex,
    sectorSize
  };

  for (let i = 0; i < strokes.length; i++) {
    applyLiveStrokeToAtlasBucket(acc, strokes[i]);
  }

  const sectors = [];
  for (const rec of byChunkId.values()) {
    if (rec.count > 0) {
      sectors.push(rec);
    }
  }
  sectors.sort(compareAtlasSectors);

  return {
    byChunkId,
    sectors,
    excludedIds: acc.excludedIds,
    seenLiveIds: acc.seenLiveIds,
    useLogicalSeedSectors,
    sectorSize
  };
}

/**
 * Applies newly appended tail strokes to an existing aggregate state using the exact same
 * snapshot-exclusion and deduplication rules as `aggregateAtlasSectors`.
 */
export function appendTailStrokesToAtlasAggregate(agg, strokes, startIndex, seedIndex) {
  if (!agg || !Array.isArray(strokes) || startIndex >= strokes.length) return agg;
  const acc = {
    byChunkId: agg.byChunkId,
    excludedIds: agg.excludedIds,
    seenLiveIds: agg.seenLiveIds,
    useLogicalSeedSectors: agg.useLogicalSeedSectors,
    seedIndex,
    sectorSize: agg.sectorSize
  };
  let anyApplied = false;
  for (let i = startIndex; i < strokes.length; i++) {
    if (applyLiveStrokeToAtlasBucket(acc, strokes[i])) {
      anyApplied = true;
    }
  }
  if (!anyApplied) return agg;
  const sectors = [];
  for (const rec of acc.byChunkId.values()) {
    if (rec.count > 0) sectors.push(rec);
  }
  sectors.sort(compareAtlasSectors);
  return {
    byChunkId: acc.byChunkId,
    sectors,
    excludedIds: acc.excludedIds,
    seenLiveIds: acc.seenLiveIds,
    useLogicalSeedSectors: acc.useLogicalSeedSectors,
    sectorSize: acc.sectorSize
  };
}
