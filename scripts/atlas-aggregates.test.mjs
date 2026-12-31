import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

import {
  aggregateAtlasSectors,
  appendTailStrokesToAtlasAggregate,
  createDeletedSnapshotStrokeRecord,
  isSnapshotSeedStroke
} from "../docs/atlas-aggregates.js";
import { buildChunkedWallSeed } from "./capture-wall-snapshot.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const REPO_ROOT = path.resolve(__dirname, "..");
const ARCHIVE_DIR = path.join(REPO_ROOT, "docs", "archive");
const SEED_INDEX_PATH = path.join(ARCHIVE_DIR, "seed-index.json");
const CHUNKS_DIR = path.join(ARCHIVE_DIR, "chunks");

function sectorSnapshotSignature(agg) {
  return agg.sectors.map((s) => `${s.chunkId}:${s.count}:${s.artistCount}`);
}

function loadChunkStrokes(chunkEntry) {
  const raw = JSON.parse(fs.readFileSync(path.join(CHUNKS_DIR, chunkEntry.f), "utf8"));
  return (raw.strokes || []).map((s) => ({ ...s, _seedChunkKey: chunkEntry.id }));
}

function seededShuffle(arr, seed) {
  const out = arr.slice();
  let x = seed >>> 0;
  for (let i = out.length - 1; i > 0; i--) {
    x = (Math.imul(x, 1664525) + 1013904223) >>> 0;
    const j = x % (i + 1);
    const tmp = out[i];
    out[i] = out[j];
    out[j] = tmp;
  }
  return out;
}

test("Real archive seed-index includes all 19,283 strokes across macro chunks and fixes (-1,2) and (-1,3)", () => {
  const seedIndex = JSON.parse(fs.readFileSync(SEED_INDEX_PATH, "utf8"));
  assert.equal(seedIndex.version, 1);
  assert.ok(Array.isArray(seedIndex.sectors), "seed-index.json must contain logical sectors array");

  const coldAgg = aggregateAtlasSectors({
    strokes: [],
    seedIndex,
    useSeedIndex: true
  });

  const totalColdStrokes = coldAgg.sectors.reduce((sum, s) => sum + s.count, 0);
  assert.equal(totalColdStrokes, seedIndex.strokeCount, "Cold Atlas stroke sum must match full snapshot including 189 macro-chunk strokes");
  assert.equal(coldAgg.sectors.length, seedIndex.sectorCount);

  const sMinus1_2 = coldAgg.byChunkId.get("c_-1_2");
  const sMinus1_3 = coldAgg.byChunkId.get("c_-1_3");
  assert.equal(sMinus1_2?.count, 9);
  assert.equal(sMinus1_2?.artistCount, 1);
  assert.equal(sMinus1_3?.count, 5);
  assert.equal(sMinus1_3?.artistCount, 1);

  // Full ground truth without seedIndex (raw stroke scan across all 1,144 chunks)
  const allStrokes = [];
  for (const c of seedIndex.chunks) {
    allStrokes.push(...loadChunkStrokes(c));
  }
  const rawAgg = aggregateAtlasSectors({
    strokes: allStrokes,
    seedIndex: null,
    useSeedIndex: false
  });

  assert.deepEqual(
    sectorSnapshotSignature(coldAgg),
    sectorSnapshotSignature(rawAgg),
    "Cold Atlas sectors, counts, distinct artists, and sort order must match full wall ground truth"
  );
});

