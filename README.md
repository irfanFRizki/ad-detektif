# Ad Detektif

Pemantau real-time Android untuk melacak aplikasi yang memunculkan iklan secara tiba-tiba tanpa dibuka pengguna (iklan pop-up/interstitial, jendela melayang, toast, atau aplikasi tersembunyi tanpa ikon launcher).

## Cara kerja
1. **Aksesibilitas (`AdAccessibilityService`)** memantau kejadian jendela di perangkat:
   - `BG_LAUNCH`: jendela aplikasi muncul ke depan tanpa interaksi sentuh/klik dalam 2,5 detik terakhir.
   - `OVERLAY`: jendela sistem/melayang atau toast dari aplikasi lain.
   - `AD_SDK`: activity milik SDK iklan dikenal (Google AdMob, Meta Audience Network, Unity Ads, AppLovin, Mintegral, Pangle, ironSource, dst.) beserta cuplikan teks pendek dari jendela iklan tersebut.
2. **Riwayat Penggunaan (`Audit.scanUsage`)** memeriksa kejadian `MOVE_TO_FOREGROUND` dalam 24 jam terakhir untuk menemukan aplikasi tanpa ikon launcher (`USAGE_HIDDEN`).
3. **Database lokal (`AdDb`)** menyimpan catatan kejadian secara lokal di SQLite (`ad.db`).

## Antarmuka (3 Tab)
- **STATUS**: status layanan aksesibilitas, waktu aktif terakhir (*last beat*), izin Aksesibilitas & Akses Penggunaan, tombol ke pengaturan, pemindaian riwayat 24 jam, serta daftar aplikasi berizin melayang / tanpa ikon.
- **TERSANGKA**: peringkat tersangka yang dihitung dari kejadian `AD_SDK`, menampilkan nama SDK iklan dan cuplikan terakhir. Ketuk untuk membuka Info Aplikasi; tahan untuk mencopot pemasangan.
- **LOG**: riwayat kejadian dengan filter **Hanya iklan SDK** / **Semua** dan pewarnaan per jenis sumber.

## Privasi & Izin
- `BIND_ACCESSIBILITY_SERVICE`: mendeteksi jendela/iklan yang muncul dan membaca cuplikan teks pendek hanya pada jendela iklan/melayang (tidak pada aplikasi biasa).
- `PACKAGE_USAGE_STATS`: opsional, untuk pemindaian riwayat 24 jam aplikasi tanpa ikon launcher.
- `QUERY_ALL_PACKAGES`: membaca label dan daftar aplikasi terpasang untuk audit lokal.
- Tidak ada koneksi internet, tidak ada DNS check, tidak ada notifikasi, dan tidak ada watchdog job.

## Build
GitHub Actions (`.github/workflows/build.yml`) membangun APK tiap push ke `main`; tag `vX.Y.Z` membuat Release. Keystore tetap di `ci/ci.keystore` agar tanda tangan APK konsisten antar rilis.

Lokal: `gradle assembleRelease` (Gradle 8.7+, JDK 17, Android SDK 34).

## Lisensi
MIT
