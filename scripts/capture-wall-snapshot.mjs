#!/usr/bin/env node
/**
 * PubWall Automatic 12-Hour 4K Wall Snapshot Generator (Incremental + Periodic Full Reconcile)
 *
 * Maintains a canonical stroke checkpoint (docs/archive/wall-seed.json + docs/archive/checkpoint.json)
 * so scheduled 12-hour runs fetch ONLY:
 *   1) A 2-read summary check (COUNT + latest stroke) to skip unchanged walls entirely,
 *   2) Incremental new/modified public strokes since the checkpoint cursor, and
 *   3) Confirmed deletion tombstones from /wall_stroke_deletions (Run 2A contract).
 *
 * Automatically escalates to full reconciliation when:
 *   - `--full` or `FULL_RECONCILE=true` is requested,
 *   - The checkpoint or seed is missing/corrupt,
 *   - Periodic full reconciliation is due (`FULL_RECONCILE_DAYS`, default 7 days), or
 *   - Post-merge count/latest verification detects any drift vs. Firestore summary.
 *
 * Required environment variable (unless running unit tests):
 *   FIREBASE_SERVICE_ACCOUNT_JSON  - Full JSON contents of a Firebase service account key
 *
 * Optional environment variables / CLI flags:
 *   FORCE_SNAPSHOT=false / --force       - Capture 4K snapshot even if fingerprint hasn't changed
 *   FULL_RECONCILE=false / --full        - Force a full collection reconciliation scan
 *   FULL_RECONCILE_DAYS=7 / --reconcile-days=7 - Periodic full-reconcile cadence in days (0 disables)
 *   DRY_RUN=false / --dry-run            - Run sync + read accounting without writing archive files
 *   MAX_ARCHIVE_SNAPSHOTS=60             - Retention cap (default 60 = 30 days at 12-hour cadence)
 */

import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";

import { FIREBASE_WEB_CONFIG } from "../docs/firebase-web-config.js";
import { drawInfiniteWallSurface, drawStrokeTactile } from "../docs/renderer.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const REPO_ROOT = path.resolve(__dirname, "..");
const ARCHIVE_DIR = path.join(REPO_ROOT, "docs", "archive");
const SNAPSHOTS_DIR = path.join(ARCHIVE_DIR, "snapshots");
const THUMBS_DIR = path.join(ARCHIVE_DIR, "thumbs");
const MANIFEST_PATH = path.join(ARCHIVE_DIR, "index.json");
const SEED_PATH = path.join(ARCHIVE_DIR, "wall-seed.json");
const CHECKPOINT_PATH = path.join(ARCHIVE_DIR, "checkpoint.json");

const FULL_WIDTH = 3840;
const FULL_HEIGHT = 2160;
const THUMB_WIDTH = 768;
const THUMB_HEIGHT = 432;
const MAX_SNAPSHOTS = Math.max(4, Number.parseInt(process.env.MAX_ARCHIVE_SNAPSHOTS || "60", 10) || 60);

// Run 2A deletion tombstone contract constants (1:1 parity with docs/cloud-sync.js & WallRepository.kt)
const WALL_DELETIONS_COLLECTION = "wall_stroke_deletions";
const STROKE_DELTA_PAGE_SIZE = 300;
const STROKE_DELTA_MAX_PAGES = 30;
const DELETION_DELTA_PAGE_SIZE = 250;
const DELETION_DELTA_MAX_PAGES = 40;
const CURSOR_OVERLAP_MS = 5_000;
const DEFAULT_FULL_RECONCILE_DAYS = 7;

export function parseCliArgs(argv = process.argv.slice(2), env = process.env) {
  let forceSnapshot = String(env.FORCE_SNAPSHOT ?? "false").toLowerCase() === "true";
  let forceFull = String(env.FULL_RECONCILE ?? "false").toLowerCase() === "true";
  let dryRun = String(env.DRY_RUN ?? "false").toLowerCase() === "true";
  let reconcileDays = Number.parseFloat(String(env.FULL_RECONCILE_DAYS ?? DEFAULT_FULL_RECONCILE_DAYS));
  if (!Number.isFinite(reconcileDays) || reconcileDays < 0) {
    reconcileDays = DEFAULT_FULL_RECONCILE_DAYS;
  }

  for (const arg of argv) {
    if (arg === "--full" || arg === "--full-reconcile") {
      forceFull = true;
    } else if (arg === "--force" || arg === "--force-snapshot") {
      forceSnapshot = true;
    } else if (arg === "--dry-run") {
      dryRun = true;
    } else if (arg.startsWith("--reconcile-days=")) {
      const val = Number.parseFloat(arg.slice("--reconcile-days=".length));
      if (Number.isFinite(val) && val >= 0) reconcileDays = val;
    }
  }

  return { forceSnapshot, forceFull, dryRun, reconcileDays };
}

// Load @napi-rs/canvas from either local node_modules or NODE_PATH (installed by GitHub Actions)
function loadCanvasModule() {
  const require = createRequire(import.meta.url);
  const candidates = [
    "@napi-rs/canvas",
    path.join(process.env.CANVAS_MODULE_DIR || "/tmp/pubwall-canvas", "node_modules", "@napi-rs/canvas")
  ];
  for (const modPath of candidates) {
    try {
      return require(modPath);
    } catch {
      // try next candidate
    }
  }
  throw new Error(
    "Could not load @napi-rs/canvas. Install it with: npm install --prefix /tmp/pubwall-canvas @napi-rs/canvas"
  );
}

// --- Zero-Dependency Google Service Account OAuth2 Access Token ---
function base64Url(input) {
  return Buffer.from(input)
    .toString("base64")
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
}

