# Ad Detektif

Pemantau real-time Android untuk melacak aplikasi yang memunculkan iklan secara tiba-tiba tanpa dibuka pengguna (iklan pop-up/interstitial, jendela melayang, toast, atau aplikasi tersembunyi tanpa ikon launcher).

## Cara kerja (3 lapis, ringan)
1. **Riwayat penggunaan 72 jam (tanpa layanan latar belakang)** — membaca riwayat Android (Akses Penggunaan), mencari activity milik SDK iklan yang pernah tampil, dan mencatat **konteksnya**: "saat memakai <app>", "tepat setelah layar menyala", atau "dari layar utama (tanpa app dibuka)". Ini menjawab kasus iklan muncul sendiri atau saat membuka aplikasi lain, tanpa membuat HP panas dan tanpa mengganggu mBanking.
2. **Pindai SDK statis** — membaca manifest semua aplikasi dan menampilkan yang memuat SDK iklan.
3. **Pantau sementara (opsional)** — layanan Aksesibilitas real-time dengan **timer 30 mnt / 2 jam / 6 jam** lalu mati sendiri (`disableSelf`) + tombol matikan. Konfigurasi sudah dilangsingkan (tanpa `typeWindowContentChanged`). Matikan sebelum membuka mBanking.

Riwayat Android hanya menyimpan beberapa hari, jadi pindai rutin lebih berguna daripada menunggu lama.

## Antarmuka (6 Tab)
STATUS (izin, pantau sementara, scan riwayat, audit) · TERSANGKA (peringkat iklan SDK + konteks) · SDK (pindai statis) · LOG · WASPADA (indikator risiko aplikasi lokal) · OPENWRT (rekam manual Query Log).

Di OPENWRT, masukkan IP/host router saja; aplikasi menambahkan `http://`. Setelah login LuCI dan Query Log berhasil diverifikasi, kredensial disembunyikan hingga pengguna memilih ubah/sambungkan ulang. Pilih app dan mulai rekaman manual sebelum membuka app. Laporan menampilkan domain query saat tersedia; jika tidak, target domain dari rule ditandai `(dari rule)` dan bukan hostname query yang terverifikasi. Laporan juga mencakup tipe DNS, client, reason, rule, service, upstream, status, dan waktu pemrosesan; simpan hasil sebagai `.md` atau bagikan teks. Query Log dibatasi ke 1000 entri terbaru. Ini hanya korelasi berdasarkan IP klien dan waktu; tidak membuktikan app tertentu membuat permintaan DNS, dan reason non-blocked tidak membuktikan koneksi berhasil.
## Lapor iklan (satu ketukan)
Saat iklan baru muncul, ketuk **Iklan muncul sekarang!** di tab STATUS, atau tambahkan ubin **Iklan muncul!** ke panel Quick Settings dan ketuk dari sana tanpa membuka app. Ad Detektif membaca riwayat penggunaan 5 menit terakhir dan menunjuk tersangka: activity SDK iklan, app tanpa ikon launcher, app berizin melayang yang aktif, plus SDK iklan terpasang dari hasil pindai SDK. Tanpa layanan latar belakang. Hasilnya indikator, bukan vonis; jika OpenWrt sudah tersambung, domain yang diakses HP ini pada ±1 menit sebelum laporan ikut dicocokkan otomatis dari Query Log AdGuard (domain iklan yang lolos ditandai merah); kalau belum tersambung, ada tombol **Cocokkan Query Log** di kartu laporan.

## Iklan sistem Xiaomi/HyperOS
Di HP Xiaomi/Redmi/POCO, bagian ini muncul di tab STATUS. Iklan sering datang dari komponen sistem (MSA = MIUI System Ads dan app bawaan seperti Keamanan, Tema, Musik, Mi Browser), bukan dari aplikasi pihak ketiga, jadi tidak muncul di tab SDK. **Periksa komponen iklan sistem** menampilkan komponen yang ada, berapa kali tampil di layar dalam 72 jam (butuh Akses Penggunaan), dan langkah mematikannya. Langkah utama: cabut otorisasi **msa** lalu matikan iklan personal; jalur menu bisa berbeda per versi dan wilayah. Aplikasi tidak mengubah pengaturan sistem apa pun dan tidak bisa membaca status pencabutan msa (data itu milik sistem), jadi "Paket: terpasang" tidak berarti iklannya masih jalan. Ketuk **Tandai: sudah kumatikan** setelah mengikuti langkahnya; hitungan "Sejak ditandai" menunjukkan apakah komponen masih muncul di layar setelah itu.

