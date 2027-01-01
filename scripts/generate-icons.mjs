#!/usr/bin/env node
/**
 * Generates PubWall favicon PNGs from transparent public/favicon.svg
 * and PWA/Apple touch icons from pubwall-icon-highres_03de4bba.jpeg using ImageMagick.
 */

import fs from "node:fs";
import path from "node:path";
import { execFileSync } from "node:child_process";

const ROOT = process.cwd();
const PUBLIC_DIR = path.join(ROOT, "public");
const DOCS_DIR = path.join(ROOT, "docs");
const HIGHRES_PATH = path.join(PUBLIC_DIR, "assets", "aistudio", "pubwall-icon-highres_03de4bba.jpeg");
const SVG_PATH = path.join(PUBLIC_DIR, "favicon.svg");

function runConvert(args) {
  execFileSync("convert", args, { stdio: "inherit" });
}

console.log("Generating PubWall transparent favicon and solid PWA/touch icons...");

// 1. Write transparent favicon.svg
const svgContent = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">
  <circle cx="256" cy="256" r="238" fill="none" stroke="#B68D40" stroke-width="12" />
  <g transform="translate(0, 4)">
    <rect x="186" y="96" width="140" height="240" rx="70" fill="#E2DDD5" stroke="#231F1C" stroke-width="6" stroke-linejoin="round"/>
    <path d="M 186 316 h 140 v 30 c 0 10 -10 18 -20 18 h -100 c -10 0 -20 -8 -20 -18 z" fill="#231F1C" />
    <rect x="184" y="328" width="144" height="16" fill="#B68D40" stroke="#231F1C" stroke-width="3" />
    <path d="M 206 364 h 100 l 18 36 c 4 8 -2 16 -10 16 h -108 c -8 0 -14 -8 -10 -16 z" fill="#231F1C" />
    <path d="M 232 416 h 48 l 10 24 c 2 6 -2 12 -8 12 h -44 c -6 0 -10 -6 -8 -12 z" fill="#1C1815" />
    <path d="M 256 452 c 30 0 70 16 90 28 c -20 16 -60 20 -95 10 c -25 -8 -45 -18 -65 -24 c 20 -10 50 -14 70 -14 z" fill="#1C1815" />
  </g>
</svg>`;
fs.writeFileSync(SVG_PATH, svgContent, "utf8");
fs.writeFileSync(path.join(DOCS_DIR, "favicon.svg"), svgContent, "utf8");
console.log("Written transparent favicon.svg");

// 2. favicon-32.png (32x32 transparent) from transparent SVG
const f32Public = path.join(PUBLIC_DIR, "favicon-32.png");
const f32Docs = path.join(DOCS_DIR, "favicon-32.png");
runConvert([SVG_PATH, "-resize", "32x32", f32Public]);
fs.copyFileSync(f32Public, f32Docs);
console.log("Generated transparent favicon-32.png");

// 3. favicon.png (192x192 transparent) from transparent SVG
const faviconPngPublic = path.join(PUBLIC_DIR, "favicon.png");
const faviconPngDocs = path.join(DOCS_DIR, "favicon.png");
runConvert([SVG_PATH, "-resize", "192x192", faviconPngPublic]);
fs.copyFileSync(faviconPngPublic, faviconPngDocs);
console.log("Generated transparent favicon.png");

// 4. icon-192.png (192x192 solid PWA icon)
const icon192Public = path.join(PUBLIC_DIR, "icon-192.png");
const icon192Docs = path.join(DOCS_DIR, "icon-192.png");
runConvert([HIGHRES_PATH, "-resize", "192x192", icon192Public]);
fs.copyFileSync(icon192Public, icon192Docs);
console.log("Generated solid icon-192.png");

// 5. icon-512.png (512x512 solid PWA icon)
const icon512Public = path.join(PUBLIC_DIR, "icon-512.png");
const icon512Docs = path.join(DOCS_DIR, "icon-512.png");
runConvert([HIGHRES_PATH, "-resize", "512x512", icon512Public]);
fs.copyFileSync(icon512Public, icon512Docs);
console.log("Generated solid icon-512.png");

// 6. icon-512-maskable.png (512x512 maskable with 80% safe zone on #EFEAE0)
const maskablePublic = path.join(PUBLIC_DIR, "icon-512-maskable.png");
const maskableDocs = path.join(DOCS_DIR, "icon-512-maskable.png");
const tempInner512 = path.join(PUBLIC_DIR, "temp_inner_512.png");
runConvert([HIGHRES_PATH, "-resize", "410x410", tempInner512]);
runConvert([
  "-size", "512x512", "xc:#EFEAE0",
  tempInner512,
  "-geometry", "+51+51",
  "-composite",
  maskablePublic
]);
try { fs.unlinkSync(tempInner512); } catch {}
fs.copyFileSync(maskablePublic, maskableDocs);
console.log("Generated icon-512-maskable.png");

// 7. apple-touch-icon.png (180x180 solid #EFEAE0 background, zero transparency)
const applePublic = path.join(PUBLIC_DIR, "apple-touch-icon.png");
const appleDocs = path.join(DOCS_DIR, "apple-touch-icon.png");
const tempInner180 = path.join(PUBLIC_DIR, "temp_inner_180.png");
runConvert([HIGHRES_PATH, "-resize", "150x150", tempInner180]);
runConvert([
  "-size", "180x180", "xc:#EFEAE0",
  tempInner180,
  "-geometry", "+15+15",
  "-composite",
  applePublic
]);
try { fs.unlinkSync(tempInner180); } catch {}
fs.copyFileSync(applePublic, appleDocs);
console.log("Generated apple-touch-icon.png");

console.log("All icons and transparent favicons generated successfully!");