async function getGoogleAccessToken(serviceAccount) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claimSet = base64Url(
    JSON.stringify({
      iss: serviceAccount.client_email,
      scope: "https://www.googleapis.com/auth/datastore",
      aud: serviceAccount.token_uri || "https://oauth2.googleapis.com/token",
      iat: now,
      exp: now + 3600
    })
  );
  const unsigned = `${header}.${claimSet}`;
  const signer = crypto.createSign("RSA-SHA256");
  signer.update(unsigned);
  signer.end();
  const signature = base64Url(signer.sign(serviceAccount.private_key));
  const assertion = `${unsigned}.${signature}`;

  const tokenUrl = serviceAccount.token_uri || "https://oauth2.googleapis.com/token";
  const res = await fetch(tokenUrl, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion
    })
  });
  if (!res.ok) {
    const errText = await res.text();
    throw new Error(`Failed to obtain Google OAuth token (${res.status}): ${errText}`);
  }
  const json = await res.json();
  return json.access_token;
}

// --- Firestore REST Value Decoder ---
function decodeFirestoreValue(val) {
  if (!val || typeof val !== "object") return null;
  if ("stringValue" in val) return val.stringValue;
  if ("integerValue" in val) return Number(val.integerValue);
  if ("doubleValue" in val) return Number(val.doubleValue);
  if ("booleanValue" in val) return Boolean(val.booleanValue);
  if ("timestampValue" in val) return val.timestampValue;
  if ("nullValue" in val) return null;
  if ("arrayValue" in val) {
    return (val.arrayValue.values || []).map(decodeFirestoreValue);
  }
  if ("mapValue" in val) {
    const out = {};
    for (const [k, v] of Object.entries(val.mapValue.fields || {})) {
      out[k] = decodeFirestoreValue(v);
    }
    return out;
  }
  return null;
}

function decodeDocument(doc) {
  const fields = doc.fields || {};
  const obj = { id: String(doc.name || "").split("/").pop() || "" };
  for (const [k, v] of Object.entries(fields)) {
    obj[k] = decodeFirestoreValue(v);
  }
  return obj;
}

function roundCoord1(n) {
  const v = Number(n);
  return Number.isFinite(v) ? Math.round(v * 10) / 10 : 0;
}

// --- Exact Timestamp Cursor Helpers (matches Run 2A { sec, ns } semantics) ---
export function cursorFromMillis(ms) {
  const safe = Number.isFinite(Number(ms)) && Number(ms) > 0 ? Math.floor(Number(ms)) : 0;
  const sec = Math.floor(safe / 1000);
  const ns = (safe % 1000) * 1_000_000;
  return {
    sec,
    ns,
    timestamp: new Date(safe).toISOString()
  };
}

export function cursorFromTimestamp(tsIso) {
  if (!tsIso || typeof tsIso !== "string") return null;
  const trimmed = tsIso.trim();
  if (!trimmed) return null;
  const ms = Date.parse(trimmed);
  if (!Number.isFinite(ms) || ms <= 0) return null;
  const sec = Math.floor(ms / 1000);
  // Extract exact sub-second nanoseconds from RFC3339 fractional digits when present
  const fracMatch = trimmed.match(/\.(\d+)(?:Z|[+-]\d\d:\d\d)$/);
  let ns = (ms % 1000) * 1_000_000;
  if (fracMatch) {
    const padded = fracMatch[1].slice(0, 9).padEnd(9, "0");
    const parsedNs = Number.parseInt(padded, 10);
    if (Number.isFinite(parsedNs) && parsedNs >= 0 && parsedNs < 1_000_000_000) {
      ns = parsedNs;
    }
  }
  return { sec, ns, timestamp: trimmed };
}

export function compareCursors(a, b) {
  if (!a && !b) return 0;
  if (!a) return -1;
  if (!b) return 1;
  if (a.sec !== b.sec) return a.sec - b.sec;
  return (a.ns || 0) - (b.ns || 0);
}

export function strokeCreatedAtMs(stroke) {
  if (!stroke) return 0;
  if (Number.isFinite(Number(stroke.createdAtMs)) && Number(stroke.createdAtMs) > 0) {
    return Number(stroke.createdAtMs);
  }
  if (stroke.createdAt) {
    const parsed = Date.parse(String(stroke.createdAt));
    if (Number.isFinite(parsed)) return parsed;
  }
  return 0;
}

export function compareStrokesDeterministic(a, b) {
  const ta = strokeCreatedAtMs(a);
  const tb = strokeCreatedAtMs(b);
  if (ta !== tb) return ta - tb;
  const idA = String(a?.id || "");
  const idB = String(b?.id || "");
  if (idA < idB) return -1;
  if (idA > idB) return 1;
  return 0;
}

export function computeWallFingerprint(strokes) {
  return crypto
    .createHash("sha256")
    .update("v3:" + strokes.map((s) => String(s.id || "")).join(","))
    .digest("hex")
    .slice(0, 16);
}

export function normalizePublicStroke(raw) {
  if (!raw || typeof raw !== "object") return null;
  if (raw.visibility && raw.visibility !== "public") return null;
  if (!Array.isArray(raw.pointsX) || raw.pointsX.length < 2) return null;
  if (!Array.isArray(raw.pointsY) || raw.pointsY.length < 2) return null;
  const id = String(raw.id || "").trim();
  if (!id) return null;

  const pointsX = raw.pointsX.map(Number);
  const pointsY = raw.pointsY.map(Number);
  const createdAtMs = strokeCreatedAtMs(raw);
  const createdAt = typeof raw.createdAt === "string" && raw.createdAt.trim()
    ? raw.createdAt.trim()
    : (createdAtMs > 0 ? new Date(createdAtMs).toISOString() : "");

  const normalized = {
    id,
    userId: String(raw.userId || ""),
    authorName: String(raw.authorName || "Wall Artist"),
    visibility: "public",
    toolId: String(raw.toolId || "graphite_2b"),
    colorArgb: Number(raw.colorArgb) || 0xFF231F1C,
    strokeWidth: Number(raw.strokeWidth) || 4,
    opacity: Number(raw.opacity) || 0.85,
    blendMode: String(raw.blendMode || "normal"),
    seed: Number(raw.seed) || 7,
    chunkId: String(raw.chunkId || "c_0_0"),
    pointsX,
    pointsY,
    minX: Number.isFinite(Number(raw.minX)) ? Number(raw.minX) : Math.min(...pointsX),
    minY: Number.isFinite(Number(raw.minY)) ? Number(raw.minY) : Math.min(...pointsY),
    maxX: Number.isFinite(Number(raw.maxX)) ? Number(raw.maxX) : Math.max(...pointsX),
    maxY: Number.isFinite(Number(raw.maxY)) ? Number(raw.maxY) : Math.max(...pointsY),
    createdAt,
    createdAtMs
  };

  if (Array.isArray(raw.pointsP) && raw.pointsP.length === pointsX.length) {
    normalized.pointsP = raw.pointsP.map((p) => {
      const n = Number(p);
      return Number.isFinite(n) ? Math.max(0.05, Math.min(1, n)) : 0.5;
    });
  }
  if (raw.stencil && typeof raw.stencil === "object") {
    normalized.stencil = raw.stencil;
  }
  return normalized;
}

