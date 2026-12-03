#!/usr/bin/env node
/**
 * PubWall Automatic 12-Hour 4K Wall Snapshot Generator
 *
 * Reads all public strokes from Firestore (using a Firebase Service Account secret),
 * fits all artwork cleanly into a 4K (3840x2160) canvas using the exact PubWall
 * tactile brush engine (docs/renderer.js), writes a 4K PNG + fast 768x432 JPEG
 * gallery thumbnail, and updates docs/archive/index.json.
 *
 * Required environment variable:
 *   FIREBASE_SERVICE_ACCOUNT_JSON  - Full JSON contents of a Firebase service account key
 *
 * Optional environment variables:
 *   FORCE_SNAPSHOT=false           - Skip capture if stroke list hasn't changed (default: true so time-lapse shows quiet periods)
 *   MAX_ARCHIVE_SNAPSHOTS=60       - Retention cap (default 60 = 30 days at 12-hour cadence)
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

const FULL_WIDTH = 3840;
const FULL_HEIGHT = 2160;
const THUMB_WIDTH = 768;
const THUMB_HEIGHT = 432;
const MAX_SNAPSHOTS = Math.max(4, Number.parseInt(process.env.MAX_ARCHIVE_SNAPSHOTS || "60", 10) || 60);
const FORCE_SNAPSHOT = String(process.env.FORCE_SNAPSHOT ?? "true").toLowerCase() !== "false";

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

async function fetchAllPublicStrokes(accessToken, projectId, databaseId) {
  const strokes = [];
  let pageToken = "";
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
    for (const doc of json.documents || []) {
      const parsed = decodeDocument(doc);
      if (parsed.visibility === "public" && Array.isArray(parsed.pointsX) && parsed.pointsX.length >= 2) {
        const pointsX = parsed.pointsX.map(Number);
        const pointsY = Array.isArray(parsed.pointsY) ? parsed.pointsY.map(Number) : [];
        if (pointsY.length < 2) continue;
        strokes.push({
          ...parsed,
          pointsX,
          pointsY,
          strokeWidth: Number(parsed.strokeWidth) || 4,
          opacity: Number(parsed.opacity) || 0.85,
          colorArgb: Number(parsed.colorArgb) || 0xFF231F1C,
          seed: Number(parsed.seed) || 7,
          minX: Number.isFinite(Number(parsed.minX)) ? Number(parsed.minX) : Math.min(...pointsX),
          minY: Number.isFinite(Number(parsed.minY)) ? Number(parsed.minY) : Math.min(...pointsY),
          maxX: Number.isFinite(Number(parsed.maxX)) ? Number(parsed.maxX) : Math.max(...pointsX),
          maxY: Number.isFinite(Number(parsed.maxY)) ? Number(parsed.maxY) : Math.max(...pointsY)
        });
      }
    }
    if (!json.nextPageToken) break;
    pageToken = json.nextPageToken;
  }

  strokes.sort((a, b) => {
    const ta = a.createdAt ? Date.parse(a.createdAt) : 0;
    const tb = b.createdAt ? Date.parse(b.createdAt) : 0;
    return ta - tb;
  });
  return strokes;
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
  const rawCreds = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!rawCreds || !rawCreds.trim()) {
    throw new Error(
      "Missing FIREBASE_SERVICE_ACCOUNT_JSON secret. Add your Firebase service account JSON in GitHub Repository Settings -> Secrets and variables -> Actions."
    );
  }
  const serviceAccount = JSON.parse(rawCreds);
  const projectId = serviceAccount.project_id || FIREBASE_WEB_CONFIG.projectId;
  const databaseId = process.env.FIRESTORE_DATABASE_ID || FIREBASE_WEB_CONFIG.databaseId;

  console.log(`Connecting to Firestore project=${projectId} db=${databaseId}...`);
  const token = await getGoogleAccessToken(serviceAccount);
  const strokes = await fetchAllPublicStrokes(token, projectId, databaseId);
  const artistCount = new Set(strokes.map((s) => s.userId).filter(Boolean)).size;
  const fingerprint = crypto
    .createHash("sha256")
    .update("v3:" + strokes.map((s) => s.id).join(","))
    .digest("hex")
    .slice(0, 16);

  console.log(`Fetched ${strokes.length} public strokes from ${artistCount} artist(s).`);

  const manifest = loadManifest();
  const latest = manifest.snapshots[0];
  if (!FORCE_SNAPSHOT && latest && latest.fingerprint === fingerprint && strokes.length > 0) {
    console.log("Wall has not changed since the last archived snapshot; skipping duplicate capture.");
    return;
  }

  fs.mkdirSync(SNAPSHOTS_DIR, { recursive: true });
  fs.mkdirSync(THUMBS_DIR, { recursive: true });

  const { createCanvas } = loadCanvasModule();
  const now = new Date();
  const capturedAt = now.toISOString();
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

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
