# Ad Detektif

Pelacak iklan Android yang muncul tanpa dibuka: pop-up/interstitial dari SDK iklan, jendela melayang, toast, aplikasi tanpa ikon launcher, sampai iklan sistem Xiaomi/HyperOS.

[![Build APK](https://github.com/irfanFRizki/ad-detektif/actions/workflows/build.yml/badge.svg)](https://github.com/irfanFRizki/ad-detektif/actions/workflows/build.yml)
[![Rilis](https://img.shields.io/github/v/release/irfanFRizki/ad-detektif)](https://github.com/irfanFRizki/ad-detektif/releases)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84)
[![Lisensi: MIT](https://img.shields.io/badge/lisensi-MIT-blue)](LICENSE)

## Ringkasan

Iklan yang muncul sendiri sulit dilacak karena sumbernya sering bukan aplikasi yang sedang kamu buka. Ad Detektif membaca jejak yang ditinggalkan Android (riwayat penggunaan, manifest aplikasi, izin) lalu menunjuk **tersangka beserta buktinya**.

- **Tanpa layanan latar belakang secara bawaan.** Pemindaian hanya membaca riwayat Android saat kamu memintanya, jadi HP tidak panas dan mBanking tidak terganggu.
- **Pantau real-time bersifat sementara.** Layanan Aksesibilitas opsional, dengan timer 30 mnt / 2 jam / 6 jam, lalu mati sendiri.
- **Data tetap di HP.** Tidak ada akun, analitik, atau iklan. Satu-satunya akses jaringan adalah tab OPENWRT ke router milikmu sendiri.
- **Hasil adalah indikator, bukan vonis.** Setiap kartu menjelaskan alasan dan batas buktinya.

## Fitur

| Tab | Fungsi |
|---|---|
| **STATUS** | Lapor iklan satu ketukan (juga lewat ubin Quick Settings), pemeriksa iklan sistem Xiaomi/HyperOS, pantau sementara, mode mBanking, status izin, scan riwayat 72 jam, audit izin melayang dan aplikasi tanpa ikon, riwayat versi |
| **TERSANGKA** | Peringkat aplikasi berdasarkan bukti SDK iklan, lengkap dengan nama SDK, activity, waktu, dan konteks; aksi cepat per kartu |
| **SDK** | Pindai manifest semua aplikasi untuk SDK iklan; deteksi kloning dan sideload |
| **LOG** | Log kejadian (hanya iklan SDK atau semua) dan heatmap jam kemunculan iklan |
| **WASPADA** | Indikator risiko aplikasi lokal (sumber pemasangan, izin SMS, Aksesibilitas, admin perangkat, dll.) |
| **OPENWRT** | Rekam manual Query Log AdGuard Home lewat router OpenWrt, hasilnya laporan Markdown |

## Tampilan

> Gambar di bawah adalah **ilustrasi**, bukan tangkapan layar perangkat asli. Tampilannya dirender dari desain UI (warna, ukuran font, dan teks mengikuti kode) dengan **data contoh fiktif**. Sumbernya [`docs/render_screenshots.py`](docs/render_screenshots.py). Ingin tangkapan asli? Ganti berkas di `docs/screenshots/` dengan nama yang sama.

<table>
  <tr>
    <td align="center"><b>STATUS</b><br><sub>Lapor iklan + domain Query Log</sub><br><img src="docs/screenshots/1-status.png" width="230" alt="Tab STATUS: laporan iklan dengan tersangka dan domain Query Log"></td>
    <td align="center"><b>STATUS</b><br><sub>Iklan sistem Xiaomi/HyperOS</sub><br><img src="docs/screenshots/2-iklan-sistem.png" width="230" alt="Pemeriksa iklan sistem Xiaomi dengan hitungan tampil dan langkah mematikan"></td>
    <td align="center"><b>STATUS</b><br><sub>Pantau sementara + mode mBanking</sub><br><img src="docs/screenshots/3-pantau-mbanking.png" width="230" alt="Pantau sementara dengan timer, mode mBanking, dan status izin"></td>
  </tr>
  <tr>
    <td align="center"><b>TERSANGKA</b><br><sub>Peringkat iklan SDK</sub><br><img src="docs/screenshots/4-tersangka.png" width="230" alt="Tab TERSANGKA: kartu aplikasi dengan SDK iklan, riwayat, dan aksi cepat"></td>
    <td align="center"><b>SDK</b><br><sub>Pindai manifest + kloning</sub><br><img src="docs/screenshots/5-sdk.png" width="230" alt="Tab SDK: aplikasi berisi SDK iklan dan kandidat kloning atau sideload"></td>
    <td align="center"><b>LOG</b><br><sub>Heatmap jam iklan</sub><br><img src="docs/screenshots/6-log.png" width="230" alt="Tab LOG: heatmap jam iklan dan daftar kejadian"></td>
  </tr>
  <tr>
    <td align="center"><b>WASPADA</b><br><sub>Aplikasi berisiko</sub><br><img src="docs/screenshots/7-waspada.png" width="230" alt="Tab WASPADA: aplikasi dengan tingkat TINGGI, SEDANG, dan RENDAH"></td>
    <td align="center"><b>OPENWRT</b><br><sub>Rekam manual Query Log</sub><br><img src="docs/screenshots/8-openwrt.png" width="230" alt="Tab OPENWRT: koneksi router, rekam manual, dan laporan Markdown"></td>
    <td align="center"><b>Pindai</b><br><sub>Animasi radar</sub><br><img src="docs/screenshots/9-pindai-radar.png" width="230" alt="Animasi radar saat memindai SDK iklan"></td>
  </tr>
</table>

## Cara kerja

### 1. Riwayat penggunaan 72 jam
Membaca riwayat Android (Akses Penggunaan), mencari activity milik SDK iklan yang pernah tampil, dan mencatat **konteksnya**:

- "saat memakai *app*" (beserta selisih detiknya),
- "tepat setelah layar menyala/dibuka kunci (tanpa membuka app)",
- "dari layar utama (tanpa app dibuka)",
- "di dalam aplikasi itu sendiri".

Skor di tab TERSANGKA hanya berasal dari iklan SDK yang terbukti (5 poin per kejadian, dihitung maksimal 20 kejadian per aplikasi). Aplikasi tanpa ikon launcher yang pernah tampil dicatat di LOG ("Semua"), tetapi tidak menaikkan skor tersangka.

### 2. Pindai SDK statis
Membaca manifest semua aplikasi dan menampilkan yang memuat SDK iklan: AdMob, Meta Audience Network, Unity Ads, AppLovin, Vungle/Liftoff, ironSource, Pangle, Mintegral, StartApp, InMobi, Chartboost, PubNative, AdColony, MoPub, Fyber, dan Smaato, ditambah nama activity umum (`AdActivity`, `InterstitialActivity`). Ini membuktikan SDK **ada**, bukan bahwa iklannya tampil.

### 3. Lapor iklan (satu ketukan)
Saat iklan baru muncul, ketuk **Iklan muncul sekarang!** di tab STATUS, atau tambahkan ubin **Iklan muncul!** ke panel Quick Settings dan ketuk dari sana tanpa membuka app. Ad Detektif membaca riwayat 5 menit terakhir dan menyusun kandidat (maksimal 5; 20 laporan terakhir disimpan):

| Bukti | Skor |
|---|---|
| Activity SDK iklan tampil | 100 |
| App tanpa ikon launcher tampil | 60 |
| App berizin melayang yang aktif | 35 |
| Memuat SDK iklan (dari hasil pindai SDK) | 25 |
| App terakhir yang dipakai (konteks, bukan bukti) | 15 |

Bukti yang lebih baru mendapat bonus: +20 jika ≤ 30 detik sebelum laporan, +10 jika ≤ 2 menit.

Jika OpenWrt sudah tersambung, domain yang diakses HP ini pada ±1 menit sebelum laporan ikut dicocokkan dari Query Log AdGuard (domain iklan yang **lolos** ditandai merah). Jika belum, ada tombol **Cocokkan Query Log** di kartu laporan.

### 4. Pantau sementara (opsional)
Layanan Aksesibilitas real-time dengan timer 30 mnt / 2 jam / 6 jam, lalu mati sendiri (`disableSelf`); ada juga tombol matikan. Layanan hanya memantau perubahan jendela, notifikasi/toast, dan ketukan (tanpa `typeWindowContentChanged`).

Jenis kejadian yang muncul di tab LOG:

| Jenis | Arti | Sumber |
|---|---|---|
| `AD_SDK` | activity milik SDK iklan tampil (+ nama SDK dan konteks/cuplikan teks) | scan riwayat, pantau sementara |
| `OVERLAY` | jendela melayang atau toast dari aplikasi lain | pantau sementara |
| `BG_LAUNCH` | jendela dari paket lain tanpa ketukan pengguna dalam 2,5 detik terakhir | pantau sementara |
| `USAGE_HIDDEN` | tampil di layar tapi tanpa ikon launcher | scan riwayat |

Cuplikan teks hanya dibaca dari jendela iklan/melayang (maks. 200 karakter, kolom sandi dilewati), tidak dari aplikasi biasa. **Matikan sebelum membuka mBanking**: aplikasi bank sering menolak berjalan saat Aksesibilitas aktif. Tombol **mode mBanking** mematikan layanan itu sekali ketuk.

## Iklan sistem Xiaomi/HyperOS

Di HP Xiaomi/Redmi/POCO (atau jika komponennya terpasang), bagian ini muncul di tab STATUS. Iklan sering datang dari komponen sistem, bukan aplikasi pihak ketiga, jadi tidak muncul di tab SDK. **Periksa komponen iklan sistem** mendaftar komponen yang dikenal (MSA dua varian, Analytics, Keamanan, Tema, Musik, Mi Browser, Mi Video, Unduhan, App Vault, Glance, GetApps), berapa kali masing-masing tampil di layar dalam 72 jam, dan langkah mematikannya.

Langkah utama: cabut otorisasi **msa**, lalu matikan iklan personal. Jalur menu bisa berbeda per versi dan wilayah. Ad Detektif tidak mengubah pengaturan sistem apa pun dan tidak bisa membaca status pencabutan msa (data itu milik sistem), jadi "Paket: terpasang" tidak berarti iklannya masih jalan. Ketuk **Tandai: sudah kumatikan** setelah mengikuti langkahnya; hitungan "Sejak ditandai" menunjukkan apakah komponen masih muncul di layar setelah itu.

## Cara memakai

1. **Pasang APK** dari halaman [Releases](https://github.com/irfanFRizki/ad-detektif/releases) (butuh Android 8.0+). Jika Play Protect memblokir, pilih "Tetap instal"; APK ditandatangani keystore CI, bukan Play Store.
2. **Beri izin Akses Penggunaan**: tab STATUS → bagian IZIN → *Aktifkan* → pilih Ad Detektif. Ini satu-satunya izin yang dibutuhkan untuk riwayat.
3. **Iklan baru saja muncul?** Ketuk **Iklan muncul sekarang!** (atau ubin Quick Settings) dan baca tersangkanya.
4. **Pemeriksaan rutin:** ketuk **Scan riwayat iklan**, lalu buka tab **TERSANGKA**. Tiap kartu menampilkan nama SDK, activity iklan, waktu, dan konteks. Riwayat Android hanya bertahan beberapa hari, jadi pindai rutin lebih berguna daripada menunggu lama.
5. Tab **SDK** → *Pindai SDK iklan di semua aplikasi* untuk melihat aplikasi yang *memuat* SDK iklan; di bawahnya ada *Pindai kloning / sideload*.
6. Tab **WASPADA** → *Pindai aplikasi*. Kartu menunjukkan tingkat, skor, dan alasan.
7. **Bertindak:** ketuk kartu untuk membuka Info App (cabut izin melayang, dll.), **tahan** untuk mencopot. Kartu di TERSANGKA juga punya *Cabut izin melayang*, *Hentikan paksa*, dan *Bersihkan log*.
8. Opsional: **Pantau sementara** untuk menangkap iklan real-time. Matikan sebelum membuka mBanking.
9. Selesai memburu iklan? Copot Ad Detektif; aplikasi ini dirancang sekali pakai.

> **Android 13+:** jika tombol aktifkan Aksesibilitas abu-abu, buka Info Aplikasi Ad Detektif → menu ⋮ → "Izinkan setelan terbatas", lalu ulangi.

### WASPADA: cara menilai

Skor menjumlahkan indikator lokal: dipasang dari luar toko resmi (2), bisa membaca/menerima SMS (4), bisa mengirim SMS (2), Aksesibilitas aktif (3), akses notifikasi aktif (3), admin perangkat aktif (3), tanpa ikon launcher (2), izin tampil di atas aplikasi lain (1), bisa meminta pemasangan aplikasi (1), nama menyerupai umpan penipuan (paket, resi, kurir, tilang, undangan, foto) dan baru dipasang ≤ 7 hari dari luar toko (2), cocok daftar bahaya lokal (10).

Tingkat **TINGGI** untuk skor ≥ 8 atau aplikasi dari luar toko resmi yang bisa membaca SMS, **SEDANG** untuk ≥ 4, **RENDAH** untuk ≥ 2. Aplikasi sistem, paket inti Android/Google, aplikasi yang ditandatangani platform, dan aplikasi SMS bawaan dikecualikan. Daftar bahaya lokal (`app/src/main/assets/daftar_bahaya.txt`) kosong secara bawaan; hanya package yang diverifikasi manual dan disertai sumber yang boleh ditambahkan. Skor adalah petunjuk untuk ditinjau, bukan vonis.

## Tab OPENWRT: Query Log AdGuard

Untuk korelasi DNS, tab ini mengambil **Query Log AdGuard Home** lewat modul LuCI RemotWRT di router OpenWrt (`/cgi-bin/luci/admin/services/remotbot/adguard_querylog`).

1. Isi **IP/host router saja** (misalnya `192.168.1.1`); aplikasi menambahkan `http://`, lalu isi username dan password LuCI. Setelah login dan Query Log berhasil diverifikasi, kredensial disembunyikan sampai kamu memilih *Ubah koneksi*.
2. Pilih aplikasi target (ada kotak cari), ketuk **Mulai rekam & buka app**, pakai aplikasinya, kembali, lalu ketuk **Selesai — ambil Query Log**. HP harus satu jaringan dengan router.
3. Simpan laporan sebagai `.md` atau bagikan teksnya.

Laporan menampilkan domain query bila tersedia; jika tidak, domain dari rule ditandai `(dari rule)` dan **bukan** hostname query yang terverifikasi. Kolom lain: tipe DNS, client, reason, rule, service, upstream, status, dan waktu pemrosesan. Query Log dibatasi ke 1000 entri terbaru (router bisa memberi lebih sedikit).

Ini hanya korelasi berdasarkan IP klien (IPv4/IPv6) dan waktu: tidak membuktikan aplikasi tertentu membuat permintaan DNS, dan reason non-blocked tidak membuktikan koneksi berhasil.

## Privasi & izin

| Izin / akses | Dipakai untuk |
|---|---|
| `PACKAGE_USAGE_STATS` (Akses Penggunaan) | Scan riwayat 72 jam, Lapor iklan, pemeriksa iklan sistem |
| `QUERY_ALL_PACKAGES` | Membaca daftar dan label aplikasi untuk audit, pindai SDK, WASPADA, deteksi kloning, dan deteksi aplikasi bank |
| `INTERNET` | Hanya tab OPENWRT dan pencocokan Query Log di Lapor iklan, ke router yang kamu isi sendiri |
| Layanan Aksesibilitas (`BIND_ACCESSIBILITY_SERVICE`), opsional | Pantau sementara; aktif hanya saat kamu menyalakannya dan mati sendiri sesuai timer |
| Ubin Quick Settings (`BIND_QUICK_SETTINGS_TILE`) | Tombol "Iklan muncul!" di panel cepat |

- Semua data (log SQLite, laporan, hasil pindai) tersimpan lokal; `allowBackup` dimatikan. Hasil pemindaian dan laporan hanya keluar dari HP jika kamu membagikannya lewat Sharesheet Android.
- WASPADA tidak meminta izin baru; ia memeriksa package, sumber pemasangan, waktu pasang, izin SMS, layanan Aksesibilitas dan listener notifikasi aktif, admin perangkat, ikon launcher, izin melayang, dan izin meminta pemasangan aplikasi. Default SMS dikecualikan.
- Kredensial dan cookie sesi router disimpan terenkripsi (AES-GCM, kunci di Android Keystore).
- Koneksi ke router memakai **HTTP biasa** (bukan HTTPS), jadi username dan password LuCI terkirim tanpa enkripsi di jaringanmu. Pakai hanya di jaringan yang kamu percaya.
- Tidak ada proses di latar belakang: tidak ada notifikasi atau watchdog job, dan pencocokan DNS hanya berjalan saat kamu mengetuk Lapor iklan atau mengambil Query Log secara manual.

## Batasan

- Android hanya menyimpan riwayat penggunaan beberapa hari; kejadian lebih lama tidak bisa dibaca.
- Banner di dalam tampilan game itu sendiri tidak bisa diberi nama sumbernya.
- Skor dan tingkat risiko adalah indikator. Hasil Query Log hanya korelasi IP dan waktu.
- Hitungan "tampil di layar" untuk iklan sistem tidak mencakup layanan latar belakang (seperti msa) yang aktif tanpa pernah tampil di layar, jadi 0× bukan bukti bersih.
- Antarmuka hanya tersedia dalam bahasa Indonesia.

## Pengembangan

**Stack:** Kotlin 1.9.24, Android Gradle Plugin 8.5.2, `compileSdk`/`targetSdk` 34, `minSdk` 26. UI dibangun dengan View lewat kode (tanpa XML layout, AndroidX, atau library pihak ketiga; hanya JUnit dan `org.json` untuk tes).

**Struktur** (`app/src/main/java/id/irfan/addetektif/`):

| Berkas | Isi |
|---|---|
| `MainActivity.kt` | Seluruh UI dan 6 tab |
| `AdAccessibilityService.kt` | Pantau sementara, timer, dan mati otomatis |
| `Core.kt` | Daftar SDK iklan, bobot skor, dedupe, dan filter paket sistem |
| `Audit.kt` | Audit izin melayang/tanpa ikon dan scan riwayat 72 jam |
| `AdDb.kt` | Log kejadian SQLite (± 3.000 kejadian terakhir) |
| `SdkScan.kt`, `CloneScan.kt` | Pindai manifest SDK dan heuristik kloning/sideload |
| `Lapor.kt`, `LaporTile.kt` | Lapor iklan dan ubin Quick Settings |
| `IklanSistem.kt` | Katalog komponen iklan Xiaomi/HyperOS |
| `Waspada.kt` | Skor risiko aplikasi |
| `BankProfile.kt`, `Heatmap.kt`, `RadarView.kt` | Mode mBanking, heatmap jam, animasi radar |
| `AdGuard.kt` | Klien LuCI/RemotWRT, Query Log, enkripsi Keystore |

**Tes:**

```bash
gradle testDebugUnitTest                # JUnit: Lapor, Waspada, IklanSistem, Query Log
python3 -m unittest discover -s tests   # logika parser/pencocokan Query Log (versi Python)
```

**Build lokal:** `gradle assembleRelease` (Gradle 8.7+, JDK 17, Android SDK 34; repo ini tidak menyertakan Gradle wrapper).

**CI dan rilis:** GitHub Actions ([`build.yml`](.github/workflows/build.yml)) menjalankan tes lalu membangun APK tiap push ke `main` (artifact `AdDetektif-apk`, versi `0.0.N-dev`). Tag `vX.Y.Z` membuat Release dengan `AdDetektif-X.Y.Z.apk`:

```bash
git tag v0.8.2 && git push origin v0.8.2
```

**Keystore:** `ci/ci.keystore` sengaja ada di repo agar tanda tangan APK konsisten antar rilis dan pembaruan bisa menimpa. Karena kuncinya publik, tanda tangan ini **bukan** bukti keaslian APK; unduh hanya dari halaman Releases repo ini.

**Ilustrasi README:** setelah mengubah tampilan, render ulang dengan `python docs/render_screenshots.py` (lihat petunjuk di dalam berkasnya).

Riwayat perubahan per versi ada di tab STATUS (bagian *Riwayat versi*) dan di halaman [Releases](https://github.com/irfanFRizki/ad-detektif/releases).

## Lisensi

[MIT](LICENSE)
