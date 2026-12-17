#!/usr/bin/env node
/**
 * PubWall Periodic Firestore Backup (Lossless + AES-256-GCM Encrypted)
 *
 * Exports every PubWall Firestore collection and subcollection in native lossless
 * Firestore REST `fields` format (preserving exact integers, doubles, timestamps,
 * arrays, and maps), compresses with gzip, and encrypts with AES-256-GCM before
 * storing as a private GitHub Actions Artifact.
 *
 * Zero external dependencies — uses Node.js 24 built-ins only.
 *
 * Environment variables:
 *   FIREBASE_SERVICE_ACCOUNT_JSON  - Required. Full JSON of Firebase service account key.
 *   BACKUP_ENCRYPTION_KEY          - Required in CI (GitHub Actions). Passphrase used to
 *                                    encrypt the backup with AES-256-GCM (scrypt key derivation)
 *                                    so private studios, invite codes, and reports are safe
 *                                    even on a public GitHub repository.
 *   BACKUP_OUTPUT_DIR              - Optional output directory (default: ./backup-out)
 *   BACKUP_PREFIX                  - Optional filename prefix (default: pubwall-firestore)
 */

import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import zlib from "node:zlib";
import { fileURLToPath } from "node:url";

import { FIREBASE_WEB_CONFIG } from "../docs/firebase-web-config.js";

export const BACKUP_FORMAT_VERSION = 1;
export const ENCRYPTION_MAGIC = Buffer.from("PWBAK1\0\0", "ascii"); // 8-byte header
const SCRYPT_KEY_LEN = 32;
const SCRYPT_PARAMS = { N: 16384, r: 8, p: 1 };
const SALT_LEN = 16;
const IV_LEN = 12;
const AUTH_TAG_LEN = 16;

export const CANONICAL_ROOT_COLLECTIONS = [
  "users",
  "wall_strokes",
  "wall_admires",
  "wall_reports",
  "staff_roles",
  "wall_meta",
  "private_studios",
  "studio_invites",
  "tv_paintings",
  "tv_painting_admires"
];

export const KNOWN_SUBCOLLECTIONS = {
  users: ["bookmarks"],
  private_studios: ["strokes", "bookmarks"]
};

function base64Url(input) {
  return Buffer.from(input)
    .toString("base64")
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
}

