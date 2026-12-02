# Ad Detektif

Pemindai aplikasi Android sekali pakai untuk menemukan aplikasi terpasang yang menyertakan SDK iklan (AdMob, Meta Audience Network, Unity Ads, AppLovin, Mintegral, Pangle, ironSource, dst.).

## Cara kerja
1. Ketuk **Pindai sekarang**.
2. Aplikasi membaca komponen manifest (`activity`, `service`, `receiver`, `provider`, `meta-data`) dari aplikasi terpasang secara statis tanpa menjalankannya.
3. Hasil ditampilkan dalam daftar kartu berisi nama aplikasi, package name, dan SDK iklan yang terdeteksi:
   - **Ketuk** kartu → buka Info Aplikasi (untuk menonaktifkan/mencopot secara manual).
   - **Tahan** kartu → langsung buka dialog copot pemasangan (`ACTION_DELETE`).
4. Setelah selesai, tersedia tombol **Hapus aplikasi ini** untuk mencopot Ad Detektif sendiri.

## Privasi & Izin
- Hanya meminta izin `QUERY_ALL_PACKAGES` untuk membaca daftar komponen aplikasi terpasang.
- Tidak ada layanan latar belakang, tidak ada database, tidak ada log kejadian, dan tidak ada koneksi internet.

## Build
GitHub Actions (`.github/workflows/build.yml`) membangun APK tiap push ke `main`; tag `vX.Y.Z` membuat Release. Keystore tetap di `ci/ci.keystore` agar tanda tangan APK konsisten antar rilis.

Lokal: `gradle assembleRelease` (Gradle 8.7+, JDK 17, Android SDK 34).

## Lisensi
MIT
