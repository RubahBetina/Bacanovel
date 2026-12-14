import express from "express";
import path from "path";
import { fileURLToPath } from "url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const app = express();
const PORT = Number(process.env.PORT) || 3000;
const DEFAULT_FEED_BASE = Buffer.from(
  "aHR0cHM6Ly9iYWNhbm92ZWxrdWRvbmdhaC5ibG9nc3BvdC5jb20=",
  "base64"
).toString("utf8");

app.get("/api/feed", async (_req, res) => {
  const baseUrl = String(process.env.BLOGGER_FEED_URL || DEFAULT_FEED_BASE).replace(/\/+$/, "");
  if (!baseUrl) {
    return res.status(404).json({ error: "Feed not configured" });
  }
  try {
    const pageSize = 150;
    const maxPages = 20;
    const seenIds = new Set();
    const allEntries = [];
    let rootFeed = null;

    for (let page = 0; page < maxPages; page++) {
      const startIndex = page * pageSize + 1;
      const url = `${baseUrl}/feeds/posts/default?alt=json&max-results=${pageSize}&start-index=${startIndex}`;
      const upstream = await fetch(url, {
        headers: { Accept: "application/json" }
      });
      if (!upstream.ok) {
        if (page === 0) {
          return res.status(502).json({ error: "Upstream feed error" });
        }
        break;
      }
      const data = await upstream.json();
      const feed = data && data.feed;
      if (!rootFeed && feed) {
        rootFeed = { ...feed };
      }
      const entries = (feed && Array.isArray(feed.entry) && feed.entry) || [];
      for (const entry of entries) {
        const id = (entry && entry.id && entry.id.$t) || "";
        if (id && seenIds.has(id)) continue;
        if (id) seenIds.add(id);
        allEntries.push(entry);
      }
      if (entries.length < pageSize) {
        break;
      }
    }

    res.setHeader("Cache-Control", "no-store");
    return res.json({
      feed: {
        ...(rootFeed || {}),
        entry: allEntries
      }
    });
  } catch (_err) {
    return res.status(502).json({ error: "Failed to load feed" });
  }
});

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
  let targetUrl = "";

  if (endpoint) {
    try {
      const sep = endpoint.includes("?") ? "&" : "?";
      const upstream = await fetch(`${endpoint}${sep}action=goAd`, {
        headers: { Accept: "text/html,application/json" }
      });
      if (upstream.ok) {
        const body = await upstream.text();
        targetUrl = extractAdUrlFromAppsScriptBody(body);
      }
    } catch (_err) {}
  }

  if (!targetUrl || !/^https?:\/\//i.test(targetUrl)) {
    targetUrl = FALLBACK_AD_LINKS[slot % FALLBACK_AD_LINKS.length];
  }

  res.setHeader("Cache-Control", "no-store");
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

app.use(express.static(__dirname));

app.use((_req, res) => {
  res.sendFile(path.join(__dirname, "index.html"));
});

app.listen(PORT, "0.0.0.0", () => {
  console.log(`Server running on http://0.0.0.0:${PORT}`);
});