export function mergeIncrementalDelta(baseStrokes, deltaStrokes, deletedIds) {
  const deletedSet = deletedIds instanceof Set ? deletedIds : new Set(deletedIds || []);
  const byId = new Map();

  for (const raw of baseStrokes || []) {
    const stroke = normalizePublicStroke(raw);
    if (!stroke || deletedSet.has(stroke.id)) continue;
    byId.set(stroke.id, stroke);
  }
  for (const raw of deltaStrokes || []) {
    const stroke = normalizePublicStroke(raw);
    if (!stroke || deletedSet.has(stroke.id)) continue;
    byId.set(stroke.id, stroke);
  }

  const merged = Array.from(byId.values());
  merged.sort(compareStrokesDeterministic);
  return merged;
}

export function extractStrokeCursor(strokes) {
  let latestCreatedAtMs = 0;
  let latestTimestamp = "";
  let latestStrokeId = "";
  for (const s of strokes) {
    const ms = strokeCreatedAtMs(s);
    const id = String(s.id || "");
    if (ms > latestCreatedAtMs || (ms === latestCreatedAtMs && id >= latestStrokeId)) {
      latestCreatedAtMs = ms;
      latestStrokeId = id;
      latestTimestamp = typeof s.createdAt === "string" && s.createdAt.trim()
        ? s.createdAt.trim()
        : (ms > 0 ? new Date(ms).toISOString() : "");
    }
  }
  return {
    timestamp: latestTimestamp || new Date(0).toISOString(),
    createdAtMs: latestCreatedAtMs,
    strokeId: latestStrokeId
  };
}

export function validateCheckpointAgainstSeed(checkpoint, seed) {
  if (!checkpoint || typeof checkpoint !== "object" || checkpoint.version !== 1) {
    return { valid: false, reason: "checkpoint_missing_or_invalid_version" };
  }
  if (!seed || typeof seed !== "object" || !Array.isArray(seed.strokes)) {
    return { valid: false, reason: "seed_missing_or_corrupt" };
  }
  const normalized = [];
  for (const raw of seed.strokes) {
    const s = normalizePublicStroke(raw);
    if (!s) return { valid: false, reason: "seed_contains_invalid_stroke" };
    normalized.push(s);
  }
  if (normalized.length !== Number(checkpoint.strokeCount)) {
    return { valid: false, reason: `checkpoint_count_mismatch(${normalized.length}!=${checkpoint.strokeCount})` };
  }
  normalized.sort(compareStrokesDeterministic);
  const actualFingerprint = computeWallFingerprint(normalized);
  if (checkpoint.fingerprint && actualFingerprint !== checkpoint.fingerprint) {
    return { valid: false, reason: `checkpoint_fingerprint_mismatch(${actualFingerprint}!=${checkpoint.fingerprint})` };
  }
  const strokeCursorMs = Number(checkpoint.strokeCursor?.createdAtMs);
  if (!Number.isFinite(strokeCursorMs) || strokeCursorMs < 0) {
    return { valid: false, reason: "checkpoint_stroke_cursor_invalid" };
  }
  const delSec = Number(checkpoint.deletionCursor?.sec);
  if (!Number.isFinite(delSec) || delSec < 0) {
    return { valid: false, reason: "checkpoint_deletion_cursor_invalid" };
  }
  return {
    valid: true,
    reason: "ok",
    strokes: normalized,
    fingerprint: actualFingerprint
  };
}

export function shouldRunFullReconcile(checkpoint, opts, nowMs = Date.now()) {
  if (opts?.forceFull) {
    return { full: true, reason: "manual_full_flag" };
  }
  if (!checkpoint) {
    return { full: true, reason: "checkpoint_missing_or_corrupt" };
  }
  const reconcileDays = Number(opts?.reconcileDays ?? DEFAULT_FULL_RECONCILE_DAYS);
  if (Number.isFinite(reconcileDays) && reconcileDays > 0) {
    const lastFullMs = checkpoint.lastFullReconcileAt ? Date.parse(checkpoint.lastFullReconcileAt) : NaN;
    if (!Number.isFinite(lastFullMs)) {
      return { full: true, reason: "missing_last_full_reconcile_timestamp" };
    }
    const ageDays = (nowMs - lastFullMs) / 86_400_000;
    if (ageDays >= reconcileDays) {
      return { full: true, reason: `periodic_full_reconcile(${ageDays.toFixed(1)}d>=${reconcileDays}d)` };
    }
  }
  return { full: false, reason: "incremental_eligible" };
}

export function formatReadSavingsSummary(mode, reads, totalPublicStrokes) {
  const summary = Number(reads?.summary || 0);
  const deltaStrokes = Number(reads?.deltaStrokes || 0);
  const deltaDeletions = Number(reads?.deltaDeletions || 0);
  const fullScan = Number(reads?.fullScan || 0);
  const total = summary + deltaStrokes + deltaDeletions + fullScan;
  const baseline = Math.max(total, Number(totalPublicStrokes || 0));
  const saved = Math.max(0, baseline - total);
  const pct = baseline > 0 ? ((saved / baseline) * 100).toFixed(1) : "0.0";
  return (
    `[Firestore Reads] mode=${mode} total=${total} ` +
    `(summary=${summary}, deltaStrokes=${deltaStrokes}, deltaDeletions=${deltaDeletions}, fullScan=${fullScan}) | ` +
    `saved ~${saved} reads (${pct}%) vs full scan (${baseline} strokes)`
  );
}

