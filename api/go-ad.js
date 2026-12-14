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

export default async function handler(req, res) {
  const endpoint = String(process.env.ADS_ENDPOINT_URL || DEFAULT_ADS_ENDPOINT).trim();
  const slot = Math.abs(Number(req.query && req.query.slot) || 0);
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
