import crypto from "node:crypto";

const DEFAULT_FEED_BASE = Buffer.from(
  "aHR0cHM6Ly9iYWNhbm92ZWxrdWRvbmdhaC5ibG9nc3BvdC5jb20=",
  "base64"
).toString("utf8");

const DEFAULT_APPS_SCRIPT_ENDPOINT =
  "https://script.google.com/macros/s/AKfycbxxnikYhbke-G9sW-aHwfJ-js-gKpilxWH7z5dxeg9tw7IxX-8Xvg3p6MF2-TuR0dxJkQ/exec";

const FEED_CACHE_TTL_MS = 180 * 1000;
const TOKEN_TTL_MS = 2 * 60 * 60 * 1000;
const USER_TOKEN_TTL_MS = 30 * 24 * 60 * 60 * 1000;
const CHAPTER_RATE_WINDOW_MS = 60 * 1000;
const CHAPTER_RATE_MAX = 45;
const FEED_RATE_WINDOW_MS = 60 * 1000;
const FEED_RATE_MAX = 40;
const AUTH_RATE_WINDOW_MS = 60 * 1000;
const AUTH_RATE_MAX = 15;

let cachedFeedData = null;
let cachedFeedAt = 0;

const rateBuckets = new Map();

function getFeedBaseUrl() {
  return String(process.env.BLOGGER_FEED_URL || DEFAULT_FEED_BASE).replace(/\/+$/, "");
}

function getTokenSecret() {
  const explicit = String(process.env.CHAPTER_TOKEN_SECRET || "").trim();
  if (explicit) return explicit;
  return crypto
    .createHash("sha256")
    .update(`${getFeedBaseUrl()}::kertasbiru_guard_2026_v1`)
    .digest("hex");
}

function getClientIp(req) {
  const fwd = (req && req.headers && req.headers["x-forwarded-for"]) || "";
  if (typeof fwd === "string" && fwd.trim()) {
    return fwd.split(",")[0].trim();
  }
  const realIp = (req && req.headers && req.headers["x-real-ip"]) || "";
  if (typeof realIp === "string" && realIp.trim()) {
    return realIp.trim();
  }
  return (req && req.socket && req.socket.remoteAddress) || "unknown";
}

function getUaHash(req) {
  const ua = String((req && req.headers && req.headers["user-agent"]) || "ua");
  return crypto.createHash("sha256").update(ua).digest("hex").slice(0, 16);
}

export function checkRateLimit(req, bucketPrefix, maxHits, windowMs) {
  const ip = getClientIp(req);
  const key = `${bucketPrefix}:${ip}`;
  const now = Date.now();

  if (rateBuckets.size > 2000) {
    for (const [k, v] of rateBuckets.entries()) {
      if (now - v.start > windowMs * 2) {
        rateBuckets.delete(k);
      }
    }
  }

  const current = rateBuckets.get(key);
  if (!current || now - current.start >= windowMs) {
    rateBuckets.set(key, { start: now, count: 1 });
    return { allowed: true, remaining: maxHits - 1 };
  }

  current.count += 1;
  if (current.count > maxHits) {
    return {
      allowed: false,
      retryAfterSec: Math.max(1, Math.ceil((windowMs - (now - current.start)) / 1000))
    };
  }
  return { allowed: true, remaining: maxHits - current.count };
}

export function issueGuardToken(req) {
  const payload = {
    exp: Date.now() + TOKEN_TTL_MS,
    ua: getUaHash(req),
    rnd: crypto.randomBytes(6).toString("hex")
  };
  const encoded = Buffer.from(JSON.stringify(payload), "utf8").toString("base64url");
  const sig = crypto
    .createHmac("sha256", getTokenSecret())
    .update(encoded)
    .digest("base64url");
  return `${encoded}.${sig}`;
}

export function verifyGuardToken(token, req) {
  if (!token || typeof token !== "string" || !token.includes(".")) return false;
  const parts = token.split(".");
  if (parts.length !== 2) return false;
  const [encoded, sig] = parts;
  if (!encoded || !sig) return false;

  const expectedSig = crypto
    .createHmac("sha256", getTokenSecret())
    .update(encoded)
    .digest("base64url");

  try {
    const a = Buffer.from(sig, "utf8");
    const b = Buffer.from(expectedSig, "utf8");
    if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
      return false;
    }
    const payload = JSON.parse(Buffer.from(encoded, "base64url").toString("utf8"));
    if (!payload || typeof payload.exp !== "number" || Date.now() > payload.exp) {
      return false;
    }
    if (payload.ua && payload.ua !== getUaHash(req)) {
      return false;
    }
    return true;
  } catch (_err) {
    return false;
  }
}