## Cara memakai
1. **Pasang APK** dari halaman [Releases](../../releases). Jika Play Protect memblokir, pilih "Tetap instal" (APK ditandatangani keystore CI, bukan Play Store).
2. **Beri izin Akses Penggunaan** (tab STATUS → buka pengaturan → aktifkan Ad Detektif). Ini satu-satunya izin yang dibutuhkan untuk riwayat.
3. Ketuk **Scan riwayat iklan**. Animasi radar berjalan, lalu hasilnya muncul.
4. Buka tab **TERSANGKA**: hanya aplikasi dengan bukti SDK iklan. Tiap kartu menampilkan nama SDK, activity iklan, waktu, dan konteks ("dari layar utama (tanpa app dibuka)", "saat memakai X", "tepat setelah layar menyala").
5. Buka tab **SDK** → "Pindai SDK iklan di semua aplikasi" untuk melihat aplikasi yang *memuat* SDK iklan (bukti SDK ada, bukan bukti iklan tampil).
6. Buka tab **WASPADA** lalu ketuk **Pindai aplikasi**. Kartu menunjukkan tingkat, skor, alasan, dan waktu pindai; ketuk untuk membuka Info App atau tahan untuk membuka dialog copot.
7. **Ketuk** kartu tersangka untuk membuka Info App (cabut izin melayang, dll). **Tahan** untuk mencopot.
8. Opsional: **Pantau sementara** (30 mnt / 2 jam / 6 jam, mati otomatis) untuk menangkap iklan real-time. **Matikan sebelum membuka mBanking.**
9. Selesai memburu iklan? Copot Ad Detektif; aplikasi ini dirancang sekali pakai.

Batas: Android hanya menyimpan riwayat beberapa hari; banner di dalam tampilan game sendiri tidak bisa diberi nama.

## Tampilan
> Gambar di bawah adalah **ilustrasi** yang dirender dari desain UI dengan data contoh, bukan tangkapan layar perangkat asli.

| STATUS | TERSANGKA | SDK | LOG |
|---|---|---|---|
| ![](docs/screenshots/1-status.png) | ![](docs/screenshots/2-tersangka.png) | ![](docs/screenshots/3-sdk.png) | ![](docs/screenshots/4-log.png) |

Animasi radar saat memindai: ![](docs/screenshots/5-pindai-radar.png)

## Privasi & Izin
- `BIND_ACCESSIBILITY_SERVICE`: mendeteksi jendela/iklan yang muncul dan membaca cuplikan teks pendek hanya pada jendela iklan/melayang (tidak pada aplikasi biasa).
- `PACKAGE_USAGE_STATS`: untuk pemindaian riwayat 72 jam (iklan SDK dan aplikasi tanpa ikon launcher).
- `QUERY_ALL_PACKAGES`: membaca label dan daftar aplikasi terpasang untuk audit lokal.
- WASPADA memeriksa package, sumber pemasangan, waktu pemasangan, izin SMS yang diminta dan diberikan, layanan Aksesibilitas dan listener notifikasi aktif, admin perangkat, ikon launcher, izin overlay, serta izin meminta pemasangan aplikasi. Daftar bahaya lokal kosong secara bawaan; hanya entri package yang diverifikasi dan disertai sumber boleh ditambahkan ke `app/src/main/assets/daftar_bahaya.txt`. Default SMS dikecualikan dari hasil. Skor adalah indikator untuk ditinjau, bukan vonis; data tidak diunggah dan tidak ada izin manifest baru.
- Tab OPENWRT menghubungkan ke endpoint RemotWRT `adguard_querylog` untuk laporan manual; membutuhkan izin `INTERNET`. Kredensial dan cookie sesi disimpan terenkripsi Android Keystore. Data tetap lokal sampai pengguna memilih tujuan berbagi di Android Sharesheet.
- Tidak ada DNS check otomatis, notifikasi, atau watchdog job.
- Aksesibilitas hanya aktif sementara; aplikasi bank sering menolak berjalan saat Aksesibilitas aktif.

## Build
GitHub Actions (`.github/workflows/build.yml`) membangun APK tiap push ke `main`; tag `vX.Y.Z` membuat Release. Keystore tetap di `ci/ci.keystore` agar tanda tangan APK konsisten antar rilis.

Lokal: `gradle assembleRelease` (Gradle 8.7+, JDK 17, Android SDK 34).

## Lisensi
MIT