/**
 * Ultra-low-read (2 Firestore reads) change check:
 * 1) Aggregation COUNT of public wall_strokes (1 read per 1,000 index entries)
 * 2) Latest 1 public stroke ordered by createdAt DESC (1 read)
 * Returns null on any unexpected error so caller falls back safely.
 */
async function checkWallSummaryFast(accessToken, projectId, databaseId) {
  try {
    const docsRoot = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(databaseId)}/documents`;
    const headers = {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json"
    };

    const [aggRes, latestRes] = await Promise.all([
      fetch(`${docsRoot}:runAggregationQuery`, {
        method: "POST",
        headers,
        body: JSON.stringify({
          structuredAggregationQuery: {
            aggregations: [{ alias: "strokeCount", count: {} }],
            structuredQuery: {
              from: [{ collectionId: "wall_strokes" }],
              where: {
                fieldFilter: {
                  field: { fieldPath: "visibility" },
                  op: "EQUAL",
                  value: { stringValue: "public" }
                }
              }
            }
          }
        })
      }),
      fetch(`${docsRoot}:runQuery`, {
        method: "POST",
        headers,
        body: JSON.stringify({
          structuredQuery: {
            from: [{ collectionId: "wall_strokes" }],
            where: {
              fieldFilter: {
                field: { fieldPath: "visibility" },
                op: "EQUAL",
                value: { stringValue: "public" }
              }
            },
            orderBy: [{ field: { fieldPath: "createdAt" }, direction: "DESCENDING" }],
            limit: 1,
            select: { fields: [{ fieldPath: "createdAt" }] }
          }
        })
      })
    ]);

    if (!aggRes.ok || !latestRes.ok) {
      return null;
    }

    const aggRows = await aggRes.json();
    const countVal = aggRows?.[0]?.result?.aggregateFields?.strokeCount?.integerValue;
    const strokeCount = Number.isFinite(Number(countVal)) ? Number(countVal) : null;

    const latestRows = await latestRes.json();
    const latestDoc = Array.isArray(latestRows) ? latestRows.find((r) => r && r.document)?.document : null;
    const latestStrokeId = latestDoc ? String(latestDoc.name || "").split("/").pop() || "" : "";
    const latestCreatedAt = latestDoc?.fields?.createdAt?.timestampValue || "";
    const latestCreatedAtMs = latestCreatedAt ? Date.parse(latestCreatedAt) : 0;

    if (strokeCount === null) return null;
    const aggReads = Math.max(1, Math.ceil(strokeCount / 1000));
    return {
      strokeCount,
      latestStrokeId,
      latestCreatedAt,
      latestCreatedAtMs: Number.isFinite(latestCreatedAtMs) ? latestCreatedAtMs : 0,
      reads: aggReads + 1
    };
  } catch (err) {
    console.warn("Fast summary check failed; proceeding without fast short-circuit:", err?.message || err);
    return null;
  }
}

/**
 * Fetches ONLY public strokes created after `(sinceMs - 5s)` using the existing
 * `(visibility, createdAt DESC)` composite index. Returns `{ strokes, reads, truncated }`.
 */
async function fetchPublicStrokesDelta(accessToken, projectId, databaseId, sinceMs) {
  const docsRoot = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(databaseId)}/documents`;
  const headers = {
    Authorization: `Bearer ${accessToken}`,
    "Content-Type": "application/json"
  };

  const safeSinceMs = Math.max(0, Number(sinceMs || 0) - CURSOR_OVERLAP_MS);
  const cutoffIso = new Date(safeSinceMs).toISOString();
  const strokes = [];
  let totalReads = 0;
  let lastDoc = null;
  let truncated = false;

  for (let page = 0; page < STROKE_DELTA_MAX_PAGES; page++) {
    const structuredQuery = {
      from: [{ collectionId: "wall_strokes" }],
      where: {
        compositeFilter: {
          op: "AND",
          filters: [
            {
              fieldFilter: {
                field: { fieldPath: "visibility" },
                op: "EQUAL",
                value: { stringValue: "public" }
              }
            },
            {
              fieldFilter: {
                field: { fieldPath: "createdAt" },
                op: "GREATER_THAN",
                value: { timestampValue: cutoffIso }
              }
            }
          ]
        }
      },
      orderBy: [
        { field: { fieldPath: "createdAt" }, direction: "DESCENDING" },
        { field: { fieldPath: "__name__" }, direction: "DESCENDING" }
      ],
      limit: STROKE_DELTA_PAGE_SIZE
    };

    if (lastDoc?.fields?.createdAt && lastDoc?.name) {
      structuredQuery.startAt = {
        values: [lastDoc.fields.createdAt, { referenceValue: lastDoc.name }],
        before: false
      };
    }

    const res = await fetch(`${docsRoot}:runQuery`, {
      method: "POST",
      headers,
      body: JSON.stringify({ structuredQuery })
    });
    if (!res.ok) {
      const errText = await res.text();
      throw new Error(`Firestore stroke delta query failed (${res.status}): ${errText}`);
    }
    const rows = await res.json();
    const docs = Array.isArray(rows) ? rows.map((r) => r?.document).filter(Boolean) : [];
    totalReads += Math.max(1, docs.length);

    for (const doc of docs) {
      const parsed = normalizePublicStroke(decodeDocument(doc));
      if (parsed) strokes.push(parsed);
    }

    if (docs.length < STROKE_DELTA_PAGE_SIZE) {
      return { strokes, reads: totalReads, truncated: false };
    }
    lastDoc = docs[docs.length - 1];
    if (page === STROKE_DELTA_MAX_PAGES - 1) {
      truncated = true;
    }
  }

  return { strokes, reads: totalReads, truncated };
}

