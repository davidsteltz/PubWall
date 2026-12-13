#!/usr/bin/env node
/**
 * PubWall Automated Health Check
 * Runs on every push/PR in GitHub Actions (and locally via `node scripts/health-check.mjs`).
 * Checks:
 *  1. JS/MJS syntax validity across docs/ and scripts/
 *  2. Web static DOM ID references (docs/app.js top-level bindings vs docs/index.html)
 *  3. Studio surface-tone schema consistency across docs/app.js & docs/renderer.js
 *  4. Basic HTML accessibility invariants in docs/index.html
 *  5. Web/Android version parity (docs/version.js vs app/build.gradle.kts)
 *  6. Firebase/Auth safety invariants (no anonymous auth, email auth confined to docs/cloud-sync.js, no default Firestore singleton)
 *  7. Firestore rules structural balance
 *  8. App name parity (strings.xml vs metadata.json)
 *  9. CSS custom property integrity in docs/styles.css
 */

import fs from "node:fs";
import path from "node:path";
import { execFileSync } from "node:child_process";

const ROOT = process.cwd();
const failures = [];
const warnings = [];

function pass(label) {
  console.log(`  [PASS] ${label}`);
}

function fail(label, detail) {
  console.error(`  [FAIL] ${label}${detail ? `: ${detail}` : ""}`);
  failures.push(`${label}${detail ? `: ${detail}` : ""}`);
}

function warn(label, detail) {
  console.warn(`  [WARN] ${label}${detail ? `: ${detail}` : ""}`);
  warnings.push(`${label}${detail ? `: ${detail}` : ""}`);
}

function listFiles(dir, exts) {
  const results = [];
  if (!fs.existsSync(dir)) return results;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      if (entry.name === "node_modules" || entry.name === "build" || entry.name === ".gradle" || entry.name === "archive") {
        continue;
      }
      results.push(...listFiles(full, exts));
    } else if (exts.some((ext) => entry.name.endsWith(ext))) {
      results.push(full);
    }
  }
  return results;
}

console.log("\nPubWall Automated Health Check\n" + "=".repeat(36));

// 1. JS / MJS syntax checks
const jsFiles = [
  ...listFiles(path.join(ROOT, "docs"), [".js", ".mjs"]),
  ...listFiles(path.join(ROOT, "scripts"), [".js", ".mjs"])
];
let syntaxOk = true;
for (const file of jsFiles) {
  try {
    if (file.endsWith(".mjs")) {
      execFileSync(process.execPath, ["--check", file], { stdio: "pipe" });
    } else {
      execFileSync(process.execPath, ["--input-type=module", "--check"], {
        input: fs.readFileSync(file, "utf8"),
        stdio: ["pipe", "pipe", "pipe"]
      });
    }
  } catch (err) {
    syntaxOk = false;
    fail(`JS syntax error in ${path.relative(ROOT, file)}`, err.stderr?.toString().trim() || err.message);
  }
}
if (syntaxOk) pass(`JavaScript syntax valid across ${jsFiles.length} file(s)`);

// 2. Web DOM ID integrity (top-level static getElementById calls in docs/app.js vs docs/index.html)
const indexHtmlPath = path.join(ROOT, "docs", "index.html");
const appJsPath = path.join(ROOT, "docs", "app.js");
const indexHtml = fs.readFileSync(indexHtmlPath, "utf8");
const appJs = fs.readFileSync(appJsPath, "utf8");

const htmlIds = new Set();
for (const m of indexHtml.matchAll(/\bid="([^"]+)"/g)) {
  htmlIds.add(m[1]);
}

const missingStaticIds = [];
for (const m of appJs.matchAll(/^const\s+\w+\s*=\s*document\.getElementById\("([^"]+)"\);/gm)) {
  const id = m[1];
  if (!htmlIds.has(id)) missingStaticIds.push(id);
}
if (missingStaticIds.length > 0) {
  fail("Missing static DOM IDs in docs/index.html", missingStaticIds.join(", "));
} else {
  pass("All static DOM element bindings in docs/app.js exist in docs/index.html");
}

