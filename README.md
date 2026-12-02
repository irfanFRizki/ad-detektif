# Ad Detektif

Aplikasi Android untuk melacak **aplikasi mana yang memunculkan iklan saat tidak ada aplikasi yang dibuka** (iklan pop-up/melayang/layar penuh dari latar belakang).

## Cara kerja
| Sumber | Deteksi | Izin |
|---|---|---|
| `BG_LAUNCH` | Jendela aplikasi lain muncul di depan **tanpa klik/sentuhan pengguna** sebelumnya | Aksesibilitas |
| `OVERLAY` | Jendela sistem/melayang milik aplikasi lain (bisa juga toast) | Aksesibilitas |
| `AD_SDK` | Activity milik SDK iklan (AdMob, Unity Ads, AppLovin, dst.) tampil | Aksesibilitas |
| `USAGE_HIDDEN` | Riwayat 24 jam: aplikasi **tanpa ikon launcher** pernah tampil di layar | Akses Penggunaan |
| `NOTIF` | Notifikasi non-pesan (promosi) | Akses Notifikasi |

Tiap paket diberi **skor** (bobot × jumlah kejadian) + bonus jika punya izin "tampil di atas aplikasi lain" atau tidak punya ikon. Urutan teratas = tersangka utama. Ketuk untuk membuka Info Aplikasi (matikan izin overlay / copot); tahan untuk langsung copot.

> Deteksi "tanpa dibuka" adalah heuristik (tidak ada klik dalam 2,5 detik terakhir). Berpindah aplikasi lewat gesture/recents bisa terhitung palsu — yang penting adalah paket yang **berulang** muncul.

## Blokir iklan lewat DNS pribadi (v0.2.0)
Kartu **DNS Pribadi** menampilkan status dan mengisi nama host `dns.adguard.com` (iklan terblokir di semua aplikasi, internet tetap normal). Tombol aktifkan butuh izin sekali: `adb shell pm grant id.irfan.addetektif android.permission.WRITE_SECURE_SETTINGS`. Tanpa itu, isi manual di Setelan → DNS pribadi.

## Fitur v0.4.0
- **Pengalih DNS otomatis** — AdGuard di data seluler/WiFi biasa; jika WiFi (mis. router ber-adblock) gagal tersambung, pindah ke mode Otomatis dan mengingat WiFi itu.
- **Pemindai SDK iklan** — tab SDK membaca manifest semua aplikasi (tanpa menjalankannya).
- **Notifikasi iklan tertangkap** — "Movie menampilkan iklan Mintegral".
- **Efektivitas DNS** — iklan per jam dengan vs tanpa proteksi; tanda "lolos DNS" per aplikasi.
- **Pengingat layanan mati** — status layanan, pemeriksa berkala 15 menit, tombol Autostart/Baterai MIUI.

## Privasi
Semua data **lokal** (SQLite di HP), tidak ada internet. Yang dicatat: nama paket, nama kelas/judul notifikasi, dan — hanya untuk jendela iklan/melayang — cuplikan teks pendek (maks. 6 potongan) agar tahu iklan apa yang tampil. Teks aplikasi biasa tidak dibaca. Kolom sandi diabaikan.

## Pasang
1. Unduh APK dari **Releases**, pasang.
2. Buka app → aktifkan Aksesibilitas, Akses Penggunaan, Akses Notifikasi.
3. Android 13+: jika tombol aktifkan abu-abu → Info Aplikasi → ⋮ → *Izinkan setelan terbatas*.
4. Matikan penghematan baterai untuk app ini agar layanan tidak dimatikan sistem.
5. Tunggu iklan muncul, lalu buka app dan lihat daftar **Tersangka**.

## Build
GitHub Actions (`.github/workflows/build.yml`) membangun APK tiap push ke `main`; tag `vX.Y.Z` membuat Release. Keystore tetap ada di `ci/` agar update APK bisa menimpa versi lama.

Lokal: `gradle assembleRelease` (Gradle 8.7+, JDK 17, Android SDK 34).

## Lisensi
MIT
