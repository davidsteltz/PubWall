import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

import {
  buildGalleryStrollStopPool,
  createStrollStallMonitor,
  pushVisitedSectorCooldown,
  resolveSectorKeyForWorldPoint,
  selectNextGalleryStrollStop
} from "../docs/stroll-planner.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const REPO_ROOT = path.resolve(__dirname, "..");
const SEED_INDEX_PATH = path.join(REPO_ROOT, "docs", "archive", "seed-index.json");

function makeStroke(id, x, y, userId = "artist_1") {
  return {
    id,
    userId,
    chunkId: resolveSectorKeyForWorldPoint(x, y, 1200),
    minX: x - 40,
    maxX: x + 40,
    minY: y - 40,
    maxY: y + 40
  };
}

test("buildGalleryStrollStopPool includes full seedIndex wall instead of only locally loaded strokes", () => {
  const seedIndex = JSON.parse(fs.readFileSync(SEED_INDEX_PATH, "utf8"));
  const localClusterStrokes = [
    makeStroke("s1", 100, 120, "a"),
    makeStroke("s2", 140, 150, "a"),
    makeStroke("s3", 180, 190, "b")
  ];

  const pool = buildGalleryStrollStopPool({
    strokes: localClusterStrokes,
    seedIndex,
    useSeedIndex: true,
    sectorSize: 1200
  });

  const nonZeroSeedSectors = seedIndex.sectors.filter((s) => Number(s.n || 0) > 0);
  assert.ok(pool.length >= nonZeroSeedSectors.length, "Pool should include every non-empty seed sector");
  assert.ok(pool.length > 50, "Pool should span the full wall, not just the 1 loaded local cluster");
});

test("selectNextGalleryStrollStop enforces rolling 10-sector cooldown and >= 1.5x viewport min hop", () => {
  const stops = [];
  for (let gx = -5; gx <= 5; gx++) {
    for (let gy = -4; gy <= 4; gy++) {
      stops.push({
        key: `c_${gx}_${gy}`,
        sectorKey: `c_${gx}_${gy}`,
        cx: gx * 1200 + 600,
        cy: gy * 1200 + 600,
        minX: gx * 1200 + 200,
        minY: gy * 1200 + 200,
        maxX: gx * 1200 + 1000,
        maxY: gy * 1200 + 1000,
        count: (Math.abs(gx) + Math.abs(gy) === 0) ? 200 : 12,
        artistCount: (Math.abs(gx) + Math.abs(gy) === 0) ? 6 : 2
      });
    }
  }

  let visited = [];
  let curX = 600;
  let curY = 600;
  const viewW = 1280;
  const zoom = 1.0;
  const expectedMinHop = viewW * 1.5;

  const pickedKeys = [];
  for (let step = 0; step < 10; step++) {
    const res = selectNextGalleryStrollStop({
      stops,
      visitedSectors: visited,
      currentX: curX,
      currentY: curY,
      zoom,
      viewW,
      cooldownSize: 10
    });
    assert.ok(res.target, `Step ${step} must pick a target`);
    const dist = Math.hypot(res.target.cx - curX, res.target.cy - curY);
    assert.ok(dist >= expectedMinHop, `Step ${step} hop distance ${dist} should be >= ${expectedMinHop}`);
    assert.ok(!pickedKeys.includes(res.target.sectorKey), `Step ${step} should not revisit cooled-down sector ${res.target.sectorKey}`);
    pickedKeys.push(res.target.sectorKey);
    visited = res.nextVisited;
    curX = res.target.cx;
    curY = res.target.cy;
  }

  assert.equal(new Set(pickedKeys).size, 10, "10 consecutive hops should visit 10 distinct sectors");
  assert.ok(visited.length <= 10, "Cooldown list must stay bounded to cooldownSize");
});