// Check script cache-busting target exists
const scriptMatch = indexHtml.match(/<script[^>]+src="\.\/([^"?]+)(?:\?[^"]*)?"/);
if (!scriptMatch || !fs.existsSync(path.join(ROOT, "docs", scriptMatch[1]))) {
  fail("Entry script missing in docs/index.html", scriptMatch ? scriptMatch[1] : "no module script tag found");
} else {
  pass(`Entry script docs/${scriptMatch[1]} exists`);
}

// 3. Studio surface tone property consistency
const rendererJs = fs.readFileSync(path.join(ROOT, "docs", "renderer.js"), "utf8");
const badToneProps = [];
for (const prop of ["bgCenter", "bgEdge"]) {
  if (appJs.includes(`.${prop}`)) badToneProps.push(prop);
}
if (badToneProps.length > 0) {
  fail("Deprecated surface-tone property referenced in docs/app.js", badToneProps.join(", "));
} else if (!rendererJs.includes("STUDIO_SURFACE_TONES") || !rendererJs.includes("bgHex")) {
  fail("STUDIO_SURFACE_TONES schema check failed in docs/renderer.js");
} else {
  pass("Studio surface-tone properties consistent between renderer.js and app.js");
}

// 4. HTML Accessibility invariants
const a11yIssues = [];
if (!/<html[^>]*\blang="[a-z-]+"/i.test(indexHtml)) {
  a11yIssues.push("<html> missing lang attribute");
}
if (!/<title>[^<]+<\/title>/i.test(indexHtml)) {
  a11yIssues.push("Missing <title>");
}
if (/user-scalable\s*=\s*no|maximum-scale\s*=\s*1(\.0)?\b/i.test(indexHtml)) {
  a11yIssues.push("Viewport meta disables pinch-to-zoom");
}
// Ensure icon-only buttons in index.html have aria-label or text
for (const m of indexHtml.matchAll(/<button\b([^>]*)>([\s\S]*?)<\/button>/gi)) {
  const attrs = m[1];
  const inner = m[2].replace(/<svg[\s\S]*?<\/svg>/gi, "").replace(/<[^>]+>/g, "").trim();
  const hasAriaLabel = /\baria-label="[^"]+"/i.test(attrs);
  if (!inner && !hasAriaLabel) {
    a11yIssues.push(`Button without visible text or aria-label: <button${attrs.slice(0, 60)}>`);
  }
}
if (a11yIssues.length > 0) {
  fail("Accessibility check failed in docs/index.html", a11yIssues.join("; "));
} else {
  pass("HTML accessibility invariants passed in docs/index.html");
}

// 5. Web / Android version parity
const gradleKts = fs.readFileSync(path.join(ROOT, "app", "build.gradle.kts"), "utf8");
const versionJs = fs.readFileSync(path.join(ROOT, "docs", "version.js"), "utf8");
const gCode = gradleKts.match(/versionCode\s*=\s*(\d+)/)?.[1];
const gName = gradleKts.match(/versionName\s*=\s*"([^"]+)"/)?.[1];
const wCode = versionJs.match(/APP_VERSION_CODE\s*=\s*(\d+)/)?.[1];
const wName = versionJs.match(/APP_VERSION_NAME\s*=\s*"([^"]+)"/)?.[1];
if (!gCode || !gName || gCode !== wCode || gName !== wName) {
  fail("Web/Android version mismatch", `Gradle=${gName}(${gCode}) vs docs/version.js=${wName}(${wCode})`);
} else {
  pass(`Web and Android versions in sync (v${gName}, code ${gCode})`);
}

