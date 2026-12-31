#!/usr/bin/env node
/**
 * Lightweight Archive Sync Check (zero Firestore reads).
 * Fails if docs/archive/wall-seed.json disagrees with docs/archive/seed-index.json
 * on stroke count, snapshot timestamp, or latest stroke cursor.
 */

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const DEFAULT_ARCHIVE_DIR = path.resolve(__dirname, "..", "docs", "archive");

export function verifyArchiveSync(archiveDir = DEFAULT_ARCHIVE_DIR) {
  const wallSeedPath = path.join(archiveDir, "wall-seed.json");
  const seedIndexPath = path.join(archiveDir, "seed-index.json");

  if (!fs.existsSync(wallSeedPath)) {
    return { ok: false, errors: [`Missing ${wallSeedPath}`], summary: null };
  }
  if (!fs.existsSync(seedIndexPath)) {
    return { ok: false, errors: [`Missing ${seedIndexPath}`], summary: null };
  }

  let wallSeed;
  let seedIndex;
  try {
    wallSeed = JSON.parse(fs.readFileSync(wallSeedPath, "utf8"));
  } catch (err) {
    return { ok: false, errors: [`Failed to parse wall-seed.json: ${err?.message || err}`], summary: null };
  }
  try {
    seedIndex = JSON.parse(fs.readFileSync(seedIndexPath, "utf8"));
  } catch (err) {
    return { ok: false, errors: [`Failed to parse seed-index.json: ${err?.message || err}`], summary: null };
  }

  const errors = [];

  if (wallSeed?.version !== 1) {
    errors.push(`Unexpected wall-seed.json version: ${String(wallSeed?.version)}`);
  }
  if (seedIndex?.version !== 1) {
    errors.push(`Unexpected seed-index.json version: ${String(seedIndex?.version)}`);
  }

  const strokesLength = Array.isArray(wallSeed?.strokes) ? wallSeed.strokes.length : -1;
  if (strokesLength < 0) {
    errors.push("wall-seed.json is missing a valid strokes array");
  } else if (strokesLength !== wallSeed?.strokeCount) {
    errors.push(
      `wall-seed.json strokes.length (${strokesLength}) != wall-seed.json strokeCount (${String(wallSeed?.strokeCount)})`
    );
  }

  if (wallSeed?.strokeCount !== seedIndex?.strokeCount) {
    errors.push(
      `strokeCount mismatch: wall-seed.json=${String(wallSeed?.strokeCount)} vs seed-index.json=${String(seedIndex?.strokeCount)}`
    );
  }

  if (!wallSeed?.generatedAt || wallSeed.generatedAt !== seedIndex?.generatedAt) {
    errors.push(
      `generatedAt mismatch: wall-seed.json=${String(wallSeed?.generatedAt)} vs seed-index.json=${String(seedIndex?.generatedAt)}`
    );
  }

  if (wallSeed?.latestCreatedAtMs !== seedIndex?.latestCreatedAtMs) {
    errors.push(
      `latestCreatedAtMs mismatch: wall-seed.json=${String(wallSeed?.latestCreatedAtMs)} vs seed-index.json=${String(seedIndex?.latestCreatedAtMs)}`
    );
  }

  if (wallSeed?.latestStrokeId !== seedIndex?.latestStrokeId) {
    errors.push(
      `latestStrokeId mismatch: wall-seed.json=${String(wallSeed?.latestStrokeId)} vs seed-index.json=${String(seedIndex?.latestStrokeId)}`
    );
  }

  const summary = {
    wallSeed: {
      strokeCount: wallSeed?.strokeCount,
      strokesLength,
      generatedAt: wallSeed?.generatedAt,
      latestCreatedAtMs: wallSeed?.latestCreatedAtMs,
      latestStrokeId: wallSeed?.latestStrokeId
    },
    seedIndex: {
      strokeCount: seedIndex?.strokeCount,
      generatedAt: seedIndex?.generatedAt,
      latestCreatedAtMs: seedIndex?.latestCreatedAtMs,
      latestStrokeId: seedIndex?.latestStrokeId,
      fingerprint: seedIndex?.fingerprint
    }
  };

  return { ok: errors.length === 0, errors, summary };
}

const isEntrypoint = Boolean(process.argv[1]) && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isEntrypoint) {
  const argDir = process.argv.slice(2).find((a) => !a.startsWith("--"));
  const archiveDir = argDir ? path.resolve(argDir) : DEFAULT_ARCHIVE_DIR;
  const result = verifyArchiveSync(archiveDir);

  if (!result.ok) {
    console.error("Archive sync check FAILED:");
    for (const err of result.errors) {
      console.error(`  - ${err}`);
    }
    process.exit(1);
  }

  const { wallSeed, seedIndex } = result.summary;
  console.log("Archive sync check PASSED:");
  console.log(
    `  wall-seed.json:  strokeCount=${wallSeed.strokeCount} (array=${wallSeed.strokesLength}), ` +
      `generatedAt=${wallSeed.generatedAt}, latestCreatedAtMs=${wallSeed.latestCreatedAtMs}, latestStrokeId=${wallSeed.latestStrokeId}`
  );
  console.log(
    `  seed-index.json: strokeCount=${seedIndex.strokeCount}, ` +
      `generatedAt=${seedIndex.generatedAt}, latestCreatedAtMs=${seedIndex.latestCreatedAtMs}, latestStrokeId=${seedIndex.latestStrokeId}`
  );
}