/**
 * Fetches confirmed deletion tombstones from `/wall_stroke_deletions` strictly after
 * `startCursor` ordered by `deletedAt ASC` (single-field index, matching Run 2A contract).
 * Returns `{ deletedIds, maxCursor, reads, truncated }`.
 */
async function fetchWallDeletionDelta(accessToken, projectId, databaseId, startCursor) {
  const docsRoot = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(databaseId)}/documents`;
  const headers = {
    Authorization: `Bearer ${accessToken}`,
    "Content-Type": "application/json"
  };

  const baseCursor = startCursor && startCursor.sec > 0
    ? startCursor
    : cursorFromMillis(0);
  const cutoffIso = baseCursor.timestamp || new Date(baseCursor.sec * 1000 + Math.floor((baseCursor.ns || 0) / 1_000_000)).toISOString();

  const deletedIds = new Set();
  let maxCursor = baseCursor;
  let totalReads = 0;
  let lastDoc = null;
  let truncated = false;

  for (let page = 0; page < DELETION_DELTA_MAX_PAGES; page++) {
    const structuredQuery = {
      from: [{ collectionId: WALL_DELETIONS_COLLECTION }],
      where: {
        fieldFilter: {
          field: { fieldPath: "deletedAt" },
          op: "GREATER_THAN",
          value: { timestampValue: cutoffIso }
        }
      },
      orderBy: [
        { field: { fieldPath: "deletedAt" }, direction: "ASCENDING" },
        { field: { fieldPath: "__name__" }, direction: "ASCENDING" }
      ],
      limit: DELETION_DELTA_PAGE_SIZE
    };

    if (lastDoc?.fields?.deletedAt && lastDoc?.name) {
      structuredQuery.startAt = {
        values: [lastDoc.fields.deletedAt, { referenceValue: lastDoc.name }],
        before: false
      };
    }

    const res = await fetch(`${docsRoot}:runQuery`, {
      method: "POST",
      headers,
      body: JSON.stringify({ structuredQuery })
    });
    if (!res.ok) {
      const errText = await res.text();
      throw new Error(`Firestore deletion delta query failed (${res.status}): ${errText}`);
    }
    const rows = await res.json();
    const docs = Array.isArray(rows) ? rows.map((r) => r?.document).filter(Boolean) : [];
    totalReads += Math.max(1, docs.length);

    for (const doc of docs) {
      const parsed = decodeDocument(doc);
      const strokeId = String(parsed.strokeId || parsed.id || "").trim();
      if (strokeId) deletedIds.add(strokeId);
      const tsCursor = cursorFromTimestamp(doc.fields?.deletedAt?.timestampValue || parsed.deletedAt);
      if (tsCursor && compareCursors(tsCursor, maxCursor) > 0) {
        maxCursor = tsCursor;
      }
    }

    if (docs.length < DELETION_DELTA_PAGE_SIZE) {
      return { deletedIds, maxCursor, reads: totalReads, truncated: false };
    }
    lastDoc = docs[docs.length - 1];
    if (page === DELETION_DELTA_MAX_PAGES - 1) {
      truncated = true;
    }
  }

  return { deletedIds, maxCursor, reads: totalReads, truncated };
}

function writeWallSeedJson(strokes, generatedAtIso) {
  let latestCreatedAtMs = 0;
  let latestStrokeId = "";
  const compactStrokes = strokes.map((s) => {
    const safeMs = strokeCreatedAtMs(s);
    if (safeMs > latestCreatedAtMs || (safeMs === latestCreatedAtMs && String(s.id || "") >= latestStrokeId)) {
      latestCreatedAtMs = safeMs;
      latestStrokeId = String(s.id || "");
    }
    const item = {
      id: String(s.id || ""),
      userId: String(s.userId || ""),
      authorName: String(s.authorName || "Wall Artist"),
      visibility: "public",
      toolId: String(s.toolId || "graphite_2b"),
      colorArgb: Number(s.colorArgb) || 0xFF231F1C,
      strokeWidth: roundCoord1(s.strokeWidth || 4),
      opacity: Math.round((Number(s.opacity) || 0.85) * 1000) / 1000,
      blendMode: String(s.blendMode || "normal"),
      seed: Number(s.seed) || 7,
      chunkId: String(s.chunkId || "c_0_0"),
      pointsX: s.pointsX.map(roundCoord1),
      pointsY: s.pointsY.map(roundCoord1),
      minX: roundCoord1(s.minX),
      minY: roundCoord1(s.minY),
      maxX: roundCoord1(s.maxX),
      maxY: roundCoord1(s.maxY),
      createdAtMs: safeMs
    };
    if (Array.isArray(s.pointsP) && s.pointsP.length === s.pointsX.length) {
      item.pointsP = s.pointsP.map((p) => {
        const n = Number(p);
        return Number.isFinite(n) ? Math.round(Math.max(0.05, Math.min(1, n)) * 1000) / 1000 : 0.5;
      });
    }
    if (s.stencil && typeof s.stencil === "object") {
      item.stencil = s.stencil;
    }
    return item;
  });

  const payload = {
    version: 1,
    generatedAt: generatedAtIso,
    latestCreatedAtMs,
    latestStrokeId,
    strokeCount: compactStrokes.length,
    strokes: compactStrokes
  };

  fs.mkdirSync(ARCHIVE_DIR, { recursive: true });
  const serialized = JSON.stringify(payload);
  fs.writeFileSync(SEED_PATH, serialized, "utf8");
  console.log(
    `Published CDN wall seed: docs/archive/wall-seed.json (${compactStrokes.length} strokes, ${(serialized.length / 1024).toFixed(1)} KB).`
  );
  return { latestCreatedAtMs, latestStrokeId };
}

function loadCanonicalCheckpoint() {
  if (!fs.existsSync(CHECKPOINT_PATH) || !fs.existsSync(SEED_PATH)) {
    return { valid: false, reason: "checkpoint_or_seed_missing", checkpoint: null, strokes: null };
  }
  try {
    const checkpoint = JSON.parse(fs.readFileSync(CHECKPOINT_PATH, "utf8"));
    const seed = JSON.parse(fs.readFileSync(SEED_PATH, "utf8"));
    const check = validateCheckpointAgainstSeed(checkpoint, seed);
    if (!check.valid) {
      return { valid: false, reason: check.reason, checkpoint: null, strokes: null };
    }
    return {
      valid: true,
      reason: "ok",
      checkpoint,
      strokes: check.strokes,
      fingerprint: check.fingerprint
    };
  } catch (err) {
    return {
      valid: false,
      reason: `checkpoint_parse_error(${err?.message || "unknown"})`,
      checkpoint: null,
      strokes: null
    };
  }
}

function writeCanonicalCheckpoint({
  updatedAt,
  lastFullReconcileAt,
  strokes,
  fingerprint,
  deletionCursor
}) {
  const strokeCursor = extractStrokeCursor(strokes);
  const safeDeletionCursor = deletionCursor && deletionCursor.sec > 0
    ? {
        timestamp: deletionCursor.timestamp || new Date(deletionCursor.sec * 1000 + Math.floor((deletionCursor.ns || 0) / 1_000_000)).toISOString(),
        sec: deletionCursor.sec,
        ns: deletionCursor.ns || 0
      }
    : cursorFromMillis(Math.max(0, Date.now() - CURSOR_OVERLAP_MS));

  const payload = {
    version: 1,
    seedFile: "wall-seed.json",
    updatedAt,
    lastFullReconcileAt,
    strokeCount: strokes.length,
    fingerprint,
    strokeCursor,
    deletionCursor: safeDeletionCursor
  };

  fs.mkdirSync(ARCHIVE_DIR, { recursive: true });
  fs.writeFileSync(CHECKPOINT_PATH, `${JSON.stringify(payload, null, 2)}\n`, "utf8");
  return payload;
}

async function fetchAllPublicStrokes(accessToken, projectId, databaseId) {
  const strokes = [];
  let pageToken = "";
  let totalReads = 0;
  const baseUrl = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(databaseId)}/documents/wall_strokes`;

  while (true) {
    const url = new URL(baseUrl);
    url.searchParams.set("pageSize", "300");
    if (pageToken) url.searchParams.set("pageToken", pageToken);

    const res = await fetch(url.toString(), {
      headers: { Authorization: `Bearer ${accessToken}` }
    });
    if (!res.ok) {
      const errText = await res.text();
      throw new Error(`Firestore read failed (${res.status}): ${errText}`);
    }
    const json = await res.json();
    const docs = json.documents || [];
    totalReads += Math.max(1, docs.length);
    for (const doc of docs) {
      const normalized = normalizePublicStroke(decodeDocument(doc));
      if (normalized) strokes.push(normalized);
    }
    if (!json.nextPageToken) break;
    pageToken = json.nextPageToken;
  }

  strokes.sort(compareStrokesDeterministic);
  return { strokes, reads: totalReads };
}