export async function getGoogleAccessToken(serviceAccount) {
  const now = Math.floor(Date.now() / 1000);
  const tokenUrl = serviceAccount.token_uri || "https://oauth2.googleapis.com/token";
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claimSet = base64Url(
    JSON.stringify({
      iss: serviceAccount.client_email,
      scope: "https://www.googleapis.com/auth/datastore",
      aud: tokenUrl,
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

export function firestoreDocumentsBase(projectId, databaseId) {
  return `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(databaseId)}/documents`;
}

async function fetchJsonWithRetry(url, options, attempt = 1) {
  const res = await fetch(url, options);
  if (res.ok) {
    return res.json();
  }
  if ((res.status === 429 || res.status >= 500) && attempt < 4) {
    const waitMs = 400 * Math.pow(2, attempt - 1);
    await new Promise((r) => setTimeout(r, waitMs));
    return fetchJsonWithRetry(url, options, attempt + 1);
  }
  const errText = await res.text();
  throw new Error(`Firestore REST error (${res.status}) on ${url}: ${errText}`);
}

async function discoverRootCollections(accessToken, docsBase) {
  const discovered = new Set(CANONICAL_ROOT_COLLECTIONS);
  let pageToken = "";
  try {
    do {
      const payload = { pageSize: 100 };
      if (pageToken) payload.pageToken = pageToken;
      const json = await fetchJsonWithRetry(`${docsBase}:listCollectionIds`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${accessToken}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify(payload)
      });
      for (const id of json.collectionIds || []) {
        if (id) discovered.add(id);
      }
      pageToken = json.nextPageToken || "";
    } while (pageToken);
  } catch (err) {
    console.warn(`Note: :listCollectionIds fallback to canonical list (${err.message})`);
  }
  return [...discovered].sort();
}

async function listCollectionDocuments(accessToken, docsBase, relativeCollectionPath) {
  const encodedPath = relativeCollectionPath
    .split("/")
    .map((seg) => encodeURIComponent(seg))
    .join("/");
  const docs = [];
  let pageToken = "";
  const prefix = `${docsBase.replace(/^https:\/\/firestore\.googleapis\.com\/v1\//, "")}/`;

  do {
    const url = new URL(`${docsBase}/${encodedPath}`);
    url.searchParams.set("pageSize", "300");
    if (pageToken) url.searchParams.set("pageToken", pageToken);

    const json = await fetchJsonWithRetry(url.toString(), {
      method: "GET",
      headers: { Authorization: `Bearer ${accessToken}` }
    });

    for (const doc of json.documents || []) {
      const fullName = String(doc.name || "");
      const relPath = fullName.startsWith(prefix)
        ? fullName.slice(prefix.length)
        : fullName.split("/documents/").pop() || "";
      if (!relPath) continue;
      docs.push({
        path: relPath,
        fields: doc.fields || {},
        createTime: doc.createTime || null,
        updateTime: doc.updateTime || null
      });
    }
    pageToken = json.nextPageToken || "";
  } while (pageToken);

  return docs;
}

/**
 * Encrypt a Buffer with AES-256-GCM using scrypt-derived key.
 * Format: [8B magic "PWBAK1\0\0"][16B salt][12B iv][16B authTag][ciphertext...]
 */
export function encryptBuffer(plaintextBuffer, passphrase) {
  const secret = String(passphrase || "");
  if (secret.length < 8) {
    throw new Error("BACKUP_ENCRYPTION_KEY must be at least 8 characters long.");
  }
  const salt = crypto.randomBytes(SALT_LEN);
  const iv = crypto.randomBytes(IV_LEN);
  const key = crypto.scryptSync(secret, salt, SCRYPT_KEY_LEN, SCRYPT_PARAMS);
  const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
  const encrypted = Buffer.concat([cipher.update(plaintextBuffer), cipher.final()]);
  const authTag = cipher.getAuthTag();
  return Buffer.concat([ENCRYPTION_MAGIC, salt, iv, authTag, encrypted]);
}

/**
 * Decrypt a Buffer created by encryptBuffer().
 */
export function decryptBuffer(encryptedBuffer, passphrase) {
  const minLen = ENCRYPTION_MAGIC.length + SALT_LEN + IV_LEN + AUTH_TAG_LEN;
  if (!Buffer.isBuffer(encryptedBuffer) || encryptedBuffer.length < minLen) {
    throw new Error("Encrypted backup file is truncated or invalid.");
  }
  const magic = encryptedBuffer.subarray(0, ENCRYPTION_MAGIC.length);
  if (!magic.equals(ENCRYPTION_MAGIC)) {
    throw new Error("Unrecognized encrypted backup header (expected PWBAK1).");
  }
  const secret = String(passphrase || "");
  if (!secret) {
    throw new Error("BACKUP_ENCRYPTION_KEY is required to decrypt this backup.");
  }
  let offset = ENCRYPTION_MAGIC.length;
  const salt = encryptedBuffer.subarray(offset, offset + SALT_LEN);
  offset += SALT_LEN;
  const iv = encryptedBuffer.subarray(offset, offset + IV_LEN);
  offset += IV_LEN;
  const authTag = encryptedBuffer.subarray(offset, offset + AUTH_TAG_LEN);
  offset += AUTH_TAG_LEN;
  const ciphertext = encryptedBuffer.subarray(offset);

  const key = crypto.scryptSync(secret, salt, SCRYPT_KEY_LEN, SCRYPT_PARAMS);
  const decipher = crypto.createDecipheriv("aes-256-gcm", key, iv);
  decipher.setAuthTag(authTag);
  try {
    return Buffer.concat([decipher.update(ciphertext), decipher.final()]);
  } catch {
    throw new Error("Decryption failed — check that BACKUP_ENCRYPTION_KEY matches the key used to create this backup.");
  }
}

export function buildBackupEnvelope({ projectId, databaseId, createdAt, collections }) {
  const counts = {};
  let totalDocuments = 0;
  for (const [name, docs] of Object.entries(collections)) {
    counts[name] = docs.length;
    totalDocuments += docs.length;
  }
  return {
    formatVersion: BACKUP_FORMAT_VERSION,
    app: "PubWall",
    projectId,
    databaseId,
    createdAt,
    totalDocuments,
    counts,
    collections
  };
}

export function packBackupPayload(envelope, passphrase = "") {
  const jsonBytes = Buffer.from(JSON.stringify(envelope), "utf8");
  const gzipped = zlib.gzipSync(jsonBytes, { level: 9 });
  const encrypted = Boolean(passphrase);
  const outputBuffer = encrypted ? encryptBuffer(gzipped, passphrase) : gzipped;
  const sha256 = crypto.createHash("sha256").update(outputBuffer).digest("hex");
  return {
    outputBuffer,
    encrypted,
    rawJsonBytes: jsonBytes.length,
    gzipBytes: gzipped.length,
    outputBytes: outputBuffer.length,
    sha256
  };
}

export function unpackBackupPayload(fileBuffer, passphrase = "") {
  const isEncrypted =
    fileBuffer.length >= ENCRYPTION_MAGIC.length &&
    fileBuffer.subarray(0, ENCRYPTION_MAGIC.length).equals(ENCRYPTION_MAGIC);
  const gzipped = isEncrypted ? decryptBuffer(fileBuffer, passphrase) : fileBuffer;
  const jsonBytes = zlib.gunzipSync(gzipped);
  const envelope = JSON.parse(jsonBytes.toString("utf8"));
  if (!envelope || envelope.formatVersion !== BACKUP_FORMAT_VERSION || !envelope.collections) {
    throw new Error("Invalid PubWall backup format.");
  }
  return { envelope, wasEncrypted: isEncrypted };
}

async function runBackup() {
  const rawSa = process.env.FIREBASE_SERVICE_ACCOUNT_JSON || "";
  if (!rawSa.trim()) {
    throw new Error("Missing FIREBASE_SERVICE_ACCOUNT_JSON environment variable.");
  }
  let serviceAccount;
  try {
    serviceAccount = JSON.parse(rawSa);
  } catch (err) {
    throw new Error(`Invalid FIREBASE_SERVICE_ACCOUNT_JSON: ${err.message}`);
  }

  const encryptionKey = (process.env.BACKUP_ENCRYPTION_KEY || "").trim();
  const isCi = String(process.env.GITHUB_ACTIONS || "").toLowerCase() === "true";
  if (isCi && !encryptionKey) {
    throw new Error(
      "Missing BACKUP_ENCRYPTION_KEY GitHub Secret. Because GitHub Actions artifacts on public repositories are downloadable by logged-in users, CI backups require BACKUP_ENCRYPTION_KEY (8+ chars) to encrypt private studios, invite codes, and reports with AES-256-GCM."
    );
  }

  const projectId = serviceAccount.project_id || FIREBASE_WEB_CONFIG.projectId;
  const databaseId = process.env.FIRESTORE_DATABASE_ID || FIREBASE_WEB_CONFIG.databaseId;
  const outputDir = path.resolve(process.cwd(), process.env.BACKUP_OUTPUT_DIR || "backup-out");
  const prefix = process.env.BACKUP_PREFIX || "pubwall-firestore";

  console.log(`Starting PubWall Firestore backup for ${projectId} (${databaseId})...`);
  const accessToken = await getGoogleAccessToken(serviceAccount);
  const docsBase = firestoreDocumentsBase(projectId, databaseId);

  const rootCollections = await discoverRootCollections(accessToken, docsBase);
  const collections = {};

  for (const col of rootCollections) {
    const docs = await listCollectionDocuments(accessToken, docsBase, col);
    collections[col] = docs;
    console.log(`  [col] ${col}: ${docs.length} document(s)`);

    const subNames = KNOWN_SUBCOLLECTIONS[col] || [];
    for (const sub of subNames) {
      const subKey = `${col}/*/${sub}`;
      const subDocs = [];
      for (const parentDoc of docs) {
        const fetched = await listCollectionDocuments(accessToken, docsBase, `${parentDoc.path}/${sub}`);
        if (fetched.length > 0) subDocs.push(...fetched);
      }
      collections[subKey] = subDocs;
      console.log(`  [sub] ${subKey}: ${subDocs.length} document(s)`);
    }
  }

  const nowIso = new Date().toISOString();
  const stamp = nowIso.replace(/[:]/g, "").replace(/\..+$/, "Z").replace("T", "_");
  const envelope = buildBackupEnvelope({
    projectId,
    databaseId,
    createdAt: nowIso,
    collections
  });

  const packed = packBackupPayload(envelope, encryptionKey);
  fs.mkdirSync(outputDir, { recursive: true });
  const ext = packed.encrypted ? ".json.gz.enc" : ".json.gz";
  const backupFilename = `${prefix}-${stamp}${ext}`;
  const backupPath = path.join(outputDir, backupFilename);
  fs.writeFileSync(backupPath, packed.outputBuffer);

  // Aggregate non-PII summary file for quick audit & checksum verification
  const summary = {
    formatVersion: BACKUP_FORMAT_VERSION,
    app: "PubWall",
    projectId,
    databaseId,
    createdAt: nowIso,
    filename: backupFilename,
    encrypted: packed.encrypted,
    cipher: packed.encrypted ? "AES-256-GCM (scrypt)" : "none",
    sha256: packed.sha256,
    totalDocuments: envelope.totalDocuments,
    rawJsonBytes: packed.rawJsonBytes,
    compressedBytes: packed.outputBytes,
    counts: envelope.counts
  };
  fs.writeFileSync(path.join(outputDir, "backup-summary.json"), JSON.stringify(summary, null, 2) + "\n");

  console.log(
    `\nBackup complete: ${backupFilename} (${envelope.totalDocuments} docs, ${(packed.outputBytes / 1024).toFixed(1)} KB, encrypted=${packed.encrypted})`
  );

  // Write human-readable table to GitHub Actions Step Summary when running in CI
  if (process.env.GITHUB_STEP_SUMMARY) {
    const rows = Object.entries(envelope.counts)
      .map(([name, count]) => `| \`${name}\` | ${count.toLocaleString("en-US")} |`)
      .join("\n");
    const md = [
      `## PubWall Firestore Backup`,
      `- **Timestamp:** \`${nowIso}\``,
      `- **File:** \`${backupFilename}\` (${(packed.outputBytes / 1024).toFixed(1)} KB, ${packed.encrypted ? "AES-256-GCM encrypted" : "unencrypted"})`,
      `- **SHA-256:** \`${packed.sha256}\``,
      `- **Total documents:** **${envelope.totalDocuments.toLocaleString("en-US")}**`,
      "",
      "| Collection | Documents |",
      "| --- | ---: |",
      rows,
      ""
    ].join("\n");
    fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, md);
  }
}

const isMain = process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isMain) {
  runBackup().catch((err) => {
    console.error("Backup failed:", err.message || err);
    process.exit(1);
  });
}