export function issueUserToken(user) {
  const payload = {
    uid: String((user && user.id) || "").trim(),
    username: String((user && user.username) || "").trim(),
    email: String((user && user.email) || "").trim(),
    exp: Date.now() + USER_TOKEN_TTL_MS
  };
  const encoded = Buffer.from(JSON.stringify(payload), "utf8").toString("base64url");
  const sig = crypto
    .createHmac("sha256", getTokenSecret())
    .update("usr:" + encoded)
    .digest("base64url");
  return `${encoded}.${sig}`;
}

export function verifyUserToken(token) {
  if (!token || typeof token !== "string" || !token.includes(".")) return null;
  const parts = token.split(".");
  if (parts.length !== 2) return null;
  const [encoded, sig] = parts;
  if (!encoded || !sig) return null;

  const expectedSig = crypto
    .createHmac("sha256", getTokenSecret())
    .update("usr:" + encoded)
    .digest("base64url");

  try {
    const a = Buffer.from(sig, "utf8");
    const b = Buffer.from(expectedSig, "utf8");
    if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
      return null;
    }
    const payload = JSON.parse(Buffer.from(encoded, "base64url").toString("utf8"));
    if (!payload || !payload.uid || !payload.username || typeof payload.exp !== "number" || Date.now() > payload.exp) {
      return null;
    }
    return payload;
  } catch (_err) {
    return null;
  }
}

export async function fetchAllBloggerEntriesCached() {
  const now = Date.now();
  if (cachedFeedData && now - cachedFeedAt < FEED_CACHE_TTL_MS) {
    return cachedFeedData;
  }

  const baseUrl = getFeedBaseUrl();
  if (!baseUrl) {
    throw new Error("Feed not configured");
  }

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

  cachedFeedData = {
    rootFeed: rootFeed || {},
    entries: allEntries
  };
  cachedFeedAt = Date.now();
  return cachedFeedData;
}

function isChapterEntry(entry) {
  const categories = Array.isArray(entry && entry.category) ? entry.category : [];
  return categories.some((c) => {
    const term = String((c && c.term) || "").toLowerCase();
    return term.includes("bab") || term.includes("chapter");
  });
}

function isLockedChapterEntry(entry) {
  const categories = Array.isArray(entry && entry.category) ? entry.category : [];
  return categories.some((c) => {
    const low = String((c && c.term) || "").trim().toLowerCase();
    return low === "kunci" || low === "locked" || low === "terkunci" || low.startsWith("kunci:") || low.startsWith("locked:");
  });
}

function sanitizeFeedAuthor(entry) {
  const firstAuthor = Array.isArray(entry && entry.author) && entry.author[0];
  const name = (firstAuthor && firstAuthor.name && firstAuthor.name.$t) || "Anonim";
  return [{ name: { $t: name } }];
}

export function buildPublicSanitizedFeed(rawData, req) {
  const entries = (rawData && Array.isArray(rawData.entries) && rawData.entries) || [];
  const sanitizedEntries = entries.map((entry) => {
    const base = {
      id: entry.id,
      published: entry.published,
      updated: entry.updated,
      category: Array.isArray(entry.category) ? entry.category : [],
      title: entry.title,
      author: sanitizeFeedAuthor(entry)
    };

    if (isChapterEntry(entry)) {
      // Hapus isi bab dari feed awal agar tidak bisa di-scrape massal
      return base;
    }

    return {
      ...base,
      content: entry.content,
      summary: entry.summary
    };
  });

  return {
    feed: {
      title: (rawData && rawData.rootFeed && rawData.rootFeed.title) || { $t: "KertasBiru" },
      entry: sanitizedEntries
    },
    guardToken: issueGuardToken(req)
  };
}

