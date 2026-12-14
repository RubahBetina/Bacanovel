const DEFAULT_FEED_BASE = Buffer.from(
  "aHR0cHM6Ly9iYWNhbm92ZWxrdWRvbmdhaC5ibG9nc3BvdC5jb20=",
  "base64"
).toString("utf8");

export default async function handler(_req, res) {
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
    return res.status(200).json(data);
  } catch (_err) {
    return res.status(502).json({ error: "Failed to load feed" });
  }
}
