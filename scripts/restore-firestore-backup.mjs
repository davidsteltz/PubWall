#!/usr/bin/env node
/**
 * PubWall Firestore Backup Restore Utility (Safe Dry-Run by Default)
 *
 * Restores a `.json.gz.enc` or `.json.gz` backup produced by `scripts/backup-firestore.mjs`
 * back into Firestore with 100% native type fidelity (timestamps, 64-bit ints, doubles, maps).
 *
 * Usage:
 *   # 1. Inspect / verify a backup without writing anything (dry-run default):
 *   BACKUP_ENCRYPTION_KEY="..." node scripts/restore-firestore-backup.mjs path/to/backup.json.gz.enc
 *
 *   # 2. Restore missing documents only (safe — never overwrites newer live documents):
 *   FIREBASE_SERVICE_ACCOUNT_JSON='...' BACKUP_ENCRYPTION_KEY="..." \
 *     node scripts/restore-firestore-backup.mjs path/to/backup.json.gz.enc --apply
 *
 *   # 3. Full disaster-recovery overwrite (or selective collections):
 *   FIREBASE_SERVICE_ACCOUNT_JSON='...' BACKUP_ENCRYPTION_KEY="..." \
 *     node scripts/restore-firestore-backup.mjs path/to/backup.json.gz.enc \
 *       --apply --mode=overwrite --collections=wall_strokes,users
 */

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

import { FIREBASE_WEB_CONFIG } from "../docs/firebase-web-config.js";
import {
  firestoreDocumentsBase,
  getGoogleAccessToken,
  unpackBackupPayload
} from "./backup-firestore.mjs";

const BATCH_SIZE = 200;

function parseArgs(argv) {
  const args = {
    file: "",
    apply: false,
    mode: "skip-existing", // "skip-existing" | "overwrite"
    collections: null // null = all, or Set<string>
  };
  for (const token of argv) {
    if (token === "--apply") {
      args.apply = true;
    } else if (token.startsWith("--mode=")) {
      const m = token.slice("--mode=".length);
      if (m !== "skip-existing" && m !== "overwrite") {
        throw new Error(`Invalid --mode="${m}". Expected "skip-existing" or "overwrite".`);
      }
      args.mode = m;
    } else if (token.startsWith("--collections=")) {
      const list = token
        .slice("--collections=".length)
        .split(",")
        .map((s) => s.trim())
        .filter(Boolean);
      args.collections = new Set(list);
    } else if (!token.startsWith("--") && !args.file) {
      args.file = token;
    } else if (token === "--help" || token === "-h") {
      args.help = true;
    } else {
      throw new Error(`Unknown argument: ${token}`);
    }
  }
  return args;
}

async function postBatchWriteWithRetry(url, accessToken, body, attempt = 1) {
  const res = await fetch(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify(body)
  });
  if (res.ok) return res.json();
  if ((res.status === 429 || res.status >= 500) && attempt < 4) {
    await new Promise((r) => setTimeout(r, 500 * Math.pow(2, attempt - 1)));
    return postBatchWriteWithRetry(url, accessToken, body, attempt + 1);
  }
  const errText = await res.text();
  throw new Error(`Firestore :batchWrite failed (${res.status}): ${errText}`);
}