// --- Bounding Box Camera Fit ---
function computeFitCamera(strokes, width, height) {
  if (!strokes.length) {
    return { centerX: 0, centerY: 0, zoom: 1.5 };
  }
  let minX = Infinity;
  let minY = Infinity;
  let maxX = -Infinity;
  let maxY = -Infinity;
  for (const s of strokes) {
    const pad = Math.max(8, Number(s.strokeWidth || 4) * 1.5);
    const sx0 = Number.isFinite(s.minX) ? s.minX : Math.min(...s.pointsX);
    const sy0 = Number.isFinite(s.minY) ? s.minY : Math.min(...s.pointsY);
    const sx1 = Number.isFinite(s.maxX) ? s.maxX : Math.max(...s.pointsX);
    const sy1 = Number.isFinite(s.maxY) ? s.maxY : Math.max(...s.pointsY);
    if (sx0 - pad < minX) minX = sx0 - pad;
    if (sy0 - pad < minY) minY = sy0 - pad;
    if (sx1 + pad > maxX) maxX = sx1 + pad;
    if (sy1 + pad > maxY) maxY = sy1 + pad;
  }
  const spanX = Math.max(320, maxX - minX);
  const spanY = Math.max(180, maxY - minY);
  const margin = 0.88;
  // Allow zooming out as far as needed so widely spaced artwork across infinite sectors never gets cut off
  const zoom = Math.max(0.0002, Math.min(6.0, Math.min((width * margin) / spanX, (height * margin) / spanY)));
  return {
    centerX: (minX + maxX) * 0.5,
    centerY: (minY + maxY) * 0.5,
    zoom,
    spanX,
    spanY
  };
}

function renderWallCanvas(createCanvas, strokes, width, height, timestampIso, artistCount) {
  const canvas = createCanvas(width, height);
  const ctx = canvas.getContext("2d");
  const camera = computeFitCamera(strokes, width, height);
  console.log(
    `Fit camera: center=(${Math.round(camera.centerX)}, ${Math.round(camera.centerY)}), ` +
    `span=(${Math.round(camera.spanX || 0)}x${Math.round(camera.spanY || 0)}), zoom=${camera.zoom.toFixed(5)}`
  );

  drawInfiniteWallSurface(ctx, width, height, camera);
  // Use a 2.6px minimum stroke floor on 4K so distant strokes stay clearly visible in both 4K and thumbnails
  const minStrokePx = Math.max(1.2, 2.6 * (width / 3840));
  for (const stroke of strokes) {
    drawStrokeTactile(ctx, stroke, width, height, camera, minStrokePx);
  }

  // Subtle museum archival watermark in bottom-right corner
  const scale = width / 3840;
  const pad = Math.round(40 * scale);
  const label = `PubWall Archive · ${timestampIso.replace("T", " ").slice(0, 16)} UTC · ${strokes.length} strokes · ${artistCount} artists`;
  ctx.save();
  ctx.font = `600 ${Math.max(12, Math.round(28 * scale))}px sans-serif`;
  const metrics = ctx.measureText(label);
  const pillH = Math.round(58 * scale);
  const pillW = metrics.width + Math.round(44 * scale);
  const rx = width - pad - pillW;
  const ry = height - pad - pillH;
  ctx.fillStyle = "rgba(35, 29, 25, 0.78)";
  ctx.beginPath();
  ctx.roundRect(rx, ry, pillW, pillH, Math.round(pillH * 0.5));
  ctx.fill();
  ctx.fillStyle = "#FBF8F2";
  ctx.textBaseline = "middle";
  ctx.fillText(label, rx + Math.round(22 * scale), ry + pillH * 0.5);
  ctx.restore();

  return canvas;
}

