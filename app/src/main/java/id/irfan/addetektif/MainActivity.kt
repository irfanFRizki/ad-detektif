package id.irfan.addetektif

import android.app.Activity
import android.app.AppOpsManager
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.VpnService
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

    private val REQ_VPN = 77
    private val h = Handler(Looper.getMainLooper())
    private lateinit var sv: ScrollView
    private lateinit var root: LinearLayout
    private var sig = ""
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
        setContentView(sv)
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
        val blocked = Blocker.get(this)
        val s = "${db.maxId()}|$a$u$n|${audit?.size}|${blocked.sorted()}"
        if (!force && s == sig) return
        sig = s
        val y = sv.scrollY
        root.removeAllViews()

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

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, dp(4)) }
        actions.addView(btn("Scan riwayat 24 jam") {
            if (!usageOn()) { toast("Aktifkan Akses Penggunaan dulu"); return@btn }
            Thread {
                val c = try { Audit.scanUsage(this) } catch (_: Exception) { -1 }
                runOnUiThread { toast(if (c < 0) "Gagal membaca riwayat" else "$c catatan baru"); refresh(true) }
            }.start()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(btn("Hapus log") { db.clear(); refresh(true) }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(actions)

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
            val au = auditMap[pkg]
            if (au?.overlay == true) { sc += 2; tags.add("izin overlay") }
            if (au?.hidden == true) { sc += 3; tags.add("tanpa ikon") }
            Row(pkg, list.first().label, sc, tags.joinToString(" · "), list.maxOf { it.last }, au?.overlay == true, au?.hidden == true)
        }.filter { it.score > 0 }.sortedByDescending { it.score }.take(15)

        root.addView(section("TERSANGKA (urut skor)"))
        if (rows.isEmpty()) {
            root.addView(tv(if (a) "Belum ada catatan. Biarkan HP berjalan; saat iklan muncul, kembali ke sini." else "Aktifkan Aksesibilitas dulu agar pemantauan berjalan.", 12f, C_DIM, false))
        } else {
            val top = rows.first().score.toFloat()
            for (r in rows) {
                val color = if (r.score >= 20) C_RED else if (r.score >= 8) C_AMBER else C_CYAN
                root.addView(card {
                    addView(tv(r.label, 15f, C_TEXT, true))
                    addView(tv(r.pkg, 10f, C_DIM, false))
                    addView(tv(r.tags, 11f, color, false))
                    addView(bar(r.score / top, color))
                    addView(btn(if (r.pkg in blocked) "Lepas blokir internet" else "Blokir internet app ini") { toggleBlock(r.pkg) })
                    addView(tv("skor ${r.score} · terakhir ${fmt.format(Date(r.last))}  — ketuk: info app, tahan: copot", 10f, C_DIM, false))
                    setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${r.pkg}"))) }
                    setOnLongClickListener { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${r.pkg}"))); true }
                })
            }
        }

        // diblokir
        root.addView(section("INTERNET DIBLOKIR (${blocked.size})"))
        if (blocked.isEmpty()) root.addView(tv("Belum ada. Blokir internet sebuah game = iklan online tidak muncul, game offline tetap jalan.", 11f, C_DIM, false))
        for (p in blocked.sorted()) {
            root.addView(card {
                addView(tv(Core.label(this@MainActivity, p), 13f, C_TEXT, true))
                addView(tv(p, 10f, C_DIM, false))
                addView(btn("Lepas blokir") { toggleBlock(p) })
            })
        }
        if (blocked.isNotEmpty()) root.addView(tv("Catatan: Android hanya mengizinkan 1 VPN aktif. Jika memakai Tailscale/VPN lain, salah satunya akan terputus.", 10f, C_AMBER, false))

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

        // log
        root.addView(section("LOG TERBARU"))
        val ev = db.recent(60)
        if (ev.isEmpty()) root.addView(tv("Kosong.", 12f, C_DIM, false))
        for (e in ev) {
            val c = when (e.src) { Core.BG, Core.HIDDEN -> C_RED; Core.OVERLAY -> C_AMBER; Core.AD_SDK -> C_CYAN; else -> C_DIM }
            root.addView(tv("${fmt.format(Date(e.ts))}  ${e.src}", 10f, c, true).apply { setPadding(0, dp(6), 0, 0) })
            root.addView(tv("${e.label} (${e.pkg})", 12f, C_TEXT, false))
            if (e.detail.isNotEmpty()) root.addView(tv(e.detail, 10f, C_DIM, false))
        }
        sv.post { sv.scrollTo(0, y) }
    }

    private fun toggleBlock(pkg: String) {
        val st = Blocker.get(this).toMutableSet()
        if (!st.add(pkg)) st.remove(pkg)
        Blocker.set(this, st)
        applyBlock()
        refresh(true)
    }

    private fun applyBlock() {
        if (Blocker.get(this).isEmpty()) { startService(Intent(this, BlockVpnService::class.java)); return }
        val i = VpnService.prepare(this)
        if (i != null) startActivityForResult(i, REQ_VPN) else startService(Intent(this, BlockVpnService::class.java))
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == REQ_VPN) {
            if (res == RESULT_OK) startService(Intent(this, BlockVpnService::class.java)) else toast("Izin VPN ditolak, blokir tidak aktif")
        }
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
