# KertasBiru Android (`FLAG_SECURE` + Unity Ads)

Proyek Android Studio siap build untuk membungkus `https://bacanovel.vercel.app` menjadi aplikasi Android (`.apk` / `.aab`) dengan:
- **Anti-Screenshot (`FLAG_SECURE`):** Layar otomatis diblokir/hitam saat di-screenshot atau direkam layar.
- **Iklan Video Berhadiah (`BP_Rewarded_Android`):** Terpasang **Game ID `800534614`**. Bab terkunci hanya terbuka jika video selesai ditonton penuh (`COMPLETED`), bukan di-skip.
- **Banner Beranda (`BP_Banner_Android`):** Banner Unity muncul di halaman Home (dan otomatis tersembunyi saat membaca bab supaya nyaman), menggantikan kotak sponsor web di APK.

## Catatan Pengujian Sebelum Play Store
- Saat `Store ID` masih `Not set`, ubah sementara `unity_test_mode` menjadi `true` di `app/src/main/res/values/strings.xml` agar iklan tes Unity selalu muncul saat uji coba APK, lalu kembalikan ke `false` sebelum rilis.

## Cara Build APK di Android Studio
1. Buka folder `android-app` menggunakan **Android Studio**.
2. Tunggu Gradle sync selesai, lalu klik **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