test("Small walls trim only oldest cooldown entries instead of wiping all history", () => {
  const smallStops = [
    { key: "c_0_0", sectorKey: "c_0_0", cx: 600, cy: 600, minX: 400, minY: 400, maxX: 800, maxY: 800, count: 10, artistCount: 2 },
    { key: "c_2_0", sectorKey: "c_2_0", cx: 3000, cy: 600, minX: 2800, minY: 400, maxX: 3200, maxY: 800, count: 10, artistCount: 2 },
    { key: "c_4_0", sectorKey: "c_4_0", cx: 5400, cy: 600, minX: 5200, minY: 400, maxX: 5600, maxY: 800, count: 10, artistCount: 2 },
    { key: "c_6_0", sectorKey: "c_6_0", cx: 7800, cy: 600, minX: 7600, minY: 400, maxX: 8000, maxY: 800, count: 10, artistCount: 2 }
  ];

  // Camera sits at c_6_0, and all 4 sectors are already on cooldown with c_4_0 immediately before c_6_0
  const visited = ["c_0_0", "c_2_0", "c_4_0", "c_6_0"];
  const res = selectNextGalleryStrollStop({
    stops: smallStops,
    visitedSectors: visited,
    currentX: 7800,
    currentY: 600,
    zoom: 1,
    viewW: 1280,
    cooldownSize: 10
  });

  assert.ok(res.target);
  assert.notEqual(res.target.sectorKey, "c_6_0", "Must never stay on current sector");
  assert.notEqual(res.target.sectorKey, "c_4_0", "Must preserve recent sectors instead of bouncing back to immediate previous sector");
  assert.ok(res.nextVisited.includes("c_4_0") || res.nextVisited.includes("c_6_0"), "Rolling cooldown history must be preserved");
});

test("selectNextGalleryStrollStop mixes exploratory hops across distant sparse sectors", () => {
  const stops = [
    { key: "c_0_0", sectorKey: "c_0_0", cx: 600, cy: 600, minX: 400, minY: 400, maxX: 800, maxY: 800, count: 5000, artistCount: 40 },
    { key: "c_3_0", sectorKey: "c_3_0", cx: 4200, cy: 600, minX: 4000, minY: 400, maxX: 4400, maxY: 800, count: 1000, artistCount: 10 },
    { key: "c_-3_0", sectorKey: "c_-3_0", cx: -3000, cy: 600, minX: -3200, minY: 400, maxX: -2800, maxY: 800, count: 2, artistCount: 1 }
  ];

  // r() < 0.30 triggers uniform exploratory hop; second call selects index 2 -> c_-3_0
  const seq = [0.1, 0.99];
  let idx = 0;
  const res = selectNextGalleryStrollStop({
    stops,
    visitedSectors: ["c_0_0"],
    currentX: 600,
    currentY: 600,
    zoom: 1,
    viewW: 1000,
    randomFn: () => seq[idx++ % seq.length]
  });

  assert.equal(res.target?.sectorKey, "c_-3_0");
});

test("pushVisitedSectorCooldown deduplicates and bounds to cooldownSize", () => {
  let queue = [];
  for (let i = 0; i < 15; i++) {
    queue = pushVisitedSectorCooldown(queue, `c_${i}_0`, 10);
  }
  assert.equal(queue.length, 10);
  assert.equal(queue[0], "c_5_0");
  assert.equal(queue[9], "c_14_0");

  queue = pushVisitedSectorCooldown(queue, "c_5_0", 10);
  assert.equal(queue.length, 10);
  assert.equal(queue[9], "c_5_0");
});

test("createStrollStallMonitor triggers after consecutive negligible frames when far from target", () => {
  const monitor = createStrollStallMonitor({
    startX: 0,
    startY: 0,
    startZoom: 1,
    targetX: 4000,
    targetY: 0,
    graceMs: 120,
    maxStallFrames: 4
  });

  // Inside grace window: never stalls
  assert.equal(monitor.sample(0, 0, 1, 50, 0.05), false);
  // Moving nicely: never stalls
  assert.equal(monitor.sample(150, 0, 1, 150, 0.15), false);
  // Frozen camera for 4 consecutive frames outside grace window -> triggers stall
  assert.equal(monitor.sample(150.1, 0, 1, 170, 0.2), false);
  assert.equal(monitor.sample(150.1, 0, 1, 190, 0.25), false);
  assert.equal(monitor.sample(150.1, 0, 1, 210, 0.3), false);
  assert.equal(monitor.sample(150.1, 0, 1, 230, 0.35), true);

  // Near target should never trigger stall
  const nearMonitor = createStrollStallMonitor({
    startX: 0,
    startY: 0,
    startZoom: 1,
    targetX: 10,
    targetY: 0,
    graceMs: 100,
    maxStallFrames: 3
  });
  for (let i = 0; i < 6; i++) {
    assert.equal(nearMonitor.sample(0, 0, 1, 200 + i * 20, 0.5), false);
  }
});
