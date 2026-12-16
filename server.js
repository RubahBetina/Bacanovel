import express from "express";
import path from "path";
import { fileURLToPath } from "url";
import { handleFeedRequest, handleChapterRequest, handleAuthRequest } from "./api/_lib/contentGuard.js";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const app = express();
const PORT = Number(process.env.PORT) || 3000;

app.use(express.json({ limit: "64kb" }));

app.get("/api/feed", handleFeedRequest);
app.post("/api/chapter", handleChapterRequest);
app.post("/api/auth", handleAuthRequest);

app.get("/api/env.js", (_req, res) => {
  const env = {};
  const publicKeys = [
    "FEED_ENDPOINT_URL",
    "COMMENTS_ENDPOINT_URL",
    "ADS_ENDPOINT_URL",
    "AD_HOME_BELOW_HERO_HTML",
    "AD_ABOVE_FOOTER_HTML",
    "AD_DETAIL_SPONSOR_URL"
  ];
  for (const key of publicKeys) {
    const val = process.env[key];
    if (typeof val === "string" && val.trim() !== "") {
      env[key] = val.trim();
    }
  }
  res.setHeader("Content-Type", "application/javascript; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  return res.send(`window.__ENV__ = ${JSON.stringify(env)};`);
});

const DEFAULT_ADS_ENDPOINT =
  "https://script.google.com/macros/s/AKfycbxxnikYhbke-G9sW-aHwfJ-js-gKpilxWH7z5dxeg9tw7IxX-8Xvg3p6MF2-TuR0dxJkQ/exec";
const FALLBACK_AD_LINKS = [
  "https://asiafilm.org/4/c2493a8091a220764d99578b5aa6d451",
  "https://asiafilm.org/4/accd646de0eb0026d91d417f46c3584e",
  "https://auctionr.org/4/2aa3e03af5818e581d3e493cde244ef9",
  "https://asiafilm.org/4/519eeb59a1468285ae8891a92ac95945"
];

function extractAdUrlFromAppsScriptBody(rawText) {
  const text = String(rawText || "");
  try {
    const parsed = JSON.parse(text);
    if (parsed && typeof parsed.url === "string" && /^https?:\/\//i.test(parsed.url)) {
      return parsed.url.trim();
    }
  } catch (_err) {}

  const decoded = text
    .replace(/\\x([0-9a-fA-F]{2})/g, (_m, hex) => String.fromCharCode(parseInt(hex, 16)))
    .replace(/\\u([0-9a-fA-F]{4})/g, (_m, hex) => String.fromCharCode(parseInt(hex, 16)))
    .replace(/\\\//g, "/")
    .replace(/\\"/g, '"')
    .replace(/\\'/g, "'");

  const metaMatch = decoded.match(/content=["']\d+;\s*url=(https?:\/\/[^"'\s>]+)["']/i);
  if (metaMatch && metaMatch[1]) return metaMatch[1].trim();

  const jsMatch = decoded.match(/location\.replace\(\s*["'](https?:\/\/[^"']+)["']\s*\)/i);
  if (jsMatch && jsMatch[1]) return jsMatch[1].trim();

  const hrefMatch = decoded.match(/<a\s+[^>]*href=["'](https?:\/\/[^"']+)["'][^>]*rel=["'][^"']*nofollow/i);
  if (hrefMatch && hrefMatch[1]) return hrefMatch[1].trim();

  return "";
}

async function handleSponsorRedirect(req, res) {
  const endpoint = String(process.env.ADS_ENDPOINT_URL || DEFAULT_ADS_ENDPOINT).trim();
  const rawSlot = (req.query && (req.query.s ?? req.query.slot)) || 0;
  const slot = Math.abs(Number(rawSlot) || 0);
  const wantJson = String((req.query && (req.query.format ?? req.query.json)) || "") === "1" ||
    String((req.query && req.query.format) || "").toLowerCase() === "json";
  let targetUrl = "";

  if (endpoint) {
    const controller = typeof AbortController !== "undefined" ? new AbortController() : null;
    const timer = controller ? setTimeout(() => controller.abort(), 1800) : null;
    try {
      const sep = endpoint.includes("?") ? "&" : "?";
      const upstream = await fetch(`${endpoint}${sep}action=goAd`, {
        headers: { Accept: "text/html,application/json" },
        signal: controller ? controller.signal : undefined
      });
      if (upstream.ok) {
        const body = await upstream.text();
        targetUrl = extractAdUrlFromAppsScriptBody(body);
      }
    } catch (_err) {
    } finally {
      if (timer) clearTimeout(timer);
    }
  }

  if (!targetUrl || !/^https?:\/\//i.test(targetUrl)) {
    targetUrl = FALLBACK_AD_LINKS[slot % FALLBACK_AD_LINKS.length];
  }

  res.setHeader("Cache-Control", "no-store");
  if (wantJson) {
    return res.status(200).json({ ok: true, url: targetUrl });
  }
  return res.redirect(302, targetUrl);
}

app.get("/api/go-ad", handleSponsorRedirect);
app.get("/api/rec", handleSponsorRedirect);

app.get("/ads.js", (_req, res) => {
  res.setHeader("Content-Type", "application/javascript; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  return res.send("window.__kb_net_ok = 1;\n");
});

app.get("/sw.js", (_req, res) => {
  res.setHeader("Content-Type", "application/javascript; charset=utf-8");
  res.setHeader("Service-Worker-Allowed", "/");
  res.setHeader("Cache-Control", "no-store");
  return res.sendFile(path.join(__dirname, "sw.js"));
});

app.get("/manifest.webmanifest", (_req, res) => {
  res.setHeader("Content-Type", "application/manifest+json; charset=utf-8");
  res.setHeader("Cache-Control", "public, max-age=3600");
  return res.sendFile(path.join(__dirname, "manifest.webmanifest"));
});

app.use(express.static(__dirname));

app.use((_req, res) => {
  res.sendFile(path.join(__dirname, "index.html"));
});

app.listen(PORT, "0.0.0.0", () => {
  console.log(`Server running on http://0.0.0.0:${PORT}`);
});
