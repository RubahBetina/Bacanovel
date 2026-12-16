# KertasBiru Android (`FLAG_SECURE` Anti-Screenshot)

Folder ini berisi proyek Android Studio siap build untuk membungkus website KertasBiru menjadi aplikasi Android (`.apk` / `.aab`) **dengan proteksi `FLAG_SECURE` asli di level sistem Android** (layar otomatis hitam/diblokir saat di-screenshot atau direkam layar).

> **Catatan Teknis (TWA vs WebView untuk `FLAG_SECURE`):**
> TWA standar membuka halaman di dalam proses Google Chrome sehingga `FLAG_SECURE` hanya berlaku di layar pembuka, bukan di isi bab. Karena itu proyek ini memakai `WebView` di dalam `MainActivity` milik aplikasi sendiri supaya `WindowManager.LayoutParams.FLAG_SECURE` benar-benar melindungi seluruh halaman baca.

## Cara Build APK di Android Studio
1. Domain `https://bacanovel.vercel.app` sudah terpasang otomatis di `app/src/main/res/values/strings.xml` (bisa diubah kapan saja kalau nanti ganti domain).
2. Buka folder `android-app` menggunakan **Android Studio**.
3. Tunggu Gradle sync selesai, lalu klik **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
