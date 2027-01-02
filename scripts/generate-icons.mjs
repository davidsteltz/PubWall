#!/usr/bin/env node
/**
 * Generates PubWall PWA and Apple touch icons from pubwall-icon-highres_03de4bba.jpeg
 * using ImageMagick. Browser tab favicons (docs/favicon.png, docs/favicon-32.png) are
 * intentionally left untouched.
 */

import fs from "node:fs";
import path from "node:path";
import { execFileSync } from "node:child_process";

const ROOT = process.cwd();
const PUBLIC_DIR = path.join(ROOT, "public");
const DOCS_DIR = path.join(ROOT, "docs");
const HIGHRES_PATH = path.join(PUBLIC_DIR, "assets", "aistudio", "pubwall-icon-highres_03de4bba.jpeg");

function runConvert(args) {
  execFileSync("convert", args, { stdio: "inherit" });
}

console.log("Generating PubWall solid PWA/touch icons (leaving browser favicon untouched)...");

// 1. icon-192.png (192x192 solid PWA icon)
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