test("Real archive Atlas stays invariant across the (-1,2)->(-1,3) repro and arbitrary chunk load orders", () => {
  const seedIndex = JSON.parse(fs.readFileSync(SEED_INDEX_PATH, "utf8"));
  const chunkById = new Map(seedIndex.chunks.map((c) => [c.id, c]));

  const coldAgg = aggregateAtlasSectors({ strokes: [], seedIndex, useSeedIndex: true });
  const baselineSig = sectorSnapshotSignature(coldAgg);

  // Exact repro sequence from bug report + neighbors + macro chunks
  const reproChunks = ["c_-1_2", "c_-1_3", "c_0_2", "c_0_3", "m_-1_0", "m_0_0"];
  let loaded = [];
  for (const cid of reproChunks) {
    const entry = chunkById.get(cid);
    assert.ok(entry, `Missing chunk ${cid}`);
    loaded = loaded.concat(loadChunkStrokes(entry));
    const partialAgg = aggregateAtlasSectors({ strokes: loaded, seedIndex, useSeedIndex: true });
    assert.equal(partialAgg.byChunkId.get("c_-1_2")?.count, 9, `(-1,2) drifted after loading ${cid}`);
    assert.equal(partialAgg.byChunkId.get("c_-1_3")?.count, 5, `(-1,3) drifted after loading ${cid}`);
    assert.deepEqual(
      sectorSnapshotSignature(partialAgg),
      baselineSig,
      `Atlas sector counts/artists/sorting drifted after loading ${cid}`
    );
  }

  // Test multiple randomized and adversarial chunk hydration orders (macro-first, reverse, shuffled)
  const macroFirst = [
    ...seedIndex.chunks.filter((c) => c.k !== "s"),
    ...seedIndex.chunks.filter((c) => c.k === "s")
  ];
  const orderings = [
    macroFirst,
    seedIndex.chunks.slice().reverse(),
    seededShuffle(seedIndex.chunks, 42),
    seededShuffle(seedIndex.chunks, 1337)
  ];

  for (const orderedChunks of orderings) {
    const incremental = [];
    // Checkpoints at partial hydration milestones (1, 10, 100, 500, all)
    const milestones = new Set([1, 10, 100, 500, orderedChunks.length]);
    for (let i = 0; i < orderedChunks.length; i++) {
      incremental.push(...loadChunkStrokes(orderedChunks[i]));
      if (milestones.has(i + 1)) {
        const agg = aggregateAtlasSectors({ strokes: incremental, seedIndex, useSeedIndex: true });
        assert.deepEqual(
          sectorSnapshotSignature(agg),
          baselineSig,
          `Hydration milestone ${i + 1}/${orderedChunks.length} shifted Atlas counts/artists/sorting`
        );
      }
    }
  }
});

