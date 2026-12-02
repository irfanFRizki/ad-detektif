package id.irfan.addetektif

import android.app.Activity
import android.app.AppOpsManager
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    companion object {
        const val C_BG = 0xFF0B0F0C.toInt()
        const val C_CARD = 0xFF141A16.toInt()
        const val C_GREEN = 0xFF39FF88.toInt()
        const val C_CYAN = 0xFF22D3EE.toInt()
        const val C_RED = 0xFFFF5C5C.toInt()
        const val C_AMBER = 0xFFFFB84D.toInt()
        const val C_TEXT = 0xFFE6EDE8.toInt()
        const val C_DIM = 0xFF7B8A80.toInt()
    }

    private val h = Handler(Looper.getMainLooper())
    private lateinit var sv: ScrollView
    private lateinit var root: LinearLayout
    private var sig = ""
    private var tab = 0
    private var logAll = false
    private var shownTab = -1
    private lateinit var tabBar: LinearLayout
    private lateinit var scanPanel: LinearLayout
    private lateinit var radar: RadarView
    private lateinit var scanStatus: TextView
    private var scanning = false
    private var audit: List<AuditApp>? = null
    private var auditAt = 0L
    private val fmt = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())
    private val tick = object : Runnable {
        override fun run() { refresh(false); h.postDelayed(this, 4000) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = C_BG
        window.navigationBarColor = C_BG
        sv = ScrollView(this).apply { setBackgroundColor(C_BG) }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(40))
        }
        sv.addView(root)
        tabBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(C_CARD); setPadding(dp(6), dp(6), dp(6), dp(6)) }
        val outer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(C_BG) }
        radar = RadarView(this)
        scanStatus = tv("", 12f, C_GREEN, true).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(8), dp(8), 0) }
        scanPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(30), dp(16), dp(14)); visibility = View.GONE
            background = GradientDrawable().apply { setColor(C_CARD) }
        }
        scanPanel.addView(radar, LinearLayout.LayoutParams(dp(170), dp(170)))
        scanPanel.addView(scanStatus, LinearLayout.LayoutParams(-1, -2))
        outer.addView(scanPanel, LinearLayout.LayoutParams(-1, -2))
        outer.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        outer.addView(tabBar, LinearLayout.LayoutParams(-1, -2))
        setContentView(outer)
    }

    override fun onResume() {
        super.onResume()
        sig = ""
        if (audit == null || System.currentTimeMillis() - auditAt > 60_000) {
            Thread {
                val a = try { Audit.run(this) } catch (_: Exception) { emptyList() }
                runOnUiThread { audit = a; auditAt = System.currentTimeMillis(); refresh(true) }
            }.start()
        }
        h.post(tick)
    }

    override fun onPause() { super.onPause(); h.removeCallbacks(tick) }

    // ---------- status izin ----------
    private fun a11yOn(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return s.split(':').any { it.startsWith("$packageName/") }
    }
    private fun notifOn(): Boolean =
        (Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: "").contains(packageName)
    @Suppress("DEPRECATION")
    private fun usageOn(): Boolean {
        val ops = getSystemService(APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
    }

    // ---------- UI ----------
    private fun refresh(force: Boolean) {
        val db = AdDb.get(this)
        val a = a11yOn(); val u = usageOn(); val n = notifOn()
        val s = "$tab|$logAll|${db.maxId()}|$a$u$n|${audit?.size}|${dnsHost()}"
        if (!force && s == sig) return
        sig = s
        val y = if (shownTab == tab) sv.scrollY else 0
        shownTab = tab
        buildTabs()
        root.removeAllViews()

        if (tab == 0) {
        root.addView(tv("AD DETEKTIF", 22f, C_GREEN, true))
        root.addView(tv("Lacak aplikasi yang memunculkan iklan tanpa dibuka", 12f, C_DIM, false).apply { setPadding(0, 0, 0, dp(14)) })

        // izin
        permRow("Aksesibilitas (deteksi utama)", a) { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        permRow("Akses Penggunaan (riwayat 24 jam)", u) { open(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        permRow("Akses Notifikasi (iklan notifikasi)", n) { open("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS") }
        if (!a || !n) {
            root.addView(tv("Android 13+: jika tombol aktifkan abu-abu, buka Info Aplikasi Ad Detektif → menu ⋮ → \"Izinkan setelan terbatas\", lalu ulangi.", 11f, C_AMBER, false)
                .apply { setPadding(0, dp(4), 0, dp(6)) })
            root.addView(btn("Buka Info Aplikasi") { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) })
        }

        // dns pribadi
        root.addView(section("DNS PRIBADI (BLOKIR IKLAN)"))
        val dh = dnsHost()
        if (dh.isNotEmpty()) {
            root.addView(tv("● Aktif: $dh", 12f, C_GREEN, true))
        } else {
            root.addView(tv("○ Belum aktif. Isi nama host DNS pribadi dengan $DNS_HOST agar iklan terblokir untuk semua aplikasi, internet tetap normal.", 11f, C_RED, false))
            root.addView(btn("Aktifkan $DNS_HOST") { enableDns() })
            root.addView(tv("Tombol di atas butuh izin sekali via ADB:\nadb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS\nAtau manual: Setelan → Jaringan & internet → DNS pribadi → Nama host penyedia DNS pribadi → $DNS_HOST", 10f, C_DIM, false).apply { setPadding(0, dp(6), 0, dp(4)) })
            root.addView(btn("Buka pengaturan jaringan") { open(Settings.ACTION_WIRELESS_SETTINGS) })
        }

        }
        if (tab == 1) {
        root.addView(btn("Scan riwayat 24 jam (aplikasi tanpa ikon)") { startScan() })
        // tersangka
        val sums = db.summary()
        val byPkg = sums.groupBy { it.pkg }
        val auditMap = (audit ?: emptyList()).associateBy { it.pkg }
        data class Row(val pkg: String, val label: String, val score: Int, val tags: String, val last: Long, val overlay: Boolean, val hidden: Boolean)
        val rows = byPkg.map { (pkg, list) ->
            var sc = 0
            val tags = ArrayList<String>()
            for (x in list) {
                sc += (Core.weight[x.src] ?: 0) * minOf(x.n, 20)
                tagText(x.src, x.n)?.let { tags.add(it) }
            }
            Row(pkg, list.first().label, sc, tags.joinToString(" · "), list.maxOf { it.last }, false, false)
        }.filter { it.score > 0 }.sortedByDescending { it.score }.take(15)

        root.addView(section("TERSANGKA (urut skor)"))
        if (rows.isEmpty()) {
            root.addView(tv(if (a) "Belum ada iklan SDK yang tertangkap. Biarkan HP berjalan; saat iklan muncul, kembali ke sini. (Kejadian lain ada di tab LOG → Semua kejadian.)" else "Aktifkan Aksesibilitas dulu agar pemantauan berjalan.", 12f, C_DIM, false))
        } else {
            val top = rows.first().score.toFloat()
            for (r in rows) {
                val color = if (r.score >= 20) C_RED else if (r.score >= 8) C_AMBER else C_CYAN
                root.addView(card {
                    addView(tv(r.label, 15f, C_TEXT, true))
                    addView(tv(r.pkg, 10f, C_DIM, false))
                    addView(tv(r.tags, 11f, color, false))
                    addView(bar(r.score / top, color))
                    val evs = db.forPkg(r.pkg, 40, Core.AD_SDK)
                    val sdkNames = evs.mapNotNull { Regex("^\\[SDK: (.+?)\\]").find(it.detail)?.groupValues?.get(1) }.distinct()
                    if (sdkNames.isNotEmpty()) addView(tv("SDK iklan: ${sdkNames.joinToString(", ")}", 11f, C_CYAN, true))
                    addView(tv("Iklan terakhir:", 10f, C_DIM, true).apply { setPadding(0, dp(4), 0, 0) })
                    for (e in evs.take(4)) addView(tv("${fmt.format(Date(e.ts))} · ${srcName(e.src)}\n${e.detail}", 10f, C_TEXT, false).apply { setPadding(0, dp(3), 0, 0) })
                    addView(tv("skor ${r.score} · terakhir ${fmt.format(Date(r.last))}  — ketuk: info app, tahan: copot", 10f, C_DIM, false))
                    setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${r.pkg}"))) }
                    setOnLongClickListener { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${r.pkg}"))); true }
                })
            }
        }

        }
        if (tab == 2) {
        // izin overlay
        val ov = (audit ?: emptyList()).filter { it.overlay }.sortedBy { it.label.lowercase() }
        root.addView(section("APLIKASI BERIZIN MELAYANG (${ov.size})"))
        if (ov.isEmpty()) root.addView(tv("Tidak ada / sedang memuat…", 12f, C_DIM, false))
        for (x in ov.take(30)) {
            root.addView(card {
                addView(tv(x.label + if (x.hidden) "  [tanpa ikon]" else "", 13f, C_TEXT, true))
                addView(tv(x.pkg, 10f, C_DIM, false))
                setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${x.pkg}"))) }
            })
        }

        }
        if (tab == 3) {
        // log
        root.addView(section(if (logAll) "LOG: SEMUA KEJADIAN" else "LOG: HANYA IKLAN SDK"))
        root.addView(btn(if (logAll) "Tampilkan hanya iklan SDK" else "Tampilkan semua kejadian") { logAll = !logAll; refresh(true) })
        if (logAll) root.addView(tv("Semua kejadian = termasuk app muncul tanpa dibuka, jendela melayang, notifikasi, dan app tanpa ikon. Banyak yang bukan iklan.", 10f, C_AMBER, false))
        val ev = db.recent(60, if (logAll) null else Core.AD_SDK)
        if (ev.isEmpty()) root.addView(tv("Kosong.", 12f, C_DIM, false))
        for (e in ev) {
            val c = when (e.src) { Core.BG, Core.HIDDEN -> C_RED; Core.OVERLAY -> C_AMBER; Core.AD_SDK -> C_CYAN; else -> C_DIM }
            root.addView(tv("${fmt.format(Date(e.ts))}  ${e.src}", 10f, c, true).apply { setPadding(0, dp(6), 0, 0) })
            root.addView(tv("${e.label} (${e.pkg})", 12f, C_TEXT, false))
            if (e.detail.isNotEmpty()) root.addView(tv(e.detail, 10f, C_DIM, false))
        }
        root.addView(btn("Hapus semua log") { db.clear(); refresh(true) })
        }
        sv.post { sv.scrollTo(0, y) }
    }

    private fun startScan() {
        if (scanning) return
        if (!usageOn()) { toast("Aktifkan Akses Penggunaan dulu"); return }
        scanning = true
        scanPanel.visibility = View.VISIBLE
        scanStatus.setTextColor(C_GREEN)
        scanStatus.text = "Membaca riwayat penggunaan 24 jam…"
        radar.start()
        h.postDelayed({ if (scanning) scanStatus.text = "Memeriksa ikon launcher tiap aplikasi…" }, 1000)
        h.postDelayed({ if (scanning) scanStatus.text = "Menyusun hasil…" }, 2000)
        val t0 = System.currentTimeMillis()
        Thread {
            val c = try { Audit.scanUsage(this) } catch (_: Exception) { -1 }
            val wait = 2800L - (System.currentTimeMillis() - t0)
            if (wait > 0) try { Thread.sleep(wait) } catch (_: InterruptedException) {}
            runOnUiThread { finishScan(c) }
        }.start()
    }

    private fun finishScan(c: Int) {
        scanning = false
        radar.stop(if (c > 0) c else 0)
        when {
            c < 0 -> { scanStatus.setTextColor(C_RED); scanStatus.text = "Gagal membaca riwayat" }
            c == 0 -> { scanStatus.setTextColor(C_GREEN); scanStatus.text = "✓ Selesai — tidak ada aplikasi tanpa ikon yang baru" }
            else -> { scanStatus.setTextColor(C_AMBER); scanStatus.text = "Selesai — $c catatan aplikasi tanpa ikon\n(lihat di LOG → Tampilkan semua kejadian)" }
        }
        refresh(true)
        h.postDelayed({ if (!scanning) scanPanel.visibility = View.GONE }, 4500)
    }

    private fun buildTabs() {
        tabBar.removeAllViews()
        val names = listOf("STATUS", "TERSANGKA", "OVERLAY", "LOG")
        names.forEachIndexed { i, nm ->
            val on = i == tab
            val b = Button(this).apply {
                text = nm; isAllCaps = false; textSize = 10f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                setTextColor(if (on) C_BG else C_GREEN)
                background = GradientDrawable().apply { setColor(if (on) C_GREEN else C_CARD); cornerRadius = dp(8).toFloat() }
                setOnClickListener { tab = i; refresh(true) }
            }
            tabBar.addView(b, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
        }
    }

    private val DNS_HOST = "dns.adguard.com"

    private fun dnsHost(): String =
        if (Settings.Global.getString(contentResolver, "private_dns_mode") == "hostname")
            Settings.Global.getString(contentResolver, "private_dns_specifier") ?: "" else ""

    private fun enableDns() {
        try {
            Settings.Global.putString(contentResolver, "private_dns_specifier", DNS_HOST)
            Settings.Global.putString(contentResolver, "private_dns_mode", "hostname")
            toast("DNS pribadi aktif: $DNS_HOST")
        } catch (_: SecurityException) {
            toast("Butuh izin sekali lewat ADB (lihat petunjuk di bawah tombol)")
        }
        refresh(true)
    }

    private fun srcName(src: String) = when (src) {
        Core.BG -> "muncul di depan tanpa dibuka"
        Core.OVERLAY -> "jendela melayang"
        Core.AD_SDK -> "iklan SDK"
        Core.HIDDEN -> "tampil tanpa ikon"
        Core.NOTIF -> "notifikasi"
        else -> src
    }

    private fun tagText(src: String, n: Int): String? = when (src) {
        Core.BG -> "muncul tanpa dibuka ×$n"
        Core.OVERLAY -> "melayang ×$n"
        Core.AD_SDK -> "SDK iklan ×$n"
        Core.HIDDEN -> "tampil tanpa ikon ×$n"
        Core.NOTIF -> "notif ×$n"
        else -> null
    }

    private fun permRow(name: String, on: Boolean, go: () -> Unit) {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(4), 0, dp(4)) }
        r.addView(tv((if (on) "● " else "○ ") + name, 12f, if (on) C_GREEN else C_RED, false), LinearLayout.LayoutParams(0, -2, 1f))
        if (!on) r.addView(btn("Aktifkan") { go() })
        root.addView(r)
    }

    private fun open(action: String) {
        try { startActivity(Intent(action)) } catch (_: Exception) { toast("Tidak bisa membuka pengaturan") }
    }

    private fun section(t: String) = tv(t, 12f, C_CYAN, true).apply { setPadding(0, dp(20), 0, dp(6)) }

    private fun tv(t: String, sp: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = t; textSize = sp; setTextColor(color)
        typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun btn(t: String, click: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = 11f; setTextColor(C_BG)
        background = GradientDrawable().apply { setColor(C_GREEN); cornerRadius = dp(8).toFloat() }
        setOnClickListener { click() }
    }

    private fun card(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = GradientDrawable().apply { setColor(C_CARD); cornerRadius = dp(10).toFloat() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        build()
    }

    private fun bar(frac: Float, color: Int): View {
        val box = LinearLayout(this).apply { layoutParams = LinearLayout.LayoutParams(-1, dp(5)).apply { topMargin = dp(6); bottomMargin = dp(4) } }
        val f = maxOf(0.03f, minOf(1f, frac))
        box.addView(View(this).apply { setBackgroundColor(color) }, LinearLayout.LayoutParams(0, -1, f))
        box.addView(View(this), LinearLayout.LayoutParams(0, -1, 1f - f + 0.0001f))
        return box
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
