#!/usr/bin/env python3
"""Render ilustrasi UI Ad Detektif (HTML -> PNG 1080x2340) ke docs/screenshots/.

Gambar yang dihasilkan BUKAN tangkapan layar perangkat asli: warna, ukuran font (sp), padding, dan teks
mengikuti desain UI di MainActivity.kt, diisi data contoh fiktif. Densitas 2.75 (393x851 dp -> 1080x2340 px).
Jika tampilan di MainActivity.kt berubah, sesuaikan teks/tata letak di berkas ini lalu render ulang.

Pemakaian:
    pip install playwright pillow
    playwright install chromium          # atau: export CHROME_PATH=/usr/bin/google-chrome
    python docs/render_screenshots.py            # semua layar
    python docs/render_screenshots.py 6-log.png  # satu layar

Font yang dipakai: DejaVu Sans Mono (pasang fonts-dejavu-core jika belum ada).
"""
import html
import os
import sys
import tempfile
from pathlib import Path

from PIL import Image
from playwright.sync_api import sync_playwright

OUT = Path(__file__).resolve().parent / "screenshots"
TMP = Path(tempfile.mkdtemp(prefix="ad-detektif-"))
TMP.mkdir(parents=True, exist_ok=True)
OUT.mkdir(parents=True, exist_ok=True)

W, H, DSF = 393, 851, 2.75
TABS = ["STATUS", "TERSANGKA", "SDK", "LOG", "WASPADA", "OPENWRT"]

CSS = """
:root{--bg:#0B0F0C;--card:#141A16;--green:#39FF88;--cyan:#22D3EE;--red:#FF5C5C;--amber:#FFB84D;--text:#E6EDE8;--dim:#7B8A80;--stroke:#2D4436}
*{box-sizing:border-box;margin:0;padding:0}
html,body{width:393px;height:851px;overflow:hidden;background:var(--bg);font-family:'DejaVu Sans Mono',monospace;-webkit-font-smoothing:antialiased}
.phone{position:relative;width:393px;height:851px;display:flex;flex-direction:column;background:var(--bg)}
.statusbar{height:26px;flex:none;padding:0 14px;display:flex;justify-content:space-between;align-items:center;color:#fff;font-size:12.5px;background:var(--bg)}
.statusbar .r{display:flex;align-items:center;gap:6px}
.tag{position:absolute;top:29px;right:8px;z-index:20;font-size:9px;color:var(--amber);background:rgba(11,15,12,.78);padding:1px 5px;border-radius:3px;letter-spacing:.5px}
.outer{flex:1;min-height:0;display:flex;flex-direction:column;background:var(--bg)}
.scanpanel{flex:none;background:var(--card);padding:24px 16px 14px;display:flex;flex-direction:column;align-items:center}
.sv{flex:1;min-height:0;position:relative;overflow:hidden;background:radial-gradient(circle 314px at 50% -140px,#2A5D3E 0,rgba(42,93,62,0) 314px),var(--bg)}
.content{position:absolute;left:0;right:0;top:0;padding:28px 16px 40px}
.tv{font-family:inherit;line-height:normal;overflow-wrap:anywhere;white-space:normal}
.btn{display:flex;align-items:center;justify-content:center;min-height:48px;padding:0 8px;background:var(--green);color:var(--bg);font-weight:700;font-size:11px;border-radius:8px;text-align:center;line-height:normal}
.tbtn{display:flex;align-items:center;justify-content:center;min-height:48px;padding:0 8px;font-weight:700;font-size:11px;border-radius:8px;text-align:center;line-height:normal}
.tbtn.on{background:var(--green);color:var(--bg)}
.tbtn.off{background:var(--card);color:var(--green)}
.row{display:flex}
.card{position:relative;padding:10px 12px;border-radius:14px;border:1px solid var(--stroke);background:linear-gradient(135deg,#18271D,#101A14);margin-bottom:8px;box-shadow:0 1.5px 4px rgba(0,0,0,.45);overflow:hidden}
.card:before{content:"";position:absolute;left:0;right:0;top:0;height:3px;background:linear-gradient(90deg,rgba(57,255,136,0),rgba(57,255,136,.06),rgba(57,255,136,0))}
.bar{display:flex;height:5px;margin:6px 0 4px}
.tabs{flex:none;display:flex;padding:6px 4px;background:#101A14;border:1px solid var(--stroke);overflow:hidden;white-space:nowrap}
.tab{flex:none;height:44px;min-width:58px;margin:0 3px;border-radius:10px;font-size:11px;font-weight:700;display:flex;align-items:center;justify-content:center;background:var(--card);border:1px solid var(--stroke);color:var(--green)}
.tab.on{background:linear-gradient(180deg,rgba(57,255,136,.25),rgba(57,255,136,0)),linear-gradient(135deg,#2F8A56,#1E5A38);border-color:var(--green);color:var(--text);box-shadow:0 0 6px rgba(57,255,136,.25)}
.navbar{height:20px;flex:none;background:var(--bg);display:flex;align-items:center;justify-content:center}
.navbar i{display:block;width:112px;height:4px;border-radius:2px;background:#8b948e}
.edit{min-height:48px;display:flex;align-items:center;border-bottom:1.5px solid #5FB3A8;color:rgba(255,255,255,.87);font-size:16px;padding:0 4px;line-height:normal}
.edit.hint{color:rgba(255,255,255,.4)}
.edit.dis{color:rgba(255,255,255,.38);border-bottom:1.5px dotted #5FB3A8}
.spin{min-height:48px;display:flex;align-items:center;justify-content:space-between;border-bottom:1.5px solid #5FB3A8;color:rgba(255,255,255,.87);font-size:16px;padding:0 4px;line-height:normal}
.radar{position:relative;width:170px;height:170px}
"""