function decodeBasicEntities(str) {
  const namedMap = {
    nbsp: " ",
    amp: "&",
    lt: "<",
    gt: ">",
    quot: '"',
    apos: "'",
    ldquo: "“",
    rdquo: "”",
    lsquo: "‘",
    rsquo: "’",
    mdash: "—",
    ndash: "–",
    hellip: "…",
    laquo: "«",
    raquo: "»",
    bull: "•",
    middot: "·",
    copy: "©",
    reg: "®",
    trade: "™"
  };
  return String(str || "")
    .replace(/&([a-zA-Z]+);/g, (full, name) => {
      const low = String(name || "").toLowerCase();
      return Object.prototype.hasOwnProperty.call(namedMap, low) ? namedMap[low] : full;
    })
    .replace(/&#(\d+);/g, (_m, num) => String.fromCodePoint(Number(num) || 32))
    .replace(/&#x([0-9a-f]+);/gi, (_m, hex) => String.fromCodePoint(parseInt(hex, 16) || 32));
}

export function extractChapterParagraphs(rawHtml) {
  const html = String(rawHtml || "")
    .replace(/<script[\s\S]*?<\/script>/gi, "")
    .replace(/<style[\s\S]*?<\/style>/gi, "")
    .replace(/<br\s*\/?>/gi, "\n")
    .replace(/<\/(p|div|li|h[1-6]|blockquote|tr)>/gi, "\n\n")
    .replace(/<[^>]+>/g, " ");

  return decodeBasicEntities(html)
    .split(/\n{1,}/)
    .map((line) => line.replace(/[ \t\r]+/g, " ").trim())
    .filter(Boolean);
}

export function encodeProtectedPayload(obj) {
  const keyBuf = crypto.randomBytes(16);
  const keyB64 = keyBuf.toString("base64");
  const jsonBuf = Buffer.from(JSON.stringify(obj), "utf8");
  const out = Buffer.allocUnsafe(jsonBuf.length);
  for (let i = 0; i < jsonBuf.length; i++) {
    out[i] = jsonBuf[i] ^ keyBuf[i % keyBuf.length];
  }
  return {
    k: keyB64,
    p: out.toString("base64")
  };
}

export async function handleFeedRequest(req, res) {
  const rl = checkRateLimit(req, "feed", FEED_RATE_MAX, FEED_RATE_WINDOW_MS);
  if (!rl.allowed) {
    res.setHeader("Retry-After", String(rl.retryAfterSec));
    return res.status(429).json({ error: "Terlalu banyak permintaan" });
  }

  try {
    const rawData = await fetchAllBloggerEntriesCached();
    const sanitized = buildPublicSanitizedFeed(rawData, req);
    res.setHeader("Cache-Control", "no-store");
    return res.status(200).json(sanitized);
  } catch (_err) {
    return res.status(502).json({ error: "Failed to load feed" });
  }
}

export async function handleChapterRequest(req, res) {
  const rl = checkRateLimit(req, "chapter", CHAPTER_RATE_MAX, CHAPTER_RATE_WINDOW_MS);
  if (!rl.allowed) {
    res.setHeader("Retry-After", String(rl.retryAfterSec));
    return res.status(429).json({ error: "Terlalu banyak permintaan bab. Mohon tunggu sebentar." });
  }

  const clientMarker = String((req.headers && req.headers["x-kb-reader"]) || "").trim();
  if (clientMarker !== "1") {
    return res.status(403).json({ error: "Akses ditolak" });
  }

  let body = req.body;
  if (typeof body === "string") {
    try {
      body = JSON.parse(body);
    } catch (_err) {
      body = {};
    }
  }
  body = body && typeof body === "object" ? body : {};

  const chapterId = String(body.id || (req.query && req.query.id) || "").trim();
  const token = String(body.token || (req.headers && req.headers["x-kb-token"]) || "").trim();
  const userToken = String(body.userToken || (req.headers && req.headers["x-kb-user"]) || "").trim();
  const readerId = String(body.clientId || "").trim().slice(0, 48);

  if (!chapterId) {
    return res.status(400).json({ error: "ID bab wajib diisi" });
  }
  if (!verifyGuardToken(token, req)) {
    return res.status(401).json({ error: "Sesi baca kadaluarsa" });
  }

  try {
    const rawData = await fetchAllBloggerEntriesCached();
    const entry = (rawData.entries || []).find((e) => (e && e.id && e.id.$t) === chapterId);
    if (!entry) {
      return res.status(404).json({ error: "Bab tidak ditemukan" });
    }

    let authedUser = null;
    if (isLockedChapterEntry(entry)) {
      authedUser = verifyUserToken(userToken);
      if (!authedUser) {
        return res.status(401).json({
          code: "AUTH_REQUIRED",
          error: "Silakan masuk atau daftar akun untuk membuka bab terkunci."
        });
      }
    }

    const rawHtml = (entry.content && entry.content.$t) || (entry.summary && entry.summary.$t) || "";
    const paragraphs = extractChapterParagraphs(rawHtml);
    const wmSeed = crypto
      .createHash("sha256")
      .update(`${getClientIp(req)}|${(authedUser && authedUser.uid) || readerId}|${chapterId}`)
      .digest("hex")
      .slice(0, 12)
      .toUpperCase();

    const sealed = encodeProtectedPayload({
      id: chapterId,
      title: (entry.title && entry.title.$t) || "",
      paragraphs,
      wmSeed
    });

    res.setHeader("Cache-Control", "no-store");
    return res.status(200).json(sealed);
  } catch (_err) {
    return res.status(502).json({ error: "Gagal memuat isi bab" });
  }
}

export async function handleAuthRequest(req, res) {
  const rl = checkRateLimit(req, "auth", AUTH_RATE_MAX, AUTH_RATE_WINDOW_MS);
  if (!rl.allowed) {
    res.setHeader("Retry-After", String(rl.retryAfterSec));
    return res.status(429).json({ ok: false, error: "Terlalu banyak percobaan. Mohon tunggu 1 menit." });
  }

  let body = req.body;
  if (typeof body === "string") {
    try {
      body = JSON.parse(body);
    } catch (_err) {
      body = {};
    }
  }
  body = body && typeof body === "object" ? body : {};

  const action = String(body.action || "").trim();
  const endpoint = String(
    process.env.AUTH_ENDPOINT_URL || process.env.COMMENTS_ENDPOINT_URL || DEFAULT_APPS_SCRIPT_ENDPOINT
  ).trim();

  if (!endpoint) {
    return res.status(500).json({ ok: false, error: "Endpoint Google Sheets belum dikonfigurasi." });
  }

  if (action === "register") {
    const email = String(body.email || "").trim().toLowerCase();
    const username = String(body.username || "").trim();
    const password = String(body.password || "");

    if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email) || email.length > 120) {
      return res.status(400).json({ ok: false, error: "Format email tidak valid." });
    }
    if (!/^[a-zA-Z0-9._\-\s]{3,24}$/.test(username)) {
      return res.status(400).json({ ok: false, error: "Username harus 3–24 karakter (huruf, angka, titik, atau _)." });
    }
    if (password.length < 6 || password.length > 128) {
      return res.status(400).json({ ok: false, error: "Kata sandi minimal 6 karakter." });
    }

    try {
      const upstream = await fetch(endpoint, {
        method: "POST",
        redirect: "follow",
        headers: { "Content-Type": "text/plain;charset=utf-8" },
        body: JSON.stringify({
          action: "register",
          email,
          username,
          password
        })
      });
      const text = await upstream.text();
      let data = null;
      try {
        data = JSON.parse(text);
      } catch (_err) {}

      if (!data || typeof data !== "object") {
        return res.status(502).json({ ok: false, error: "Respon server Google Sheets tidak valid." });
      }
      if (!data.ok) {
        const msg =
          String(data.error || "") === "novelId and text are required"
            ? "Fitur akun belum aktif di Google Apps Script kamu. Salin kode Apps Script terbaru dari README.md lalu Deploy New version."
            : String(data.error || "Pendaftaran gagal.");
        return res.status(400).json({ ok: false, error: msg });
      }

      const userToken = issueUserToken(data.user);
      res.setHeader("Cache-Control", "no-store");
      return res.status(200).json({ ok: true, user: data.user, userToken });
    } catch (_err) {
      return res.status(502).json({ ok: false, error: "Gagal terhubung ke Google Sheets." });
    }
  }

  if (action === "login") {
    const identifier = String(body.identifier || "").trim();
    const password = String(body.password || "");

    if (!identifier || !password) {
      return res.status(400).json({ ok: false, error: "Email/username dan kata sandi wajib diisi." });
    }

    try {
      const upstream = await fetch(endpoint, {
        method: "POST",
        redirect: "follow",
        headers: { "Content-Type": "text/plain;charset=utf-8" },
        body: JSON.stringify({
          action: "login",
          identifier,
          password
        })
      });
      const text = await upstream.text();
      let data = null;
      try {
        data = JSON.parse(text);
      } catch (_err) {}

      if (!data || typeof data !== "object") {
        return res.status(502).json({ ok: false, error: "Respon server Google Sheets tidak valid." });
      }
      if (!data.ok) {
        const msg =
          String(data.error || "") === "novelId and text are required"
            ? "Fitur akun belum aktif di Google Apps Script kamu. Salin kode Apps Script terbaru dari README.md lalu Deploy New version."
            : String(data.error || "Email/username atau kata sandi salah.");
        return res.status(401).json({ ok: false, error: msg });
      }

      const userToken = issueUserToken(data.user);
      res.setHeader("Cache-Control", "no-store");
      return res.status(200).json({
        ok: true,
        user: data.user,
        userToken,
        progress: data.progress && typeof data.progress === "object" ? data.progress : { unlocked: [], read: [] }
      });
    } catch (_err) {
      return res.status(502).json({ ok: false, error: "Gagal terhubung ke Google Sheets." });
    }
  }

  if (action === "deleteAccount") {
    const userToken = String(body.userToken || (req.headers && req.headers["x-kb-user"]) || "").trim();
    const password = String(body.password || "");
    const authed = verifyUserToken(userToken);
    if (!authed) {
      return res.status(401).json({ ok: false, error: "Sesi login tidak valid. Silakan masuk ulang." });
    }
    if (!password) {
      return res.status(400).json({ ok: false, error: "Kata sandi wajib diisi untuk menghapus akun." });
    }

    try {
      const upstream = await fetch(endpoint, {
        method: "POST",
        redirect: "follow",
        headers: { "Content-Type": "text/plain;charset=utf-8" },
        body: JSON.stringify({
          action: "deleteAccount",
          userId: authed.uid,
          password
        })
      });
      const text = await upstream.text();
      let data = null;
      try {
        data = JSON.parse(text);
      } catch (_err) {}

      if (!data || typeof data !== "object") {
        return res.status(502).json({ ok: false, error: "Respon server Google Sheets tidak valid." });
      }
      if (!data.ok) {
        const msg =
          String(data.error || "") === "novelId and text are required"
            ? "Fitur hapus akun belum aktif di Google Apps Script kamu. Salin kode Apps Script terbaru dari README.md lalu Deploy New version."
            : String(data.error || "Gagal menghapus akun.");
        return res.status(400).json({ ok: false, error: msg });
      }

      res.setHeader("Cache-Control", "no-store");
      return res.status(200).json({ ok: true, deleted: true });
    } catch (_err) {
      return res.status(502).json({ ok: false, error: "Gagal terhubung ke Google Sheets." });
    }
  }

  if (action === "getProgress" || action === "saveProgress") {
    const userToken = String(body.userToken || (req.headers && req.headers["x-kb-user"]) || "").trim();
    const authed = verifyUserToken(userToken);
    if (!authed) {
      return res.status(401).json({ ok: false, error: "Sesi login tidak valid." });
    }

    const sanitizeIdArray = (arr, limit) => {
      if (!Array.isArray(arr)) return [];
      const out = [];
      const seen = new Set();
      for (const item of arr) {
        const val = String(item || "").trim().slice(0, 120);
        if (val && !seen.has(val)) {
          seen.add(val);
          out.push(val);
        }
      }
      return out.slice(-limit);
    };

    const payload =
      action === "saveProgress"
        ? {
            action: "saveProgress",
            userId: authed.uid,
            unlocked: sanitizeIdArray(body.unlocked, 1000),
            read: sanitizeIdArray(body.read, 1500)
          }
        : {
            action: "getProgress",
            userId: authed.uid
          };

    try {
      const upstream = await fetch(endpoint, {
        method: "POST",
        redirect: "follow",
        headers: { "Content-Type": "text/plain;charset=utf-8" },
        body: JSON.stringify(payload)
      });
      const text = await upstream.text();
      let data = null;
      try {
        data = JSON.parse(text);
      } catch (_err) {}

      if (!data || typeof data !== "object" || !data.ok) {
        return res.status(200).json({ ok: false, skipped: true });
      }
      res.setHeader("Cache-Control", "no-store");
      return res.status(200).json({
        ok: true,
        progress: data.progress && typeof data.progress === "object" ? data.progress : { unlocked: [], read: [] }
      });
    } catch (_err) {
      return res.status(200).json({ ok: false, skipped: true });
    }
  }

  return res.status(400).json({ ok: false, error: "Aksi autentikasi tidak dikenal." });
}
