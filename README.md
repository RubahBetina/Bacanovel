# KertasBiru — Bacanovel

Website baca novel yang isinya diambil dari **Blogger**, sedangkan komentar dan link iklannya diatur lewat **Google Sheets** (mirip Excel).

---

## Cara Kerja Singkat (Untuk Pemula)

Supaya alamat blog Blogger dan daftar link iklan kamu **tidak ketahuan orang lain** di GitHub atau lewat *Inspect Element*, alurnya dibagi seperti ini:

1. **Blogger** = Tempat kamu menulis cerita, sinopsis, dan bab novel.
2. **Google Sheets** (seperti Excel di Google Drive kamu) = Tempat menyimpan komentar pembaca dan daftar link sponsor/iklan.
3. **Google Apps Script** = "Kurir / jembatan rahasia" milik akun Google kamu. Website hanya minta data ke kurir ini, jadi alamat Blogger asli dan daftar link iklan cukup disimpan di sini saja (tidak perlu ditulis di GitHub).
4. **GitHub (`index.html`)** = Hanya berisi tampilan website-nya saja.

**Jadi, alamat Blogger ditulis di mana?**
- **Cara paling aman (Disarankan):** Tulis alamat Blogger kamu **di dalam Google Apps Script** (lihat Langkah 2 di bawah), lalu di `index.html` cukup tempel link kurir Apps Script-nya saja (`FEED_ENDPOINT_URL`).
- **Cara langsung (Tanpa kurir):** Kalau belum mau pakai kurir Apps Script, kamu bisa langsung tulis alamat Blogger di `index.html`, tapi orang yang jago teknis masih bisa melacak alamat blog kamu.

---

## Fitur Utama

- **Ambil Novel Otomatis dari Blogger**: Daftar novel, sinopsis, genre, status (`Berlanjut` / `Tamat`), dan daftar bab langsung muncul dari postingan Blogger.
- **Kunci Bab dengan Label Blogger**: Cukup tambahkan label `kunci` di postingan bab Blogger. Pembaca harus klik tombol sponsor dulu untuk membuka bab tersebut.
- **Pop-Up Rekomendasi Novel Acak**: Muncul dengan latar transparan saat website pertama kali dibuka; kalau diklik langsung masuk ke deskripsi novel.
- **Komentar Bisa Balas & Hapus**: Pembaca bisa membalas komentar orang lain dan menghapus komentar miliknya sendiri.
- **Link Iklan Acak dari Google Sheets**: Tinggal tambah/hapus link iklan di Google Sheets seperti mengedit Excel, tanpa perlu ubah kode GitHub.
- **Anti-Copas & Layar Blank Inspect Element**: Teks novel tidak bisa diblok/`Ctrl+C`/klik kanan, dan layar otomatis menjadi blank jika ada yang membuka *Inspect Element* (`F12`).

---

## Panduan Label di Blogger

1. **Postingan Info / Deskripsi Novel**:
   - Beri label genre (contoh: `Romance`, `Fantasi`, `Action`).
   - Beri label status: `Berlanjut` atau `Tamat`.
   - Di dalam isi postingan dapat diawali `Penulis : Nama Penulis` dan `Sinopsis : ...`.
2. **Postingan Bab / Episode**:
   - Wajib beri label `Bab` atau `Chapter`.
   - Wajib beri label induk novel dengan format `novel:Judul Novel` (contoh: `novel:Langit Senja`).
   - **Opsional (Kunci Bab)**: Tambahkan label `kunci` (atau `locked`) agar bab tersebut terkunci dan perlu klik sponsor untuk membukanya.

---

## Langkah Setup Google Sheets & Google Apps Script (Link Sponsor Acak + Komentar)

Dengan cara ini, kamu cukup mengelola daftar link sponsor lewat **Google Sheets** (seperti Excel). Daftar link **tidak disimpan di GitHub**, melainkan dipilih secara acak oleh Google Apps Script setiap kali tombol sponsor diklik.