STATUSBAR = """
<div class="statusbar"><span>13:58</span><span class="r">
<svg width="16" height="12" viewBox="0 0 16 12"><path d="M1 11h2V8H1zM5 11h2V6H5zM9 11h2V3H9zM13 11h2V0h-2z" fill="#fff"/></svg>
<svg width="15" height="12" viewBox="0 0 15 12"><path d="M7.5 11 .6 4A9.8 9.8 0 0 1 7.5 1.4 9.8 9.8 0 0 1 14.4 4z" fill="#fff"/></svg>
<span style="font-size:12px">78%</span></span></div>"""


def esc(s):
    return html.escape(s, quote=False)


def tv(text, sp, color="text", bold=False, style=""):
    t = esc(text).replace("\n", "<br>")
    return (f'<div class="tv" style="font-size:{sp}px;color:var(--{color});'
            f'font-weight:{700 if bold else 400};{style}">{t}</div>')


def section(t, id_=""):
    i = f' id="{id_}"' if id_ else ""
    return f'<div{i}>' + tv(t, 12, "cyan", True, "padding:18px 0 6px") + "</div>"


def btn(t, style=""):
    return f'<div class="btn" style="{style}">{esc(t)}</div>'


def tbtn(t, on, style=""):
    return f'<div class="tbtn {"on" if on else "off"}" style="{style}">{esc(t)}</div>'


def card(*kids, style="", id_=""):
    i = f' id="{id_}"' if id_ else ""
    return f'<div class="card"{i} style="{style}">' + "".join(kids) + "</div>"


def row(*kids, style=""):
    return f'<div class="row" style="{style}">' + "".join(kids) + "</div>"


def bar(frac, color):
    f = max(0.03, min(1.0, frac)) * 100
    return (f'<div class="bar"><div style="width:{f}%;background:var(--{color})"></div>'
            f'<div style="flex:1"></div></div>')


def edit(text, hint=False, dis=False):
    cls = "edit" + (" hint" if hint else "") + (" dis" if dis else "")
    return f'<div class="{cls}">{esc(text)}</div>'


def spinner(text):
    return (f'<div class="spin"><span>{esc(text)}</span>'
            '<svg width="10" height="6" viewBox="0 0 10 6"><path d="M0 0h10L5 6z" fill="#9aa59e"/></svg></div>')


