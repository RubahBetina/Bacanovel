import fs from "fs";
import path from "path";
import { fileURLToPath } from "url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const distDir = path.join(__dirname, "dist");

fs.mkdirSync(distDir, { recursive: true });
fs.copyFileSync(path.join(__dirname, "index.html"), path.join(distDir, "index.html"));
fs.copyFileSync(path.join(__dirname, "sw.js"), path.join(distDir, "sw.js"));
fs.copyFileSync(path.join(__dirname, "ads.js"), path.join(distDir, "ads.js"));
fs.copyFileSync(path.join(__dirname, "logo.jpg"), path.join(distDir, "logo.jpg"));
fs.copyFileSync(path.join(__dirname, "favicon.png"), path.join(distDir, "favicon.png"));

console.log("Build complete: dist/index.html, dist/sw.js, dist/ads.js, dist/logo.jpg, dist/favicon.png");