async function runRestore() {
  const opts = parseArgs(process.argv.slice(2));
  if (opts.help || !opts.file) {
    console.log(
      [
        "Usage:",
        "  node scripts/restore-firestore-backup.mjs <backup.json.gz[.enc]> [--apply] [--mode=skip-existing|overwrite] [--collections=a,b]",
        "",
        "Defaults to --dry-run (reads, decrypts, and verifies backup without writing to Firestore)."
      ].join("\n")
    );
    process.exit(opts.help ? 0 : 1);
  }

  const resolvedFile = path.resolve(process.cwd(), opts.file);
  if (!fs.existsSync(resolvedFile)) {
    throw new Error(`Backup file not found: ${resolvedFile}`);
  }

  const fileBuffer = fs.readFileSync(resolvedFile);
  const encryptionKey = (process.env.BACKUP_ENCRYPTION_KEY || "").trim();
  const { envelope, wasEncrypted } = unpackBackupPayload(fileBuffer, encryptionKey);

  const selectedEntries = Object.entries(envelope.collections).filter(([colName]) => {
    if (!opts.collections) return true;
    return opts.collections.has(colName) || opts.collections.has(colName.split("/")[0]);
  });

  console.log("\nPubWall Backup Verification");
  console.log("===========================");
  console.log(`  Backup timestamp : ${envelope.createdAt}`);
  console.log(`  Source project   : ${envelope.projectId} (${envelope.databaseId})`);
  console.log(`  Encrypted        : ${wasEncrypted ? "yes (AES-256-GCM verified)" : "no"}`);
  console.log(`  Restore mode     : ${opts.apply ? `LIVE APPLY (${opts.mode})` : "DRY RUN (no writes)"}`);
  console.log("");

  const docsToWrite = [];
  for (const [colName, docs] of selectedEntries) {
    console.log(`  - ${colName}: ${docs.length} document(s)`);
    for (const doc of docs) {
      if (doc && typeof doc.path === "string" && doc.path.length > 0) {
        docsToWrite.push(doc);
      }
    }
  }
  console.log(`\nTotal selected documents: ${docsToWrite.length}`);

  if (!opts.apply) {
    console.log("\nDry run succeeded. Re-run with --apply (and FIREBASE_SERVICE_ACCOUNT_JSON) to restore.");
    return;
  }

  const rawSa = process.env.FIREBASE_SERVICE_ACCOUNT_JSON || "";
  if (!rawSa.trim()) {
    throw new Error("Missing FIREBASE_SERVICE_ACCOUNT_JSON environment variable for live restore.");
  }
  const serviceAccount = JSON.parse(rawSa);
  const projectId = serviceAccount.project_id || envelope.projectId || FIREBASE_WEB_CONFIG.projectId;
  const databaseId = process.env.FIRESTORE_DATABASE_ID || envelope.databaseId || FIREBASE_WEB_CONFIG.databaseId;
  const accessToken = await getGoogleAccessToken(serviceAccount);
  const docsBase = firestoreDocumentsBase(projectId, databaseId);
  const resourcePrefix = `projects/${projectId}/databases/${databaseId}/documents`;
  const batchWriteUrl = `${docsBase}:batchWrite`;

  let written = 0;
  let skippedExisting = 0;
  let failed = 0;

  for (let i = 0; i < docsToWrite.length; i += BATCH_SIZE) {
    const slice = docsToWrite.slice(i, i + BATCH_SIZE);
    const writes = slice.map((doc) => {
      const write = {
        update: {
          name: `${resourcePrefix}/${doc.path}`,
          fields: doc.fields || {}
        }
      };
      if (opts.mode === "skip-existing") {
        write.currentDocument = { exists: false };
      }
      return write;
    });

    const resp = await postBatchWriteWithRetry(batchWriteUrl, accessToken, { writes });
    const statuses = resp.status || [];
    for (let j = 0; j < slice.length; j++) {
      const st = statuses[j] || {};
      const code = Number(st.code || 0);
      if (code === 0) {
        written++;
      } else if (code === 6 && opts.mode === "skip-existing") {
        // gRPC code 6 = ALREADY_EXISTS
        skippedExisting++;
      } else {
        failed++;
        console.error(`  [ERR] ${slice[j].path}: code=${code} ${st.message || ""}`);
      }
    }
    console.log(
      `  Progress: ${Math.min(i + slice.length, docsToWrite.length)}/${docsToWrite.length} (written=${written}, skipped=${skippedExisting}, failed=${failed})`
    );
  }

  console.log(`\nRestore finished: written=${written}, skippedExisting=${skippedExisting}, failed=${failed}`);
  if (failed > 0) process.exit(1);
}

const isMain = process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isMain) {
  runRestore().catch((err) => {
    console.error("Restore failed:", err.message || err);
    process.exit(1);
  });
}
