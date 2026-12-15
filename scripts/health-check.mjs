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

// 10. Web ES module import/export integrity & undefined bare function call check
{
  const webJsFiles = listFiles(path.join(ROOT, "docs"), [".js"]);
  const exportMap = new Map();
  for (const file of webJsFiles) {
    const src = fs.readFileSync(file, "utf8");
    const exps = new Set();
    for (const m of src.matchAll(/\bexport\s+(?:async\s+)?(?:function|const|let|var|class)\s+([A-Za-z_$][\w$]*)/g)) {
      exps.add(m[1]);
    }
    for (const m of src.matchAll(/\bexport\s*\{([^}]+)\}/g)) {
      for (const part of m[1].split(",")) {
        const clean = part.trim().split(/\s+as\s+/).pop().trim();
        if (clean) exps.add(clean);
      }
    }
    exportMap.set(path.basename(file), exps);
  }
  const importIssues = [];
  for (const file of webJsFiles) {
    const src = fs.readFileSync(file, "utf8");
    for (const m of src.matchAll(/\bimport\s*\{([^}]+)\}\s*from\s*["']\.\/([^"'?]+)(?:\?[^"']*)?["']/g)) {
      const target = m[2];
      const exps = exportMap.get(target);
      if (!exps) {
        importIssues.push(`${path.basename(file)} imports missing ./${target}`);
        continue;
      }
      for (const part of m[1].split(",")) {
        const sym = part.trim().split(/\s+as\s+/)[0].trim();
        if (sym && !exps.has(sym)) {
          importIssues.push(`${path.basename(file)} imports missing ${sym} from ./${target}`);
        }
      }
    }
  }
  if (importIssues.length > 0) {
    fail("Broken ES module imports in docs/", importIssues.join("; "));
  } else {
    pass(`All ES module imports/exports resolve across ${webJsFiles.length} web module(s)`);
  }

  const BUILTIN_CALLS = new Set([
    "Object","Array","String","Number","Boolean","Symbol","BigInt","Function","Math","Date","RegExp","Error","TypeError","RangeError","SyntaxError","ReferenceError","Map","Set","WeakMap","WeakSet","Promise","Proxy","Reflect","JSON","Intl","ArrayBuffer","SharedArrayBuffer","DataView","Int8Array","Uint8Array","Uint8ClampedArray","Int16Array","Uint16Array","Int32Array","Uint32Array","Float32Array","Float64Array",
    "parseInt","parseFloat","isNaN","isFinite","encodeURI","decodeURI","encodeURIComponent","decodeURIComponent","structuredClone","atob","btoa","queueMicrotask","TextEncoder","TextDecoder",
    "setTimeout","clearTimeout","setInterval","clearInterval","requestAnimationFrame","cancelAnimationFrame","requestIdleCallback","cancelIdleCallback",
    "fetch","Headers","Request","Response","URL","URLSearchParams","Blob","File","FileReader","FormData","AbortController","AbortSignal",
    "Image","Audio","AudioContext","webkitAudioContext","OfflineAudioContext","OffscreenCanvas","Path2D","ImageData","DOMMatrix","DOMRect","Event","CustomEvent","PointerEvent","MouseEvent","TouchEvent","KeyboardEvent","WheelEvent","ResizeObserver","IntersectionObserver","MutationObserver",
    "getComputedStyle","matchMedia","alert","confirm","prompt","open","close","print","scrollTo","scrollBy","createImageBitmap","reportError","import","super"
  ]);
  const JS_KEYWORDS = new Set([
    "if","else","for","while","do","switch","case","default","break","continue","return","throw","try","catch","finally",
    "function","class","extends","new","delete","typeof","void","in","instanceof","of","await","yield","async","get","set","static","constructor"
  ]);
  const stripNonCode = (src) => {
    let out = "";
    let i = 0;
    const n = src.length;
    const tplStack = [];
    while (i < n) {
      const ch = src[i], next = src[i + 1];
      if (ch === "/" && next === "/") { while (i < n && src[i] !== "\n") { out += " "; i++; } continue; }
      if (ch === "/" && next === "*") {
        out += "  "; i += 2;
        while (i < n && !(src[i] === "*" && src[i + 1] === "/")) { out += src[i] === "\n" ? "\n" : " "; i++; }
        if (i < n) { out += "  "; i += 2; }
        continue;
      }
      if (ch === "\"" || ch === "'") {
        const q = ch; out += " "; i++;
        while (i < n && src[i] !== q) {
          if (src[i] === "\\") { out += "  "; i += 2; continue; }
          out += src[i] === "\n" ? "\n" : " "; i++;
        }
        if (i < n) { out += " "; i++; }
        continue;
      }
      if (ch === "`") {
        out += " "; i++;
        while (i < n && src[i] !== "`") {
          if (src[i] === "\\") { out += "  "; i += 2; continue; }
          if (src[i] === "$" && src[i + 1] === "{") { out += "  "; i += 2; tplStack.push(0); break; }
          out += src[i] === "\n" ? "\n" : " "; i++;
        }
        if (i < n && src[i] === "`") { out += " "; i++; }
        continue;
      }
      if (tplStack.length > 0) {
        if (ch === "{") tplStack[tplStack.length - 1]++;
        else if (ch === "}") {
          if (tplStack[tplStack.length - 1] === 0) {
            tplStack.pop(); out += " "; i++;
            while (i < n && src[i] !== "`") {
              if (src[i] === "\\") { out += "  "; i += 2; continue; }
              if (src[i] === "$" && src[i + 1] === "{") { out += "  "; i += 2; tplStack.push(0); break; }
              out += src[i] === "\n" ? "\n" : " "; i++;
            }
            if (i < n && src[i] === "`") { out += " "; i++; }
            continue;
          } else tplStack[tplStack.length - 1]--;
        }
      }
      if (ch === "/") {
        const prev = out.trimEnd();
        const lastChar = prev[prev.length - 1] || "";
        const prevWord = (prev.match(/[A-Za-z_$][\w$]*$/) || [""])[0];
        if (!lastChar || "(=,[!:?&|;{}~+-*%^<>".includes(lastChar) || ["return","case","throw","in","of","typeof","void","delete","await","yield"].includes(prevWord)) {
          out += " "; i++;
          let inClass = false;
          while (i < n && (inClass || src[i] !== "/") && src[i] !== "\n") {
            if (src[i] === "\\") { out += "  "; i += 2; continue; }
            if (src[i] === "[") inClass = true;
            else if (src[i] === "]") inClass = false;
            out += " "; i++;
          }
          if (i < n && src[i] === "/") { out += " "; i++; while (i < n && /[a-z]/i.test(src[i])) { out += " "; i++; } }
          continue;
        }
      }
      out += ch; i++;
    }
    return out;
  };
  const undefCalls = [];
  for (const file of webJsFiles) {
    const clean = stripNonCode(fs.readFileSync(file, "utf8"));
    const declared = new Set(BUILTIN_CALLS);
    for (const m of clean.matchAll(/\bfunction\s*\*?\s*([A-Za-z_$][\w$]*)/g)) declared.add(m[1]);
    for (const m of clean.matchAll(/\bclass\s+([A-Za-z_$][\w$]*)/g)) declared.add(m[1]);
    for (const m of clean.matchAll(/\b(?:const|let|var)\s+([A-Za-z_$][\w$]*|\{[^;]*?\}|\[[^;]*?\])/g)) {
      for (const id of m[1].matchAll(/[A-Za-z_$][\w$]*/g)) declared.add(id[0]);
    }
    for (const m of clean.matchAll(/\bimport\s+([\s\S]*?)\s+from\b/g)) {
      for (const id of m[1].matchAll(/[A-Za-z_$][\w$]*/g)) declared.add(id[0]);
    }
    for (const m of clean.matchAll(/(?:\bfunction\s*\*?\s*[A-Za-z_$]?[\w$]*|^\s{2,4}(?:async\s+|static\s+|get\s+|set\s+)?[A-Za-z_$][\w$]*)\s*\(([^;\n{}]*)\)\s*\{/gm)) {
      for (const id of m[1].matchAll(/[A-Za-z_$][\w$]*/g)) declared.add(id[0]);
    }
    for (const m of clean.matchAll(/\(([^()}{;\n]*)\)\s*=>/g)) {
      for (const id of m[1].matchAll(/[A-Za-z_$][\w$]*/g)) declared.add(id[0]);
    }
    for (const m of clean.matchAll(/\b([A-Za-z_$][\w$]*)\s*=>/g)) declared.add(m[1]);

    const lines = clean.split("\n");
    for (let ln = 0; ln < lines.length; ln++) {
      const line = lines[ln];
      for (const m of line.matchAll(/(?<![.\w$])([A-Za-z_$][\w$]*)\s*\(/g)) {
        const name = m[1];
        if (JS_KEYWORDS.has(name) || declared.has(name)) continue;
        const before = line.slice(0, m.index).trimEnd();
        if (before.endsWith(".") || before.endsWith("?.") || /\b(?:function|async|get|set)\s*$/.test(before)) continue;
        const after = line.slice(m.index + name.length);
        if (/^\s*\([^;\n{}]*\)\s*\{/.test(after)) continue;
        undefCalls.push(`${path.basename(file)}:${ln + 1} ${name}()`);
      }
    }
  }
  if (undefCalls.length > 0) {
    fail("Undefined function call(s) in docs/", undefCalls.join(", "));
  } else {
    pass(`No undefined bare function calls across ${webJsFiles.length} web module(s)`);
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