function loadManifest() {
  if (!fs.existsSync(MANIFEST_PATH)) {
    return { updatedAt: null, intervalHours: 12, resolution: "3840x2160", snapshots: [] };
  }
  try {
    const parsed = JSON.parse(fs.readFileSync(MANIFEST_PATH, "utf8"));
    return {
      updatedAt: parsed.updatedAt || null,
      intervalHours: 12,
      resolution: "3840x2160",
      snapshots: Array.isArray(parsed.snapshots) ? parsed.snapshots : []
    };
  } catch {
    return { updatedAt: null, intervalHours: 12, resolution: "3840x2160", snapshots: [] };
  }
}

async function main() {
  const cli = parseCliArgs();
  const rawCreds = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!rawCreds || !rawCreds.trim()) {
    throw new Error(
      "Missing FIREBASE_SERVICE_ACCOUNT_JSON secret. Add your Firebase service account JSON in GitHub Repository Settings -> Secrets and variables -> Actions."
    );
  }
  const serviceAccount = JSON.parse(rawCreds);
  const projectId = serviceAccount.project_id || FIREBASE_WEB_CONFIG.projectId;
  const databaseId = process.env.FIRESTORE_DATABASE_ID || FIREBASE_WEB_CONFIG.databaseId;

  console.log(
    `Connecting to Firestore project=${projectId} db=${databaseId} ` +
    `(forceSnapshot=${cli.forceSnapshot}, forceFull=${cli.forceFull}, reconcileDays=${cli.reconcileDays}, dryRun=${cli.dryRun})...`
  );
  const token = await getGoogleAccessToken(serviceAccount);
  const manifest = loadManifest();
  const latest = manifest.snapshots[0];
  const checkpointState = loadCanonicalCheckpoint();
  const reconcileDecision = shouldRunFullReconcile(
    checkpointState.valid ? checkpointState.checkpoint : null,
    cli
  );

  const reads = { summary: 0, deltaStrokes: 0, deltaDeletions: 0, fullScan: 0 };
  let summary = null;

  // 1. Ultra-low-read summary check (also serves as drift-verification oracle for incremental merge)
  if (!cli.forceFull) {
    summary = await checkWallSummaryFast(token, projectId, databaseId);
    if (summary) reads.summary = summary.reads;
  }

  // Fast unchanged skip when checkpoint is valid, no full reconcile is due, and wall hasn't changed
  if (
    !cli.forceSnapshot &&
    !reconcileDecision.full &&
    checkpointState.valid &&
    summary &&
    latest &&
    summary.strokeCount === checkpointState.checkpoint.strokeCount &&
    summary.latestStrokeId &&
    summary.latestStrokeId === checkpointState.checkpoint.strokeCursor?.strokeId &&
    latest.fingerprint === checkpointState.fingerprint
  ) {
    console.log(
      `Wall unchanged (${summary.strokeCount} strokes, latest=${summary.latestStrokeId}); skipped snapshot & delta sync.`
    );
    console.log(formatReadSavingsSummary("checkpoint_unchanged", reads, summary.strokeCount));
    return;
  }

  let strokes = null;
  let syncMode = "full_reconcile";
  let nextDeletionCursor = null;
  let lastFullReconcileAt = checkpointState.valid
    ? checkpointState.checkpoint.lastFullReconcileAt
    : null;

  // 2. Incremental path: canonical checkpoint + new/modified strokes + /wall_stroke_deletions tombstones
  if (!reconcileDecision.full && checkpointState.valid) {
    try {
      const cp = checkpointState.checkpoint;
      const [strokeDelta, deletionDelta] = await Promise.all([
        fetchPublicStrokesDelta(token, projectId, databaseId, cp.strokeCursor.createdAtMs),
        fetchWallDeletionDelta(token, projectId, databaseId, cp.deletionCursor)
      ]);
      reads.deltaStrokes = strokeDelta.reads;
      reads.deltaDeletions = deletionDelta.reads;

      if (strokeDelta.truncated || deletionDelta.truncated) {
        console.warn(
          `Incremental delta hit page cap (strokeTruncated=${strokeDelta.truncated}, deletionTruncated=${deletionDelta.truncated}); escalating to full reconciliation.`
        );
      } else {
        const merged = mergeIncrementalDelta(
          checkpointState.strokes,
          strokeDelta.strokes,
          deletionDelta.deletedIds
        );
        const mergedCursor = extractStrokeCursor(merged);
        const countMatches = !summary || merged.length === summary.strokeCount;
        const latestMatches = !summary || !summary.latestStrokeId || merged.length === 0 || mergedCursor.strokeId === summary.latestStrokeId;

        if (countMatches && latestMatches) {
          strokes = merged;
          syncMode = "incremental_delta";
          nextDeletionCursor = deletionDelta.maxCursor;
          console.log(
            `Incremental sync succeeded: base=${checkpointState.strokes.length}, ` +
            `+deltaStrokes=${strokeDelta.strokes.length}, -tombstones=${deletionDelta.deletedIds.size} -> ${merged.length} strokes.`
          );
        } else {
          console.warn(
            `Incremental drift detected (merged=${merged.length}/${mergedCursor.strokeId} vs firestore=${summary?.strokeCount}/${summary?.latestStrokeId}); escalating to full reconciliation.`
          );
        }
      }
    } catch (err) {
      console.warn("Incremental delta sync failed; escalating to full reconciliation:", err?.message || err);
    }
  } else {
    console.log(
      `Running full reconciliation (${reconcileDecision.reason}${!checkpointState.valid ? `, checkpoint=${checkpointState.reason}` : ""}).`
    );
  }

  // 3. Full reconciliation fallback (manual --full, periodic weekly cadence, missing/corrupt checkpoint, or drift escalation)
  if (!strokes) {
    const fullScanStartedAtMs = Date.now();
    const fullResult = await fetchAllPublicStrokes(token, projectId, databaseId);
    strokes = fullResult.strokes;
    reads.fullScan = fullResult.reads;
    syncMode = "full_reconcile";
    lastFullReconcileAt = new Date().toISOString();
    // Set deletion cursor to 5s before the full scan started so any concurrent delete during the scan is caught next run
    nextDeletionCursor = cursorFromMillis(Math.max(0, fullScanStartedAtMs - CURSOR_OVERLAP_MS));
  }

  const artistCount = new Set(strokes.map((s) => s.userId).filter(Boolean)).size;
  const fingerprint = computeWallFingerprint(strokes);
  const now = new Date();
  const capturedAt = now.toISOString();

  console.log(`Prepared ${strokes.length} public strokes from ${artistCount} artist(s) via ${syncMode}.`);
  console.log(formatReadSavingsSummary(syncMode, reads, strokes.length));

  if (cli.dryRun) {
    console.log(
      `[DRY RUN] Would publish wall-seed.json, checkpoint.json (fingerprint=${fingerprint}), and ` +
      `${(!cli.forceSnapshot && latest && latest.fingerprint === fingerprint && strokes.length > 0) ? "skip" : "render"} 4K snapshot.`
    );
    return;
  }

  // Always publish/refresh the zero-read CDN seed & canonical checkpoint whenever sync completes
  const { latestCreatedAtMs, latestStrokeId } = writeWallSeedJson(strokes, capturedAt);
  writeCanonicalCheckpoint({
    updatedAt: capturedAt,
    lastFullReconcileAt: lastFullReconcileAt || capturedAt,
    strokes,
    fingerprint,
    deletionCursor: nextDeletionCursor
  });

  if (!cli.forceSnapshot && latest && latest.fingerprint === fingerprint && strokes.length > 0) {
    // Backfill latestStrokeId on the latest manifest entry so future scheduled runs use the fast path
    if (!latest.latestStrokeId && latestStrokeId) {
      latest.latestStrokeId = latestStrokeId;
      latest.latestCreatedAtMs = latestCreatedAtMs;
      fs.writeFileSync(MANIFEST_PATH, `${JSON.stringify(manifest, null, 2)}\n`, "utf8");
    }
    console.log("Wall image unchanged since last archived snapshot; updated CDN seed & checkpoint and skipped duplicate 4K render.");
    return;
  }

  fs.mkdirSync(SNAPSHOTS_DIR, { recursive: true });
  fs.mkdirSync(THUMBS_DIR, { recursive: true });

  const { createCanvas } = loadCanvasModule();
  const stamp = capturedAt.slice(0, 16).replace(/[-:]/g, "").replace("T", "_");
  const id = `wall_${stamp}Z`;

  console.log(`Rendering 4K (${FULL_WIDTH}x${FULL_HEIGHT}) snapshot ${id}...`);
  const fullCanvas = renderWallCanvas(createCanvas, strokes, FULL_WIDTH, FULL_HEIGHT, capturedAt, artistCount);
  const fullPng = fullCanvas.toBuffer("image/png");
  const fullRelPath = `archive/snapshots/${id}.png`;
  fs.writeFileSync(path.join(REPO_ROOT, "docs", fullRelPath), fullPng);

  // Downscale cleanly to fast gallery thumbnail (768x432 JPEG)
  const thumbCanvas = createCanvas(THUMB_WIDTH, THUMB_HEIGHT);
  const thumbCtx = thumbCanvas.getContext("2d");
  thumbCtx.drawImage(fullCanvas, 0, 0, THUMB_WIDTH, THUMB_HEIGHT);
  const thumbJpg = thumbCanvas.toBuffer("image/jpeg", 84);
  const thumbRelPath = `archive/thumbs/${id}.jpg`;
  fs.writeFileSync(path.join(REPO_ROOT, "docs", thumbRelPath), thumbJpg);

  const entry = {
    id,
    capturedAt,
    strokeCount: strokes.length,
    artistCount,
    width: FULL_WIDTH,
    height: FULL_HEIGHT,
    fingerprint,
    latestStrokeId,
    latestCreatedAtMs,
    imagePath: fullRelPath,
    thumbPath: thumbRelPath
  };

  const merged = [entry, ...manifest.snapshots.filter((s) => s.id !== id)];
  const retained = merged.slice(0, MAX_SNAPSHOTS);
  const removed = merged.slice(MAX_SNAPSHOTS);

  for (const old of removed) {
    for (const rel of [old.imagePath, old.thumbPath]) {
      if (!rel) continue;
      const abs = path.join(REPO_ROOT, "docs", rel);
      if (fs.existsSync(abs)) {
        try { fs.unlinkSync(abs); } catch { /* ignore */ }
      }
    }
  }

  manifest.updatedAt = capturedAt;
  manifest.snapshots = retained;
  fs.writeFileSync(MANIFEST_PATH, `${JSON.stringify(manifest, null, 2)}\n`, "utf8");
  console.log(`Saved ${fullRelPath} (${(fullPng.length / 1024).toFixed(1)} KB) and ${thumbRelPath} (${(thumbJpg.length / 1024).toFixed(1)} KB).`);
}

const isEntrypoint = Boolean(process.argv[1]) && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isEntrypoint) {
  main().catch((err) => {
    console.error(err);
    process.exit(1);
  });
}
