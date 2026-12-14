const DEFAULT_FEED_BASE = Buffer.from(
  "aHR0cHM6Ly9iYWNhbm92ZWxrdWRvbmdhaC5ibG9nc3BvdC5jb20=",
  "base64"
).toString("utf8");

async function fetchAllBloggerEntries(baseUrl) {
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
        throw new Error("Upstream feed error");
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

  return {
    feed: {
      ...(rootFeed || {}),
      entry: allEntries
    }
  };
}

export default async function handler(_req, res) {
  const baseUrl = String(process.env.BLOGGER_FEED_URL || DEFAULT_FEED_BASE).replace(/\/+$/, "");
  if (!baseUrl) {
    return res.status(404).json({ error: "Feed not configured" });
  }

  try {
    const data = await fetchAllBloggerEntries(baseUrl);
    res.setHeader("Cache-Control", "no-store");
    return res.status(200).json(data);
  } catch (_err) {
    return res.status(502).json({ error: "Failed to load feed" });
  }
}
