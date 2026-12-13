# KertasBiru — Bacanovel

Platform baca novel berbasis **Blogger Feed** dan **Google Sheets + Google Apps Script** (untuk komentar berbalas, hapus komentar, dan manajemen link sponsor acak tanpa mengekspos daftar link di repositori GitHub).

---

## Fitur Utama

- **Katalog & Pembaca Novel (Blogger Feed)**: Mengambil daftar novel, sinopsis, genre, status (`Berlanjut` / `Tamat`), dan daftar bab langsung dari Blogger.
- **Kunci Bab dengan Label Blogger**: Tambahkan label `kunci` (atau `locked` / `terkunci`) pada postingan bab di Blogger. Pembaca dapat membukanya gratis setelah klik tombol sponsor.
- **Pop-Up Rekomendasi Novel Acak**: Muncul saat website pertama kali dibuka dengan latar belakang transparan; klik kartu rekomendasi untuk langsung menuju halaman deskripsi novel.
- **Komentar Pembaca (Balas & Hapus)**: Mendukung balas komentar sesama pengguna (*threaded reply* dengan mention `@Nama`) dan hapus komentar milik sendiri (tersinkron ke Google Sheets).
- **Link Sponsor Acak via Google Sheets**: Daftar link sponsor dikelola dari Google Sheets sehingga tidak terlihat di source code GitHub Pages.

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
2. Hapus semua kode bawaan di editor, lalu salin dan tempelkan kode berikut:

```javascript
const COMMENTS_SHEET_NAME = "Komentar";
const ADS_SHEET_NAME = "Iklan";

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

  return { commentSheet, adSheet };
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
  const { commentSheet, adSheet } = ensureSheets_();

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

  // 2. Mengembalikan 1 link acak dalam format JSON (opsional)
  if (action === "randomAd") {
    const urls = getActiveAdUrls_(adSheet);
    const pickedUrl = urls.length ? urls[Math.floor(Math.random() * urls.length)] : "";
    return jsonResponse_({ ok: Boolean(pickedUrl), url: pickedUrl });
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

function doPost(e) {
  const { commentSheet } = ensureSheets_();

  let body = {};
  try {
    body = JSON.parse((e && e.postData && e.postData.contents) || "{}");
  } catch (err) {
    return jsonResponse_({ ok: false, error: "Invalid JSON" });
  }

  const action = String(body.action || "create").trim();

  // Hapus komentar (dan balasan di bawahnya) jika ownerToken cocok
  if (action === "delete") {
    const targetId = String(body.id || "").trim();
    const targetNovelId = String(body.novelId || "").trim();
    const ownerToken = String(body.ownerToken || "").trim();

    if (!targetId) {
      return jsonResponse_({ ok: false, error: "Missing comment id" });
    }

    const rows = commentSheet.getDataRange().getValues();
    let authorized = false;

    for (let i = 1; i < rows.length; i++) {
      const rowId = String(rows[i][0] || "").trim();
      const rowNovelId = String(rows[i][1] || "").trim();
      const rowOwnerToken = String(rows[i][7] || "").trim();
      if (rowId === targetId && (!targetNovelId || rowNovelId === targetNovelId)) {
        if (!rowOwnerToken || (ownerToken && rowOwnerToken === ownerToken)) {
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
  const id = String(body.id || ("cmt_" + Date.now())).trim();
  const novelId = String(body.novelId || "").trim();
  const parentId = String(body.parentId || "").trim();
  const replyToAuthor = String(body.replyToAuthor || "").trim();
  const author = String(body.author || "Pembaca").trim() || "Pembaca";
  const text = String(body.text || "").trim();
  const createdAt = String(body.createdAt || "").trim();
  const ownerToken = String(body.ownerToken || "").trim();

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

### Langkah 4: Hubungkan ke `index.html`

Buka file `index.html`, cari bagian `RUNTIME_ENV`, lalu isi `COMMENTS_ENDPOINT_URL` dan `ADS_ENDPOINT_URL` dengan URL Web App dari Langkah 3:

```javascript
const RUNTIME_ENV = Object.freeze({
  BLOGGER_FEED_URL: "https://alamat-blog-kamu.blogspot.com",
  COMMENTS_ENDPOINT_URL: "https://script.google.com/macros/s/URL_WEB_APP_KAMU/exec",
  ADS_ENDPOINT_URL: "https://script.google.com/macros/s/URL_WEB_APP_KAMU/exec",
  ...
});
```

Jika `ADS_ENDPOINT_URL` sudah diisi, semua slot sponsor (di Beranda, Detail Novel, Footer, dan tombol Buka Bab Terkunci) otomatis mengarah ke `?action=goAd` yang akan mengacak link aktif langsung dari sheet **`Iklan`** di Google Sheets. Kamu juga boleh mengosongkan `DIRECT_AD_LINKS` di `index.html` agar tidak ada link sponsor yang terlihat di repositori GitHub.

---

## Menjalankan Secara Lokal

```bash
npm install
npm run dev
```

Server akan berjalan di `http://localhost:3000`.