// 6. Firebase & Auth safety checks
const codeFiles = [
  ...listFiles(path.join(ROOT, "app", "src", "main", "java"), [".kt"]),
  ...listFiles(path.join(ROOT, "docs"), [".js"])
];
const forbiddenPatterns = [
  { regex: /\bsignInAnonymously\b/, label: "signInAnonymously() is forbidden" },
  {
    regex: /\bsignInWithEmailAndPassword\b/,
    label: "signInWithEmailAndPassword() is only permitted inside docs/cloud-sync.js",
    allowedFiles: new Set(["docs/cloud-sync.js"])
  },
  { regex: /FirebaseFirestore\.getInstance\(\)/, label: "FirebaseFirestore.getInstance() default DB call is forbidden" }
];
const safetyHits = [];
for (const file of codeFiles) {
  const relPath = path.relative(ROOT, file).replace(/\\/g, "/");
  const src = fs.readFileSync(file, "utf8");
  for (const rule of forbiddenPatterns) {
    if (rule.allowedFiles?.has(relPath)) continue;
    if (rule.regex.test(src)) {
      safetyHits.push(`${relPath} (${rule.label})`);
    }
  }
}
if (safetyHits.length > 0) {
  fail("Firebase/Auth safety violation", safetyHits.join("; "));
} else {
  pass("Firebase & Auth safety invariants clean across Android and Web");
}

// 7. Firestore rules structural sanity
const rulesPath = path.join(ROOT, "firestore.rules");
if (!fs.existsSync(rulesPath)) {
  fail("firestore.rules missing");
} else {
  const rules = fs.readFileSync(rulesPath, "utf8");
  const opens = (rules.match(/\{/g) || []).length;
  const closes = (rules.match(/\}/g) || []).length;
  if (!rules.includes("rules_version = '2';") || !rules.includes("service cloud.firestore")) {
    fail("firestore.rules missing required header");
  } else if (opens !== closes) {
    fail("firestore.rules brace mismatch", `{=${opens} vs }=${closes}`);
  } else {
    pass(`firestore.rules structurally balanced (${opens} blocks)`);
  }
}

// 8. App name parity (strings.xml vs metadata.json)
const stringsXmlPath = path.join(ROOT, "app", "src", "main", "res", "values", "strings.xml");
const metadataPath = path.join(ROOT, "metadata.json");
if (fs.existsSync(stringsXmlPath) && fs.existsSync(metadataPath)) {
  const stringsXml = fs.readFileSync(stringsXmlPath, "utf8");
  const metadata = JSON.parse(fs.readFileSync(metadataPath, "utf8"));
  const xmlAppName = stringsXml.match(/<string\s+name="app_name">([^<]+)<\/string>/)?.[1];
  if (!xmlAppName || xmlAppName !== metadata.name) {
    fail("App name mismatch", `strings.xml="${xmlAppName}" vs metadata.json="${metadata.name}"`);
  } else {
    pass(`Android app_name & metadata.json in sync ("${xmlAppName}")`);
  }
}

// 9. CSS custom property integrity in docs/styles.css (prevents silent dropped borders/backgrounds)
const stylesCssPath = path.join(ROOT, "docs", "styles.css");
if (fs.existsSync(stylesCssPath)) {
  const stylesCss = fs.readFileSync(stylesCssPath, "utf8");
  const definedVars = new Set();
  for (const m of stylesCss.matchAll(/(--[a-zA-Z0-9_-]+)\s*:/g)) {
    definedVars.add(m[1]);
  }
  const missingVars = new Set();
  for (const m of stylesCss.matchAll(/var\(\s*(--[a-zA-Z0-9_-]+)\s*\)/g)) {
    if (!definedVars.has(m[1])) missingVars.add(m[1]);
  }
  if (missingVars.size > 0) {
    fail("Undefined CSS custom properties in docs/styles.css", [...missingVars].join(", "));
  } else {
    pass(`All CSS custom properties in docs/styles.css resolve (${definedVars.size} defined)`);
  }
}

console.log("");
if (warnings.length > 0) {
  console.log(`Completed with ${warnings.length} warning(s).`);
}
if (failures.length > 0) {
  console.error(`Health check FAILED with ${failures.length} issue(s).`);
  process.exit(1);
}
console.log("All PubWall health checks passed!");