RADAR = """
<div class="radar">
 <div style="position:absolute;inset:2.18px;border-radius:50%;overflow:hidden">
  <div style="position:absolute;inset:0;border-radius:50%;transform:rotate(325deg);
   background:conic-gradient(from 90deg,rgba(57,255,136,0) 0%,rgba(57,255,136,0) 70%,rgba(57,255,136,.667) 100%)"></div>
 </div>
 <svg width="170" height="170" viewBox="0 0 170 170" style="position:absolute;left:0;top:0">
  <g fill="none">
   <circle cx="85" cy="85" r="82.82" stroke="rgba(57,255,136,.333)" stroke-width="1.09"/>
   <circle cx="85" cy="85" r="55.21" stroke="rgba(57,255,136,.333)" stroke-width="1.09"/>
   <circle cx="85" cy="85" r="27.61" stroke="rgba(57,255,136,.333)" stroke-width="1.09"/>
   <path d="M2.18 85h165.64M85 2.18v165.64" stroke="rgba(57,255,136,.2)" stroke-width=".73"/>
   <path d="M85 85 152.84 37.5" stroke="#39FF88" stroke-width="1.45" stroke-linecap="butt"/>
  </g>
 </svg>
</div>"""


def page(content, active, anchor=None, scan=None, tabs_dx=0):
    scanpanel = ""
    if scan:
        txt, col = scan
        scanpanel = ('<div class="scanpanel">' + RADAR +
                     tv(txt, 12, col, True, "text-align:center;padding:8px 8px 0") + "</div>")
    tabs = "".join(f'<div class="tab{" on" if i == active else ""}">{n}</div>' for i, n in enumerate(TABS))
    js = ""
    if anchor:
        js = ("<script>const c=document.querySelector('.content'),a=document.getElementById('%s');"
              "const dy=a.getBoundingClientRect().top-c.getBoundingClientRect().top;"
              "c.style.transform='translateY('+(-dy)+'px)';</script>") % anchor
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>{CSS}</style></head><body>
<div class="phone">
{STATUSBAR}<div class="tag">ILUSTRASI</div>
<div class="outer">
{scanpanel}
<div class="sv"><div class="content">{content}</div></div>
<div class="tabs" style="transform:translateX({tabs_dx}px)">{tabs}</div>
</div>
<div class="navbar"><i></i></div>
</div>{js}</body></html>"""


# ------------------------------------------------------------------ KONTEN PER LAYAR
def brand():
    icon = ('<div style="width:42px;height:42px;margin-right:10px;border-radius:12px;display:flex;align-items:center;'
            'justify-content:center;font-size:22px;color:var(--green);border:1px solid var(--green);'
            'background:linear-gradient(135deg,#1A4A2B,#0F2216);box-shadow:0 3px 8px rgba(0,0,0,.5)">◈</div>')
    return (row(icon, tv("AD DETEKTIF", 22, "green", True), style="align-items:center;padding-bottom:8px") +
            tv("Pelacak iklan yang muncul tanpa dibuka", 12, "dim", False, "padding-bottom:14px"))


def lapor_block():
    s = [section("LAPOR IKLAN")]
    s.append(card(
        tv("Iklan baru muncul? Ketuk tombol di bawah. Ad Detektif membaca riwayat 5 menit terakhir lalu menunjuk "
           "tersangka — tanpa layanan latar belakang, aman untuk mBanking.", 10, "dim"),
        btn("Iklan muncul sekarang!"),
        tv("Lebih cepat: tambahkan ubin “Iklan muncul!” ke panel Quick Settings (tarik panel dari atas → ikon pensil). "
           "Cukup ketuk ubin saat iklan tampil.", 10, "dim", False, "padding-top:6px")))
    s.append(card(
        tv("LAPORAN · 15/12 13:52:07", 11, "cyan", True),
        tv("1. Contoh Game B · skor 145", 12, "red", True, "padding-top:6px"),
        tv("• Activity iklan SDK Mintegral tampil 12 dtk sebelum laporan", 10, "dim"),
        tv("• Memuat SDK iklan: Mintegral, Unity Ads", 10, "dim"),
        tv("2. Contoh Aplikasi A · skor 60", 12, "amber", True, "padding-top:6px"),
        tv("• Berizin melayang dan aktif 41 dtk sebelum laporan", 10, "dim"),
        tv("• App terakhir yang dipakai sebelum laporan (konteks, bukan bukti)", 10, "dim"),
        tv("Skor hanya indikator; ketuk nama untuk membuka Info App.", 9, "dim", False, "padding-top:6px"),
        tv("DOMAIN DI QUERY LOG · ±1 MENIT SEBELUM LAPORAN", 10, "cyan", True, "padding:10px 0 2px"),
        tv("● ads.mintegral.com ×4 · LOLOS", 10, "red", True),
        tv("● googleads.g.doubleclick.net ×7 · DIBLOK", 10, "green", True),
        tv("● unityads.unity3d.com ×2 · DIBLOK", 10, "green", True),
        tv("○ api.contoh-game.id ×5 · LOLOS", 10, "dim"),
        tv("○ cdn.contoh-game.id ×3 · LOLOS", 10, "dim"),
        tv("Merah = domain iklan yang LOLOS. Hanya korelasi IP klien dan waktu; tidak membuktikan app tertentu yang "
           "meminta domain itu.", 9, "dim", False, "padding-top:4px")))
    return "".join(s)


LANGKAH_MSA = ('Pengaturan → Sidik jari, data wajah & kunci layar (atau Kata sandi & keamanan) → Otorisasi & pencabutan → '
               'matikan "msa" → Cabut. Perlu internet; jika gagal, ulangi beberapa kali lalu mulai ulang HP. '
               'Pengaturan → Aplikasi → msa → Notifikasi juga bisa dimatikan.')


def sistem_block():
    s = [section("IKLAN SISTEM XIAOMI · MSA & APP BAWAAN", "xiaomi")]
    s.append(card(
        tv("Di HP Xiaomi/HyperOS, iklan sering datang dari komponen sistem (MSA dan app bawaan), bukan dari aplikasi yang "
           "kamu pasang, jadi tidak muncul di tab SDK.", 10, "dim"),
        tv("LANGKAH UTAMA", 10, "cyan", True, "padding:8px 0 2px"),
        tv('1. Pengaturan → Sidik jari, data wajah & kunci layar (atau Kata sandi & keamanan) → Otorisasi & pencabutan → '
           'matikan "msa" → Cabut. Perlu internet; ulangi jika gagal.', 10, "text"),
        tv("2. Pengaturan → Privasi → Layanan iklan → matikan rekomendasi iklan personal. Ini hanya mengurangi "
           "personalisasi; jumlah iklan di app bawaan tidak berkurang.", 10, "text"),
        tv("Hanya iklan sistem Xiaomi yang terpengaruh; iklan dari aplikasi pihak ketiga tidak. Jalur menu bisa berbeda "
           "per versi dan wilayah.", 9, "dim", False, "padding-top:4px"),
        btn("Periksa komponen iklan sistem")))
    s.append(card(
        tv("CARA MEMBACA HASIL", 10, "cyan", True),
        tv('"Paket terpasang" BUKAN berarti iklannya masih jalan. Mencabut otorisasi msa tidak menghapus atau '
           'menonaktifkan app-nya, dan Android tidak mengizinkan Ad Detektif membaca status pencabutan itu. Ukuran yang '
           'bisa dipercaya: apakah komponen masih muncul di layar SETELAH kamu mematikannya.', 10, "text"),
        tv("Ditandai sudah dimatikan: 12/12 09:15:40. Pakai HP seperti biasa beberapa hari, lalu periksa lagi.",
           10, "dim", False, "padding-top:4px"),
        btn("Tandai ulang: sudah kumatikan (mulai dari sekarang)"),
        btn("Hapus tanda")))

    def komp(label, pkg, tampil, sejak, peran, langkah):
        k = [tv(label, 13, "text", True), tv(pkg, 9, "dim"), tv("Paket: terpasang", 10, "dim")]
        if tampil is None:
            k.append(tv("Tampil di layar (72 jam): 0×", 11, "dim", True))
        else:
            k.append(tv(f"Tampil di layar (72 jam): {tampil[0]}× · terakhir {tampil[1]}", 11, "amber", True))
        if sejak == 0:
            k.append(tv("Sejak ditandai: 0× (belum tampil lagi)", 11, "green", True))
        else:
            k.append(tv(f"Sejak ditandai: {sejak}× (MASIH tampil setelah dimatikan)", 11, "red", True))
        k += [tv(peran, 10, "dim"), tv("CARA MEMATIKAN: " + langkah, 9, "text", False, "padding-top:4px")]
        return card(*k)

    s.append(komp("MSA", "com.miui.msa.global", None, 0,
                  "MSA (MIUI System Ads) — layanan iklan sistem, sumber utama iklan di app bawaan", LANGKAH_MSA))
    s.append(komp("Keamanan", "com.miui.securitycenter", (14, "15/12 12:41:09"), 3,
                  "Keamanan — menampilkan rekomendasi/iklan di app dan menu Pembersih",
                  'Keamanan → ikon gir → matikan "Tampilkan rekomendasi"; buka menu Pembersih dan matikan juga di sana.'))
    s.append(komp("Tema", "com.android.thememanager", (5, "14/12 19:02:33"), 0,
                  "Tema — iklan dan rekomendasi konten",
                  'Tema → akun (kanan bawah) → ikon gir → matikan "Tampilkan iklan" dan rekomendasi personal.'))
    s.append(tv('Ketuk kartu untuk membuka Info App. "Tampil N×" hanya menghitung saat komponen itu muncul di layar. '
                'Layanan latar belakang seperti msa bisa aktif tanpa pernah tampil di layar, jadi 0× bukan bukti bersih.',
                9, "dim"))
    return "".join(s)


def pantau_block():
    s = []
    s.append('<div id="pantau" style="padding-top:10px">' + card(
        tv("● Memantau — mati otomatis ±27 menit lagi", 12, "green", True),
        tv("Matikan dulu sebelum membuka mBanking (aplikasi bank menolak berjalan saat Aksesibilitas aktif).",
           10, "amber"),
        tv("Durasi pantau (lalu mati sendiri):", 11, "dim", False, "padding:8px 0 4px"),
        row(tbtn("30 mnt", True, "flex:1;margin:0 2px"), tbtn("2 jam", False, "flex:1;margin:0 2px"),
            tbtn("6 jam", False, "flex:1;margin:0 2px")),
        btn("Matikan pemantauan sekarang", "margin-top:8px")) + "</div>")
    s.append(section("MODE MBANKING"))
    s.append(card(
        tv("Sekali ketuk: matikan Aksesibilitas sekarang juga agar aplikasi bank bisa dibuka tanpa risiko overlay/iklan "
           "muncul di atas sesi perbankan.", 10, "dim"),
        btn("Aktifkan mode mBanking (matikan Aksesibilitas)", "margin-top:6px")))
    s.append(section("IZIN"))
    s.append(tv("● Aksesibilitas (deteksi real-time)", 12, "green", False, "padding:4px 0"))
    s.append(tv("● Akses Penggunaan (riwayat 24 jam)", 12, "green", False, "padding:4px 0"))
    s.append(section("RIWAYAT 72 JAM (TANPA LAYANAN)"))
    s.append(btn("Scan riwayat iklan"))
    s.append(tv("Membaca riwayat Android: iklan SDK yang pernah tampil (beserta app yang sedang dipakai saat itu) dan app "
                "tanpa ikon. Tidak butuh layanan latar belakang. Butuh Akses Penggunaan.", 10, "dim", False,
                "padding-top:6px"))
    s.append(section("AUDIT IZIN & APLIKASI TERSEMBUNYI"))
    s.append(tv("3 aplikasi berizin melayang · 1 tanpa ikon launcher", 11, "dim", False, "padding-bottom:6px"))
    s.append(card(tv("Contoh Aplikasi A", 13, "text", True), tv("com.contoh.aplikasia", 10, "dim"),
                  tv("izin melayang", 11, "amber")))
    s.append(card(tv("Contoh Layanan D", 13, "text", True), tv("com.contoh.layanand", 10, "dim"),
                  tv("izin melayang · tanpa ikon", 11, "amber")))
    return "".join(s)


def status_page(anchor):
    content = brand() + lapor_block() + sistem_block() + pantau_block()
    return page(content, 0, anchor=anchor)


def ev(ts, sdk, cls, where):
    return tv(f"{ts} · iklan SDK\n[SDK: {sdk}] {cls} — {where}", 10, "text", False, "padding-top:3px")


def tersangka_page():
    acts = row(tbtn("Cabut izin melayang", False, "flex:1;margin:6px 3px 0 0;padding:0 4px"),
               tbtn("Hentikan paksa", False, "flex:1;margin:6px 3px 0 3px;padding:0 4px"),
               tbtn("Bersihkan log", False, "flex:1;margin:6px 0 0 3px;padding:0 4px"))

    def kartu(nama, pkg, n, color, frac, sdks, events, skor, last):
        k = [tv(nama, 15, "text", True), tv(pkg, 10, "dim"), tv(f"iklan SDK ×{n}", 11, color),
             bar(frac, color), tv("SDK iklan: " + sdks, 11, "cyan", True),
             tv("Iklan terakhir:", 10, "dim", True, "padding-top:4px")]
        k += events
        k.append(tv(f"skor {skor} · terakhir {last}  — ketuk: info app, tahan: copot", 10, "dim", False,
                    "padding-top:4px"))
        k.append(acts)
        return card(*k)

    c = btn("Scan riwayat iklan") + section("TERSANGKA (urut skor iklan SDK)")
    c += kartu("Contoh Game B", "com.contoh.gameb", 6, "red", 1.0, "Mintegral, Unity Ads", [
        ev("15/12 13:51:55", "Mintegral", "com.mbridge.msdk.reward.player.MBRewardVideoActivity",
           "dari layar utama (tanpa app dibuka)"),
        ev("15/12 12:07:31", "Unity Ads", "com.unity3d.services.ads.adunit.AdUnitActivity",
           "saat memakai Contoh Chat (6 dtk sebelumnya)"),
        ev("15/12 09:44:10", "Mintegral", "com.mbridge.msdk.reward.player.MBRewardVideoActivity",
           "tepat setelah layar menyala/dibuka kunci (tanpa membuka app)"),
        ev("14/12 21:20:03", "Mintegral", "com.mbridge.msdk.interstitial.view.MBInterstitialActivity",
           "di dalam aplikasi itu sendiri")], 30, "15/12 13:51:55")
    c += kartu("Contoh Aplikasi A", "com.contoh.aplikasia", 2, "amber", 1 / 3, "Google AdMob", [
        ev("15/12 10:30:12", "Google AdMob", "com.google.android.gms.ads.AdActivity", "di dalam aplikasi itu sendiri"),
        ev("14/12 18:02:44", "Google AdMob", "com.google.android.gms.ads.AdActivity",
           "di dalam aplikasi itu sendiri")], 10, "15/12 10:30:12")
    return page(c, 1)


def sdk_page(scan=None):
    def app(nama, pkg, sdks, n=0):
        k = [tv(nama, 14, "text", True), tv(pkg, 10, "dim"), tv("SDK: " + sdks, 11, "cyan")]
        if n:
            k.append(tv(f"pernah tampil ×{n}", 11, "red", True))
        return card(*k)

    c = btn("Pindai SDK iklan di semua aplikasi")
    c += tv("Membaca manifest tiap aplikasi (tanpa menjalankannya). Hanya membuktikan SDK iklan ADA, bukan bahwa "
            "iklannya tampil. Tanpa layanan latar belakang.", 10, "dim", False, "padding-top:6px")
    c += section("APLIKASI BERISI SDK IKLAN (3)")
    c += tv("Dipindai 15/12 13:48:02", 10, "dim", False, "padding-bottom:6px")
    c += app("Contoh Game B", "com.contoh.gameb", "Mintegral, Unity Ads", 6)
    c += app("Contoh Aplikasi A", "com.contoh.aplikasia", "Google AdMob", 2)
    c += app("Contoh Alat C", "com.contoh.alatc", "AppLovin")
    c += section("KLONING & SIDELOAD")
    c += tv("Heuristik lokal: sumber pemasangan, flag debuggable, dan kemiripan nama paket. Hasil hanya indikasi — bukan "
            "bukti aplikasi palsu.", 10, "dim", False, "padding-bottom:6px")
    c += btn("Pindai kloning / sideload")
    c += tv("2 kandidat:", 11, "amber", True, "padding:6px 0 4px")
    c += card(tv("Contoh Editor Foto", 13, "text", True), tv("com.contoh.editorfoto", 10, "dim"),
              tv("dipasang langsung (sideload)", 11, "amber"))
    c += card(tv("Contoh Chat", 13, "text", True), tv("com.contoh.chat.clone", 10, "dim"),
              tv("nama mirip dengan com.contoh.chat (kemungkinan klon)", 11, "amber"))
    return page(c, 2, scan=scan)


def heat(counts):
    blocks = "▁▂▃▄▅▆▇█"
    mx = max(counts)
    out = ""
    for v in counts:
        idx = 0 if v == 0 else min(7, int(v / mx * 7))
        out += blocks[idx]
    return out


def log_page():
    counts = [0] * 24
    for h, v in {1: 1, 9: 2, 11: 3, 12: 1, 13: 4, 18: 1, 20: 2, 21: 1}.items():
        counts[h] = v
    peaks = sorted([(h, v) for h, v in enumerate(counts) if v], key=lambda x: -x[1])[:3]
    c = section("LOG: HANYA IKLAN SDK")
    c += row(tbtn("Hanya iklan SDK", True, "flex:1;margin-right:4px"), tbtn("Semua", False, "flex:1;margin-left:4px"),
             style="padding-bottom:8px")
    c += section("HEATMAP JAM IKLAN")
    c += row(tbtn("24 jam", False, "flex:1;margin:0 2px"), tbtn("3 hari", True, "flex:1;margin:0 2px"),
             tbtn("7 hari", False, "flex:1;margin:0 2px"), style="padding-bottom:4px")
    c += card(tv("▁█ tinggi · ▁ rendah · tiap bar = 1 jam (00 → 23)", 9, "dim"),
              tv(heat(counts), 15, "cyan", True, "padding:4px 0"),
              tv("00                                12                               23", 8, "dim", False,
                 "white-space:pre"),
              tv("Jam puncak: " + " · ".join(f"{h:02d}:00 ({v}×)" for h, v in peaks), 11, "amber", True,
                 "padding-top:4px"))
    entries = [
        ("15/12 13:51:55", "Contoh Game B", "com.contoh.gameb",
         "[SDK: Mintegral] com.mbridge.msdk.reward.player.MBRewardVideoActivity — dari layar utama (tanpa app dibuka)"),
        ("15/12 12:07:31", "Contoh Game B", "com.contoh.gameb",
         "[SDK: Unity Ads] com.unity3d.services.ads.adunit.AdUnitActivity — saat memakai Contoh Chat (6 dtk sebelumnya)"),
        ("15/12 10:30:12", "Contoh Aplikasi A", "com.contoh.aplikasia",
         "[SDK: Google AdMob] com.google.android.gms.ads.AdActivity — di dalam aplikasi itu sendiri"),
        ("15/12 09:44:10", "Contoh Game B", "com.contoh.gameb",
         "[SDK: Mintegral] com.mbridge.msdk.reward.player.MBRewardVideoActivity — tepat setelah layar menyala/dibuka kunci (tanpa membuka app)"),
        ("14/12 21:20:03", "Contoh Game B", "com.contoh.gameb",
         "[SDK: Mintegral] com.mbridge.msdk.interstitial.view.MBInterstitialActivity — di dalam aplikasi itu sendiri"),
    ]
    for ts, lbl, pkg, det in entries:
        c += tv(f"{ts}  AD_SDK", 10, "cyan", True, "padding-top:6px")
        c += tv(f"{lbl} ({pkg})", 12, "text")
        c += tv(det, 10, "dim")
    c += btn("Hapus semua log", "margin-top:12px")
    return page(c, 3)


def waspada_page():
    def app(nama, pkg, lvl, skor, color, why):
        return card(tv(nama, 14, "text", True), tv(pkg, 10, "dim"), tv(f"{lvl} · skor {skor}", 12, color, True),
                    *[tv("• " + w, 10, "dim") for w in why])

    c = section("WASPADA · APLIKASI BERISIKO")
    c += tv("Indikator lokal untuk membantu pemeriksaan, bukan bukti aplikasi berbahaya. Tidak meminta izin baru.",
            10, "dim")
    c += btn("Pindai aplikasi")
    c += tv("Dipindai 15/12 13:55:31 · 3 aplikasi perlu ditinjau", 10, "dim")
    c += app("Contoh Paket Kilat", "com.contoh.paketkilat", "TINGGI", 12, "red", [
        "Dipasang dari luar toko resmi", "Dapat membaca atau menerima SMS", "Aksesibilitas aktif",
        "Izin tampil di atas aplikasi lain", "Nama aplikasi menyerupai umpan penipuan dan baru dipasang"]).replace(
        'class="card"', 'class="card" style="margin-top:4px"', 1)
    c += app("Contoh Pembersih Cepat", "com.contoh.pembersih", "SEDANG", 6, "amber", [
        "Dipasang dari luar toko resmi", "Akses notifikasi aktif", "Izin tampil di atas aplikasi lain"])
    c += app("Contoh Wallpaper Live", "com.contoh.wallpaper", "RENDAH", 3, "cyan", [
        "Dipasang dari luar toko resmi", "Dapat meminta pemasangan aplikasi"])
    return page(c, 4)


def openwrt_page():
    c = section("OPENWRT · ADGUARD QUERY LOG")
    c += edit("192.168.1.1", dis=True)
    c += tv("● Terhubung ke OpenWrt · http://192.168.1.1", 12, "green", True, "padding:6px 0")
    c += btn("Ubah koneksi / sambungkan ulang")
    c += tv("Masukkan IP/host saja (http:// ditambahkan otomatis). Query Log menunjukkan domain lolos/diblok untuk IP "
            "klien dan jendela rekaman; tidak bisa memastikan domain dipicu app tertentu.", 10, "dim")
    c += section("SCAN MANUAL · DOMAIN LOLOS / TERBLOK")
    c += tv("Pilih app, lalu mulai rekam dan gunakan app tersebut secara manual. Hentikan untuk membaca Query Log. Hasil "
            "berdasarkan klien+waktu; tidak membuktikan app sebagai penyebab DNS.", 10, "amber")
    c += section("REKAM MANUAL")
    c += edit("Cari nama app atau package ID", hint=True)
    c += spinner("Contoh Game B (com.contoh.gameb)")
    c += tv("Pilih app, mulai rekam, buka app target, lalu kembali dan hentikan. Query log hanya indikasi DNS, bukan "
            "bukti bahwa target app menyebabkannya.", 10, "dim", False, "padding-top:4px")
    c += btn("Mulai rekam & buka app")
    c += section("LAPORAN MARKDOWN")
    c += tv("Laporan 2814 karakter siap. Simpan sebagai .md atau bagikan teks.", 11, "text")
    c += btn("Simpan laporan .md")
    c += btn("Bagikan laporan")
    return page(c, 5, tabs_dx=-3)


SHOTS = {
    "1-status.png": lambda: status_page(None),
    "2-iklan-sistem.png": lambda: status_page("xiaomi"),
    "3-pantau-mbanking.png": lambda: status_page("pantau"),
    "4-tersangka.png": tersangka_page,
    "5-sdk.png": sdk_page,
    "6-log.png": log_page,
    "7-waspada.png": waspada_page,
    "8-openwrt.png": openwrt_page,
    "9-pindai-radar.png": lambda: sdk_page(scan=("Memeriksa komponen iklan di manifest…", "green")),
}


def main():
    only = set(sys.argv[1:])
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path=os.environ.get("CHROME_PATH") or None, args=["--no-sandbox"])
        ctx = b.new_context(viewport={"width": W, "height": H}, device_scale_factor=DSF)
        pg = ctx.new_page()
        for name, fn in SHOTS.items():
            if only and name not in only:
                continue
            f = TMP / (name.replace(".png", ".html"))
            f.write_text(fn(), encoding="utf-8")
            pg.goto(f.as_uri())
            pg.wait_for_timeout(250)
            raw = TMP / name
            pg.screenshot(path=str(raw))
            im = Image.open(raw).convert("RGB")
            im = im.crop((0, 0, 1080, 2340)) if im.size[0] >= 1080 and im.size[1] >= 2340 else im.resize((1080, 2340))
            im.save(OUT / name, optimize=True)
            print(name, im.size)
        b.close()


if __name__ == "__main__":
    main()
