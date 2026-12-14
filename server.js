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
    const upstream = await fetch(`${baseUrl}/feeds/posts/default?alt=json&max-results=100`, {
      headers: { Accept: "application/json" }
    });
    if (!upstream.ok) {
      return res.status(502).json({ error: "Upstream feed error" });
    }
    const data = await upstream.json();
    res.setHeader("Cache-Control", "no-store");
    return res.json(data);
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

app.use(express.static(__dirname));

app.use((_req, res) => {
  res.sendFile(path.join(__dirname, "index.html"));
});

app.listen(PORT, "0.0.0.0", () => {
  console.log(`Server running on http://0.0.0.0:${PORT}`);
});