test("Verified live additions, overlap redelivery, and live deletions apply exact-once across chunk loads", () => {
  const baseMs = 1_700_000_000_000;
  // Construct strokes where bounding-box midpoint sits in neighbor sector to exercise spatial vs logical mismatch
  const makeStroke = (id, userId, startX, startY, endX, endY, msOffset) => {
    const sx = Math.floor(startX / 1200);
    const sy = Math.floor(startY / 1200);
    return {
      id,
      userId,
      authorName: userId,
      toolId: "graphite_2b",
      colorArgb: 0xff231f1c,
      strokeWidth: 4,
      opacity: 0.85,
      blendMode: "normal",
      seed: 1,
      chunkId: `c_${sx}_${sy}`,
      pointsX: [startX, endX],
      pointsY: [startY, endY],
      minX: Math.min(startX, endX),
      minY: Math.min(startY, endY),
      maxX: Math.max(startX, endX),
      maxY: Math.max(startY, endY),
      createdAtMs: baseMs + msOffset
    };
  };

  const snapStrokes = [
    // Logical sector (0,0) with bounding box reaching into (1,0) so spatial chunk becomes c_1_0
    makeStroke("s1", "alice", 1100, 100, 2100, 100, 100),
    makeStroke("s2", "alice", 100, 100, 200, 100, 200),
    // Logical sector (1,0) giant macro-chunk stroke spanning 3+ macro sectors (routes to m_global)
    makeStroke("s3", "bob", 1300, 100, 11500, 100, 300),
    // Logical sector (0,1) single stroke by carol
    makeStroke("s4", "carol", 100, 1300, 200, 1350, 400)
  ];

  const built = buildChunkedWallSeed(snapStrokes, "2026-12-31T00:00:00.000Z");
  const { seedIndex, chunkPayloads } = built;
  const chunkStrokesById = new Map();
  for (const cp of chunkPayloads) {
    const parsed = JSON.parse(cp.rawJson);
    chunkStrokesById.set(
      cp.id,
      parsed.strokes.map((s) => ({ ...s, _seedChunkKey: cp.id }))
    );
  }

  // Live strokes after snapshot
  const liveSameArtist = makeStroke("live_1", "alice", 150, 150, 200, 200, 1000);
  const liveNewArtist = makeStroke("live_2", "dave", 250, 250, 300, 300, 2000);
  // 5-second Firestore overlap redelivery of s1 WITHOUT _seedChunkKey
  const overlapS1 = { ...snapStrokes[0] };
  assert.equal(isSnapshotSeedStroke(overlapS1, seedIndex), true);

  // 1) Unloaded chunks + overlap stroke + duplicate live stroke ID -> exact once
  let agg = aggregateAtlasSectors({
    strokes: [overlapS1, liveSameArtist, liveSameArtist, liveNewArtist],
    seedIndex,
    useSeedIndex: true
  });
  assert.equal(agg.byChunkId.get("c_0_0")?.count, 4); // 2 snap + live_1 + live_2
  assert.equal(agg.byChunkId.get("c_0_0")?.artistCount, 2); // alice + dave
  assert.equal(agg.byChunkId.get("c_1_0")?.count, 1); // macro-chunk s3 present on cold load
  assert.equal(agg.byChunkId.get("c_0_1")?.count, 1);

  // Tail append path must preserve exact same counts and deduplication
  const liveThirdArtist = makeStroke("live_3", "erin", 320, 320, 360, 360, 3000);
  const combinedStrokes = [overlapS1, liveSameArtist, liveNewArtist, liveThirdArtist];
  const tailAgg = appendTailStrokesToAtlasAggregate(
    aggregateAtlasSectors({
      strokes: combinedStrokes.slice(0, 3),
      seedIndex,
      useSeedIndex: true
    }),
    combinedStrokes,
    3,
    seedIndex
  );
  assert.equal(tailAgg.byChunkId.get("c_0_0")?.count, 5);
  assert.equal(tailAgg.byChunkId.get("c_0_0")?.artistCount, 3); // alice, dave, erin
  // Appending snapshot overlap via tail must NOT inflate count
  const noInflateAgg = appendTailStrokesToAtlasAggregate(
    tailAgg,
    [...combinedStrokes, { ...snapStrokes[1] }],
    4,
    seedIndex
  );
  assert.equal(noInflateAgg.byChunkId.get("c_0_0")?.count, 5);

  // 2) Progressive loading of spatial chunks MUST preserve live additions exact-once
  const loadedWithChunks = [
    ...chunkStrokesById.get("c_0_0"),
    ...chunkStrokesById.get("c_1_0"),
    ...chunkStrokesById.get("m_global"),
    liveSameArtist,
    liveNewArtist
  ];
  agg = aggregateAtlasSectors({
    strokes: loadedWithChunks,
    seedIndex,
    useSeedIndex: true
  });
  assert.equal(agg.byChunkId.get("c_0_0")?.count, 4);
  assert.equal(agg.byChunkId.get("c_0_0")?.artistCount, 2);
  assert.equal(agg.byChunkId.get("c_1_0")?.count, 1);

  // 3) Verified live deletion of snapshot stroke s4 (carol's only stroke in c_0_1)
  // Simulate delete recorded when s4 chunk was fetched and skipped due to deletedCloudStrokeIds
  const delS4 = createDeletedSnapshotStrokeRecord(snapStrokes[3], "c_0_1", seedIndex);
  const deletedMap = new Map([[delS4.id, delS4]]);
  agg = aggregateAtlasSectors({
    strokes: [liveSameArtist, liveNewArtist],
    seedIndex,
    deletedSnapshotStrokes: deletedMap,
    deletedStrokeIds: new Set([delS4.id]),
    useSeedIndex: true
  });
  assert.equal(agg.byChunkId.has("c_0_1") && agg.byChunkId.get("c_0_1").count > 0, false, "Empty sector after deletion should drop out of sorted Atlas list");
  assert.equal(agg.sectors.some((s) => s.chunkId === "c_0_1"), false);

  // Even if s4 somehow slipped into loaded array, deletedStrokeIds prevents counting it again
  agg = aggregateAtlasSectors({
    strokes: [...loadedWithChunks, snapStrokes[3]],
    seedIndex,
    deletedSnapshotStrokes: deletedMap,
    deletedStrokeIds: new Set([delS4.id]),
    useSeedIndex: true
  });
  assert.equal(agg.sectors.some((s) => s.chunkId === "c_0_1"), false);

  // 4) Deleting one of alice's two snapshot strokes in c_0_0 keeps alice in distinct artist count
  const delS1 = createDeletedSnapshotStrokeRecord(snapStrokes[0], "c_1_0", seedIndex);
  deletedMap.set(delS1.id, delS1);
  agg = aggregateAtlasSectors({
    strokes: chunkStrokesById.get("c_0_0"), // c_1_0 not loaded, c_0_0 loaded; no live strokes
    seedIndex,
    deletedSnapshotStrokes: deletedMap,
    deletedStrokeIds: new Set([delS1.id, delS4.id]),
    useSeedIndex: true
  });
  assert.equal(agg.byChunkId.get("c_0_0")?.count, 1); // s2 remains
  assert.equal(agg.byChunkId.get("c_0_0")?.artistCount, 1); // alice still present via s2

  // 5) Private Studio mode ignores public seedIndex
  const studioAgg = aggregateAtlasSectors({
    strokes: [makeStroke("ps_1", "alice", 2400, 2400, 2500, 2500, 5000)],
    seedIndex,
    useSeedIndex: false
  });
  assert.equal(studioAgg.sectors.length, 1);
  assert.equal(studioAgg.sectors[0].chunkId, "c_2_2");
});