### Langkah 1: Buat Google Spreadsheet

1. Buka [Google Sheets](https://sheets.google.com) dan buat spreadsheet baru (misalnya beri nama `KertasBiru DB`).
2. Buat 2 tab (sheet) dengan nama persis berikut:
   - **`Komentar`**
     Isi baris 1 (header) kolom `A1:H1`:
     `id` | `novelId` | `parentId` | `replyToAuthor` | `author` | `text` | `createdAt` | `ownerToken`
   - **`Iklan`**
     Isi baris 1 (header) kolom `A1:C1`:
     `nama` | `url` | `aktif`

   Contoh isi sheet **`Iklan`** (mulai baris 2):

   | nama | url | aktif |
   | --- | --- | --- |
   | Sponsor 1 | `https://contoh-link-sponsor-1.com` | `YA` |
   | Sponsor 2 | `https://contoh-link-sponsor-2.com` | `YA` |
   | Sponsor 3 | `https://contoh-link-sponsor-3.com` | `TIDAK` |

   > Isi kolom `aktif` dengan `YA` agar link ikut diacak. Ubah menjadi `TIDAK` atau hapus barisnya jika link sudah tidak dipakai.

---

### Langkah 2: Pasang Kode Google Apps Script

1. Di Google Sheets tadi, klik menu **Extensions (Ekstensi) → Apps Script**.
2. Hapus semua tulisan/kode yang sudah ada di layar editor, lalu tempelkan seluruh kode di bawah ini.
3. **PENTING:** Pada baris ke-4 di kode bawah ini, ganti `https://alamat-blog-kamu.blogspot.com` dengan alamat blog Blogger milikmu sendiri!

```javascript
const COMMENTS_SHEET_NAME = "Komentar";
const ADS_SHEET_NAME = "Iklan";
const READERS_SHEET_NAME = "Pembaca";
const ACCOUNTS_SHEET_NAME = "Akun";
const PROGRESS_SHEET_NAME = "ProgresAkun";
// GANTI baris di bawah ini dengan alamat Blogger kamu (contoh: "https://novelsaya.blogspot.com")
const BLOGGER_FEED_URL = "https://alamat-blog-kamu.blogspot.com";

function ensureSheets_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();

  let commentSheet = ss.getSheetByName(COMMENTS_SHEET_NAME);
  if (!commentSheet) {
    commentSheet = ss.insertSheet(COMMENTS_SHEET_NAME);
    commentSheet.appendRow([
      "id",
      "novelId",
      "parentId",
      "replyToAuthor",
      "author",
      "text",
      "createdAt",
      "ownerToken"
    ]);
  }

  let adSheet = ss.getSheetByName(ADS_SHEET_NAME);
  if (!adSheet) {
    adSheet = ss.insertSheet(ADS_SHEET_NAME);
    adSheet.appendRow(["nama", "url", "aktif"]);
  }

  let readerSheet = ss.getSheetByName(READERS_SHEET_NAME);
  if (!readerSheet) {
    readerSheet = ss.insertSheet(READERS_SHEET_NAME);
    readerSheet.appendRow(["novelId", "readerToken", "createdAt"]);
  }

  let accountSheet = ss.getSheetByName(ACCOUNTS_SHEET_NAME);
  if (!accountSheet) {
    accountSheet = ss.insertSheet(ACCOUNTS_SHEET_NAME);
    accountSheet.appendRow(["id", "email", "username", "passwordHash", "salt", "createdAt"]);
  }
  lockProtectedSheet_(accountSheet, "KB_ACCOUNTS_LOCK", 6, true);

  let progressSheet = ss.getSheetByName(PROGRESS_SHEET_NAME);
  if (!progressSheet) {
    progressSheet = ss.insertSheet(PROGRESS_SHEET_NAME);
    progressSheet.appendRow(["userId", "unlockedIds", "readIds", "updatedAt"]);
  }
  lockProtectedSheet_(progressSheet, "KB_PROGRESS_LOCK", 4, true);

  return { commentSheet, adSheet, readerSheet, accountSheet, progressSheet };
}

function lockProtectedSheet_(sheet, lockTag, colCount, shouldHide) {
  try {
    // 1. Kunci seluruh isi sheet (warning-only mencegah edit tak sengaja termasuk oleh pemilik sheet)
    const sheetProts = sheet.getProtections(SpreadsheetApp.ProtectionType.SHEET);
    let hasSheetProt = false;
    for (let i = 0; i < sheetProts.length; i++) {
      if (sheetProts[i].getDescription() === lockTag + "_SHEET") {
        hasSheetProt = true;
        break;
      }
    }
    if (!hasSheetProt) {
      const sp = sheet.protect().setDescription(lockTag + "_SHEET");
      sp.setWarningOnly(true);
    }

    // 2. Kunci rentang baris terisi & beri latar lembut
    const lastRow = Math.max(1, sheet.getLastRow());
    const range = sheet.getRange(1, 1, lastRow, colCount || 6);
    const protections = sheet.getProtections(SpreadsheetApp.ProtectionType.RANGE);
    let mainProt = null;
    for (let i = 0; i < protections.length; i++) {
      if (protections[i].getDescription() === lockTag) {
        mainProt = protections[i];
        break;
      }
    }
    if (!mainProt) {
      mainProt = range.protect().setDescription(lockTag);
    } else {
      mainProt.setRange(range);
    }
    mainProt.setWarningOnly(true);
    range.setBackground("#f8fafc");

    // 3. Sembunyikan tab agar tidak tampil & tidak tersentuh di daftar sheet biasa
    if (shouldHide && !sheet.isSheetHidden()) {
      sheet.hideSheet();
    }
  } catch (_err) {}
}

function hashPassword_(password, salt) {
  const bytes = Utilities.computeDigest(
    Utilities.DigestAlgorithm.SHA_256,
    String(salt || "") + "::" + String(password || "") + "::KB_AUTH_V1",
    Utilities.Charset.UTF_8
  );
  let hex = "";
  for (let i = 0; i < bytes.length; i++) {
    const v = (bytes[i] < 0 ? bytes[i] + 256 : bytes[i]).toString(16);
    hex += v.length === 1 ? "0" + v : v;
  }
  return hex;
}

function jsonResponse_(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

function getActiveAdUrls_(adSheet) {
  const values = adSheet.getDataRange().getValues();
  const urls = [];

  for (let i = 1; i < values.length; i++) {
    const rawUrl = String(values[i][1] || "").trim();
    const activeFlag = String(values[i][2] || "YA").trim().toUpperCase();
    const isActive = activeFlag === "YA" || activeFlag === "YES" || activeFlag === "TRUE" || activeFlag === "1";

    if (isActive && /^https?:\/\//i.test(rawUrl)) {
      urls.push(rawUrl);
    }
  }
  return urls;
}

function escapeHtmlAttr_(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/"/g, "&quot;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;");
}

function doGet(e) {
  const params = (e && e.parameter) || {};
  const action = String(params.action || "").trim();
  const { commentSheet, adSheet, readerSheet } = ensureSheets_();

  // 1. Redirect langsung ke link sponsor acak dari sheet "Iklan"
  if (action === "goAd") {
    const urls = getActiveAdUrls_(adSheet);
    if (!urls.length) {
      return HtmlService.createHtmlOutput(
        "<p style='font-family:sans-serif;padding:24px;'>Belum ada link sponsor aktif di Google Sheets.</p>"
      );
    }

    const pickedUrl = urls[Math.floor(Math.random() * urls.length)];
    const safeHref = escapeHtmlAttr_(pickedUrl);
    const safeJs = JSON.stringify(pickedUrl);

    return HtmlService.createHtmlOutput(
      `<!DOCTYPE html>
      <html>
        <head>
          <meta charset="UTF-8" />
          <meta http-equiv="refresh" content="0;url=${safeHref}" />
          <title>Mengalihkan ke Sponsor...</title>
        </head>
        <body style="font-family:sans-serif;text-align:center;padding:32px;">
          <p>Sedang membuka halaman sponsor...</p>
          <p><a href="${safeHref}" rel="nofollow noopener noreferrer">Klik di sini jika tidak otomatis dialihkan</a></p>
          <script>
            try {
              window.top.location.replace(${safeJs});
            } catch (err) {
              window.location.replace(${safeJs});
            }
          </script>
        </body>
      </html>`
    ).setXFrameOptionsMode(HtmlService.XFrameOptionsMode.ALLOWALL);
  }

  // 2. Proxy feed Blogger (mendukung ratusan hingga ribuan bab lewat pagination)
  if (action === "feed") {
    const base = String(BLOGGER_FEED_URL || "").replace(/\/+$/, "");
    if (!base) {
      return jsonResponse_({ ok: false, error: "BLOGGER_FEED_URL not set" });
    }
    const pageSize = 150;
    const allEntries = [];
    const seenIds = {};
    let rootFeed = null;

    for (let page = 0; page < 20; page++) {
      const startIndex = page * pageSize + 1;
      const res = UrlFetchApp.fetch(
        base + "/feeds/posts/default?alt=json&max-results=" + pageSize + "&start-index=" + startIndex,
        { muteHttpExceptions: true }
      );
      if (res.getResponseCode() < 200 || res.getResponseCode() >= 300) break;
      const parsed = JSON.parse(res.getContentText() || "{}");
      const feed = parsed && parsed.feed;
      if (!rootFeed && feed) rootFeed = feed;
      const entries = (feed && feed.entry) || [];
      for (let i = 0; i < entries.length; i++) {
        const entry = entries[i];
        const id = (entry && entry.id && entry.id.$t) || "";
        if (id && seenIds[id]) continue;
        if (id) seenIds[id] = true;
        allEntries.push(entry);
      }
      if (entries.length < pageSize) break;
    }

    const combined = { feed: rootFeed || {} };
    combined.feed.entry = allEntries;
    return ContentService
      .createTextOutput(JSON.stringify(combined))
      .setMimeType(ContentService.MimeType.JSON);
  }

  // 2b. Hitung jumlah pembaca unik per novel (hanya yang membaca bab, 1 orang = 1 hitungan per novel)
  if (action === "stats") {
    const rows = readerSheet.getDataRange().getValues();
    const counts = {};
    const seen = {};
    for (let i = 1; i < rows.length; i++) {
      const nId = String(rows[i][0] || "").trim();
      const rToken = String(rows[i][1] || "").trim();
      if (!nId || !rToken) continue;
      const key = nId + "|" + rToken;
      if (seen[key]) continue;
      seen[key] = true;
      counts[nId] = (counts[nId] || 0) + 1;
    }
    return jsonResponse_({ ok: true, counts });
  }

  // 3. Mengambil daftar komentar berdasarkan novelId (termasuk balasan)
  const novelId = String(params.novelId || "").trim();
  const rows = commentSheet.getDataRange().getValues();
  const comments = [];

  for (let i = 1; i < rows.length; i++) {
    const row = rows[i];
    const rowNovelId = String(row[1] || "").trim();
    if (novelId && rowNovelId !== novelId) continue;

    comments.push({
      id: String(row[0] || "").trim(),
      novelId: rowNovelId,
      parentId: String(row[2] || "").trim(),
      replyToAuthor: String(row[3] || "").trim(),
      author: String(row[4] || "Pembaca").trim(),
      text: String(row[5] || "").trim(),
      createdAt: String(row[6] || "").trim()
    });
  }

  // Urutkan terbaru di atas
  comments.reverse();
  return jsonResponse_({ ok: true, comments });
}

function sanitizeSheetCell_(val, maxLen) {
  let str = String(val || "").trim().slice(0, maxLen || 1000);
  if (/^[=+\-@]/.test(str)) {
    str = "'" + str;
  }
  return str;
}

function parseProgressIds_(raw) {
  try {
    const arr = JSON.parse(String(raw || "[]"));
    if (!Array.isArray(arr)) return [];
    const seen = {};
    const out = [];
    for (let i = 0; i < arr.length; i++) {
      const s = String(arr[i] || "").trim();
      if (s && !seen[s]) {
        seen[s] = true;
        out.push(s);
      }
    }
    return out;
  } catch (_err) {
    return [];
  }
}

function mergeProgressLists_(baseList, incomingList, maxItems) {
  const seen = {};
  const out = [];
  const combined = (baseList || []).concat(incomingList || []);
  for (let i = 0; i < combined.length; i++) {
    const s = String(combined[i] || "").trim();
    if (s && !seen[s]) {
      seen[s] = true;
      out.push(s);
    }
  }
  return out.slice(-(maxItems || 1200));
}

function getUserProgress_(progressSheet, userId) {
  const rows = progressSheet.getDataRange().getValues();
  for (let i = 1; i < rows.length; i++) {
    if (String(rows[i][0] || "").trim() === userId) {
      return {
        rowIndex: i + 1,
        unlocked: parseProgressIds_(rows[i][1]),
        read: parseProgressIds_(rows[i][2])
      };
    }
  }
  return { rowIndex: -1, unlocked: [], read: [] };
}

function doPost(e) {
  const { commentSheet, readerSheet, accountSheet, progressSheet } = ensureSheets_();

  let body = {};
  try {
    body = JSON.parse((e && e.postData && e.postData.contents) || "{}");
  } catch (err) {
    return jsonResponse_({ ok: false, error: "Invalid JSON" });
  }

  const action = String(body.action || "create").trim();

  // Daftar akun pembaca baru (Email, Username, Kata Sandi) & kunci sheet otomatis
  if (action === "register") {
    const lock = LockService.getScriptLock();
    lock.waitLock(8000);
    try {
      const email = String(body.email || "").trim().toLowerCase();
      const username = String(body.username || "").trim();
      const password = String(body.password || "");

      if (!email || !username || password.length < 6) {
        return jsonResponse_({ ok: false, error: "Data pendaftaran tidak lengkap." });
      }

      const rows = accountSheet.getDataRange().getValues();
      const lowerUser = username.toLowerCase();
      for (let i = 1; i < rows.length; i++) {
        const rowEmail = String(rows[i][1] || "").trim().toLowerCase();
        const rowUser = String(rows[i][2] || "").trim().toLowerCase();
        if (rowEmail === email) {
          return jsonResponse_({ ok: false, error: "Email sudah terdaftar. Silakan masuk." });
        }
        if (rowUser === lowerUser) {
          return jsonResponse_({ ok: false, error: "Username sudah dipakai. Pilih username lain." });
        }
      }

      const accId = "acc_" + Date.now().toString(36) + "_" + Utilities.getUuid().slice(0, 6);
      const salt = Utilities.getUuid().replace(/-/g, "").slice(0, 16);
      const passwordHash = hashPassword_(password, salt);
      const createdAt = new Date().toISOString();

      accountSheet.appendRow([
        sanitizeSheetCell_(accId, 60),
        sanitizeSheetCell_(email, 120),
        sanitizeSheetCell_(username, 40),
        passwordHash,
        salt,
        createdAt
      ]);
      lockProtectedSheet_(accountSheet, "KB_ACCOUNTS_LOCK", 6, true);

      return jsonResponse_({
        ok: true,
        user: { id: accId, email, username },
        progress: { unlocked: [], read: [] }
      });
    } finally {
      lock.releaseLock();
    }
  }

  // Masuk akun menggunakan Email atau Username + Kata Sandi (sekalian kirim progres baca)
  if (action === "login") {
    const identifier = String(body.identifier || "").trim().toLowerCase();
    const password = String(body.password || "");
    if (!identifier || !password) {
      return jsonResponse_({ ok: false, error: "Email/username dan kata sandi wajib diisi." });
    }

    const rows = accountSheet.getDataRange().getValues();
    for (let i = 1; i < rows.length; i++) {
      const rowId = String(rows[i][0] || "").trim();
      const rowEmail = String(rows[i][1] || "").trim();
      const rowUser = String(rows[i][2] || "").trim();
      const rowHash = String(rows[i][3] || "").trim();
      const rowSalt = String(rows[i][4] || "").trim();

      if (rowEmail.toLowerCase() === identifier || rowUser.toLowerCase() === identifier) {
        if (hashPassword_(password, rowSalt) === rowHash) {
          const prog = getUserProgress_(progressSheet, rowId);
          return jsonResponse_({
            ok: true,
            user: { id: rowId, email: rowEmail, username: rowUser },
            progress: { unlocked: prog.unlocked, read: prog.read }
          });
        }
        return jsonResponse_({ ok: false, error: "Kata sandi salah." });
      }
    }

    return jsonResponse_({ ok: false, error: "Akun tidak ditemukan." });
  }

  // Hapus akun permanen (verifikasi userId + kata sandi)
  if (action === "deleteAccount") {
    const lock = LockService.getScriptLock();
    lock.waitLock(8000);
    try {
      const userId = String(body.userId || "").trim();
      const password = String(body.password || "");
      if (!userId || !password) {
        return jsonResponse_({ ok: false, error: "Kata sandi wajib diisi untuk menghapus akun." });
      }

      const rows = accountSheet.getDataRange().getValues();
      let deleted = false;
      for (let i = 1; i < rows.length; i++) {
        const rowId = String(rows[i][0] || "").trim();
        const rowHash = String(rows[i][3] || "").trim();
        const rowSalt = String(rows[i][4] || "").trim();
        if (rowId === userId) {
          if (hashPassword_(password, rowSalt) !== rowHash) {
            return jsonResponse_({ ok: false, error: "Kata sandi salah. Akun batal dihapus." });
          }
          accountSheet.deleteRow(i + 1);
          deleted = true;
          break;
        }
      }

      if (!deleted) {
        return jsonResponse_({ ok: false, error: "Akun tidak ditemukan." });
      }

      // Bersihkan progres milik akun tersebut
      const pRows = progressSheet.getDataRange().getValues();
      for (let r = pRows.length; r >= 2; r--) {
        if (String(pRows[r - 1][0] || "").trim() === userId) {
          progressSheet.deleteRow(r);
        }
      }

      lockProtectedSheet_(accountSheet, "KB_ACCOUNTS_LOCK", 6, true);
      return jsonResponse_({ ok: true, deleted: true });
    } finally {
      lock.releaseLock();
    }
  }

  // Ambil progres bab terbuka & terbaca milik akun
  if (action === "getProgress") {
    const userId = String(body.userId || "").trim();
    if (!userId) return jsonResponse_({ ok: false, error: "userId wajib diisi." });
    const prog = getUserProgress_(progressSheet, userId);
    return jsonResponse_({ ok: true, progress: { unlocked: prog.unlocked, read: prog.read } });
  }

  // Simpan / gabungkan progres bab terbuka & terbaca milik akun (1 baris per akun)
  if (action === "saveProgress") {
    const lock = LockService.getScriptLock();
    lock.waitLock(8000);
    try {
      const userId = String(body.userId || "").trim();
      if (!userId) return jsonResponse_({ ok: false, error: "userId wajib diisi." });

      const existing = getUserProgress_(progressSheet, userId);
      const mergedUnlocked = mergeProgressLists_(existing.unlocked, body.unlocked, 1000);
      const mergedRead = mergeProgressLists_(existing.read, body.read, 1500);
      const nowIso = new Date().toISOString();

      if (existing.rowIndex > 0) {
        progressSheet.getRange(existing.rowIndex, 2, 1, 3).setValues([
          [JSON.stringify(mergedUnlocked), JSON.stringify(mergedRead), nowIso]
        ]);
      } else {
        progressSheet.appendRow([
          sanitizeSheetCell_(userId, 60),
          JSON.stringify(mergedUnlocked),
          JSON.stringify(mergedRead),
          nowIso
        ]);
      }
      lockProtectedSheet_(progressSheet, "KB_PROGRESS_LOCK", 4, true);

      return jsonResponse_({
        ok: true,
        progress: { unlocked: mergedUnlocked, read: mergedRead }
      });
    } finally {
      lock.releaseLock();
    }
  }

  // Catat pembaca bab unik (1 orang = 1 hitungan per novel)
  if (action === "trackRead") {
    const targetNovelId = sanitizeSheetCell_(body.novelId, 160);
    const readerToken = sanitizeSheetCell_(body.readerToken, 80);
    if (!targetNovelId || !readerToken) {
      return jsonResponse_({ ok: false, error: "Missing novelId or readerToken" });
    }
    const rows = readerSheet.getDataRange().getValues();
    for (let i = 1; i < rows.length; i++) {
      if (String(rows[i][0] || "").trim() === targetNovelId && String(rows[i][1] || "").trim() === readerToken) {
        return jsonResponse_({ ok: true, duplicate: true });
      }
    }
    readerSheet.appendRow([targetNovelId, readerToken, new Date().toISOString()]);
    return jsonResponse_({ ok: true, recorded: true });
  }

  // Hapus komentar (dan balasan di bawahnya) hanya jika ownerToken cocok
  if (action === "delete") {
    const targetId = String(body.id || "").trim();
    const targetNovelId = String(body.novelId || "").trim();
    const ownerToken = String(body.ownerToken || "").trim();

    if (!targetId || !ownerToken) {
      return jsonResponse_({ ok: false, error: "Missing id or ownerToken" });
    }

    const rows = commentSheet.getDataRange().getValues();
    let authorized = false;

    for (let i = 1; i < rows.length; i++) {
      const rowId = String(rows[i][0] || "").trim();
      const rowNovelId = String(rows[i][1] || "").trim();
      const rowOwnerToken = String(rows[i][7] || "").trim();
      if (rowId === targetId && (!targetNovelId || rowNovelId === targetNovelId)) {
        if (rowOwnerToken && rowOwnerToken === ownerToken) {
          authorized = true;
        }
        break;
      }
    }

    if (!authorized) {
      return jsonResponse_({ ok: false, error: "Unauthorized" });
    }

    // Hapus dari bawah ke atas agar indeks baris tidak bergeser
    for (let r = rows.length; r >= 2; r--) {
      const rowId = String(rows[r - 1][0] || "").trim();
      const rowParentId = String(rows[r - 1][2] || "").trim();
      const rowNovelId = String(rows[r - 1][1] || "").trim();
      if ((!targetNovelId || rowNovelId === targetNovelId) && (rowId === targetId || rowParentId === targetId)) {
        commentSheet.deleteRow(r);
      }
    }

    return jsonResponse_({ ok: true, deleted: true });
  }

  // Tambah komentar baru atau balasan
  const id = sanitizeSheetCell_(body.id || ("cmt_" + Date.now()), 80);
  const novelId = sanitizeSheetCell_(body.novelId, 160);
  const parentId = sanitizeSheetCell_(body.parentId, 80);
  const replyToAuthor = sanitizeSheetCell_(body.replyToAuthor, 80);
  const author = sanitizeSheetCell_(body.author || "Pembaca", 80) || "Pembaca";
  const text = sanitizeSheetCell_(body.text, 1000);
  const createdAt = sanitizeSheetCell_(body.createdAt, 40);
  const ownerToken = sanitizeSheetCell_(body.ownerToken, 80);

  if (!novelId || !text) {
    return jsonResponse_({ ok: false, error: "novelId and text are required" });
  }

  commentSheet.appendRow([
    id,
    novelId,
    parentId,
    replyToAuthor,
    author,
    text,
    createdAt,
    ownerToken
  ]);

  return jsonResponse_({ ok: true, id });
}
```

---

### Langkah 3: Deploy sebagai Web App

1. Klik tombol **Deploy → New deployment** di kanan atas Apps Script.
2. Pada ikon roda gigi (Select type), pilih **Web app**.
3. Isi pengaturan berikut:
   - **Description**: `KertasBiru API`
   - **Execute as**: `Me`
   - **Who has access**: `Anyone`
4. Klik **Deploy**, lalu izinkan akses Google Sheets jika diminta.
5. Salin **Web app URL** yang berakhiran `/exec`.

> Catatan: Setiap kali kamu mengubah kode Apps Script di kemudian hari, pilih **Deploy → Manage deployments → Edit (ikon pensil) → Version: New version → Deploy** agar perubahan langsung aktif di URL yang sama.

---

### Langkah 4: Hubungkan ke Website (`index.html`)

Sekarang kamu sudah punya 1 link dari Google Apps Script (yang berakhiran `/exec`).
Buka file `index.html`, cari tulisan `RUNTIME_ENV`, lalu tempelkan link `/exec` tadi ke 3 baris berikut (`FEED_ENDPOINT_URL`, `COMMENTS_ENDPOINT_URL`, dan `ADS_ENDPOINT_URL`).

```javascript
const RUNTIME_ENV = Object.freeze({
  BLOGGER_FEED_URL: "", // Biarkan kosong saja, karena alamat Blogger sudah aman di Apps Script
  FEED_ENDPOINT_URL: "https://script.google.com/macros/s/TEMPEL_LINK_EXEC_KAMU_DI_SINI/exec",
  COMMENTS_ENDPOINT_URL: "https://script.google.com/macros/s/TEMPEL_LINK_EXEC_KAMU_DI_SINI/exec",
  ADS_ENDPOINT_URL: "https://script.google.com/macros/s/TEMPEL_LINK_EXEC_KAMU_DI_SINI/exec",
  ...
});
```

**Hasilnya:**
- **Alamat Blogger aman:** Pengunjung yang melihat kode GitHub atau membuka *Inspect Element* hanya akan melihat link Google Apps Script, bukan alamat `.blogspot.com` kamu.
- **Link iklan aman & praktis:** Semua tombol iklan otomatis mengambil 1 link secara acak dari tabel **`Iklan`** di Google Sheets kamu. Kamu juga boleh menghapus isi `DIRECT_AD_LINKS` di `index.html` supaya tidak ada satu pun link iklan yang tertulis di GitHub.

---

## Deploy ke Vercel

Proyek ini sudah terintegrasi penuh dengan **Vercel** (`vercel.json`, `build.js`, `/api/feed.js`, dan `/api/env.js`):

1. Buka [Vercel](https://vercel.com), klik **Add New → Project**, lalu pilih repositori GitHub kamu (`RubahBetina/Bacanovel`).
2. Tidak perlu ubah *Build Command* atau *Output Directory* (otomatis terbaca dari `vercel.json`: build ke folder `dist` dan menjalankan serverless API di `/api/*`).
3. *(Opsional tapi disarankan)* Di **Settings → Environment Variables** pada Vercel, kamu bisa langsung mengisi:
   - `BLOGGER_FEED_URL` = `https://alamat-blog-kamu.blogspot.com` (tersimpan rahasia di server Vercel lewat `/api/feed`, tidak pernah tampil di browser)
   - `FEED_ENDPOINT_URL` = link `/exec` Apps Script (jika ingin ambil feed lewat Apps Script)
   - `COMMENTS_ENDPOINT_URL` = link `/exec` Apps Script untuk komentar
   - `ADS_ENDPOINT_URL` = link `/exec` Apps Script untuk iklan acak
4. Klik **Deploy**.

---

## Menjalankan Secara Lokal

```bash
npm install
npm run dev
```

Server akan berjalan di `http://localhost:3000`.