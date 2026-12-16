import fs from "fs";
import path from "path";
import { fileURLToPath } from "url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const distDir = path.join(__dirname, "dist");

fs.mkdirSync(distDir, { recursive: true });
const staticAssets = [
  "index.html",
  "sw.js",
  "ads.js",
  "logo.jpg",
  "favicon.png",
  "manifest.webmanifest",
  "pwa-192x192.png",
  "pwa-512x512.png",
  "pwa-maskable-512x512.png",
  "apple-touch-icon.png"
];

for (const asset of staticAssets) {
  fs.copyFileSync(path.join(__dirname, asset), path.join(distDir, asset));
}

console.log(`Build complete: ${staticAssets.map((a) => `dist/${a}`).join(", ")}`);
