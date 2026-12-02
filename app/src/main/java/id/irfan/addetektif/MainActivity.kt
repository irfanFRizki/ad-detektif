package id.irfan.addetektif

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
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
    private lateinit var tabBar: LinearLayout
    private lateinit var scanPanel: LinearLayout
    private lateinit var radar: RadarView
    private lateinit var scanStatus: TextView
    private var scanning = false
    private var sig = ""
    private var tab = 0
    private var shownTab = -1
    private var logAll = false
    private var audit: List<AuditApp>? = null
    private var auditAt = 0L
    private val createdAt = System.currentTimeMillis()
    private val fmt = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())
    private val tick = object : Runnable {
        override fun run() { refresh(false); h.postDelayed(this, 4000) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = C_BG
        window.navigationBarColor = C_BG
        tab = intent?.getIntExtra("tab", 0) ?: 0
        sv = ScrollView(this).apply { setBackgroundColor(C_BG) }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(40))
        }
        sv.addView(root)
        tabBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(C_CARD); setPadding(dp(4), dp(6), dp(4), dp(6)) }
        radar = RadarView(this)
        scanStatus = tv("", 12f, C_GREEN, true).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(8), dp(8), 0) }
        scanPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(30), dp(16), dp(14)); visibility = View.GONE
            background = GradientDrawable().apply { setColor(C_CARD) }
        }
        scanPanel.addView(radar, LinearLayout.LayoutParams(dp(170), dp(170)))
        scanPanel.addView(scanStatus, LinearLayout.LayoutParams(-1, -2))
        val outer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(C_BG) }
        outer.addView(scanPanel, LinearLayout.LayoutParams(-1, -2))
        outer.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        outer.addView(tabBar, LinearLayout.LayoutParams(-1, -2))
        setContentView(outer)

        DnsManager.init(this)
        WatchdogJob.schedule(this)
        if (!Notifier.granted(this)) requestNotif()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        tab = intent?.getIntExtra("tab", tab) ?: tab
        sig = ""
        refresh(true)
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
    private fun a11yOn() = WatchdogJob.enabledInSettings(this)
    private fun notifOn(): Boolean =
        (Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: "").contains(packageName)
    @Suppress("DEPRECATION")
    private fun usageOn(): Boolean {
        val ops = getSystemService(APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
    }
    private fun requestNotif() {
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 5)
    }

    // ---------- render ----------
    private fun refresh(force: Boolean) {
        val db = AdDb.get(this)
        val a = a11yOn(); val u = usageOn(); val n = notifOn()
        val running = AdAccessibilityService.alive
        val grace = System.currentTimeMillis() - createdAt < 5000
        val mins = DnsManager.minutes(this)
        val s = "$tab|$logAll|${db.maxId()}|$a$u$n|$running$grace|${audit?.size}|${SdkScan.at(this)}|" +
            "${DnsManager.mode(this)}|${DnsManager.auto(this)}|${DnsManager.fell(this)}|${Notifier.enabled(this)}|" +
            "${Notifier.granted(this)}|${mins[0] / 10}-${mins[1] / 10}|${DnsManager.badKeys(this).size}"
        if (!force && s == sig) return
        sig = s
        val y = if (shownTab == tab) sv.scrollY else 0
        shownTab = tab
        buildTabs()
        root.removeAllViews()
        when (tab) {
            0 -> tabStatus(a, u, n, running, grace)
            1 -> tabSuspects(db, a)
            2 -> tabSdk(db)
            3 -> tabOverlay()
            else -> tabLog(db)
        }
        sv.post { sv.scrollTo(0, y) }
    }

    // ===== TAB 0: STATUS =====
    private fun tabStatus(a: Boolean, u: Boolean, n: Boolean, running: Boolean, grace: Boolean) {
        root.addView(tv("AD DETEKTIF", 22f, C_GREEN, true))
        root.addView(tv("Lacak aplikasi yang memunculkan iklan tanpa dibuka", 12f, C_DIM, false).apply { setPadding(0, 0, 0, dp(14)) })

        // kesehatan layanan
        when {
            !a -> root.addView(tv("○ Pemantauan mati — aktifkan Aksesibilitas di bawah", 12f, C_RED, true))
            running -> root.addView(tv("● Pemantauan berjalan · terakhir aktif ${fmt.format(Date(AdAccessibilityService.lastBeat))}", 12f, C_GREEN, true))
            grace -> root.addView(tv("… memeriksa layanan", 12f, C_DIM, false))
            else -> {
                root.addView(tv("○ Aksesibilitas aktif di pengaturan tapi layanan TIDAK berjalan (dimatikan sistem). Matikan lalu nyalakan lagi Aksesibilitas Ad Detektif.", 12f, C_RED, true))
                root.addView(btn("Buka pengaturan Aksesibilitas") { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) })
            }
        }

        root.addView(section("IZIN"))
        permRow("Aksesibilitas (deteksi utama)", a) { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        permRow("Akses Penggunaan (riwayat 24 jam)", u) { open(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        permRow("Akses Notifikasi (iklan notifikasi)", n) { open("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS") }
        permRow("Izin menampilkan notifikasi", Notifier.granted(this)) { requestNotif() }
        if (!a || !n) {
            root.addView(tv("Android 13+: jika tombol aktifkan abu-abu, buka Info Aplikasi Ad Detektif → menu ⋮ → \"Izinkan setelan terbatas\", lalu ulangi.", 11f, C_AMBER, false)
                .apply { setPadding(0, dp(4), 0, dp(6)) })
            root.addView(btn("Buka Info Aplikasi") { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) })
        }

        // notifikasi iklan
        root.addView(section("NOTIFIKASI IKLAN"))
        root.addView(tv("Beri tahu langsung saat iklan SDK tertangkap (mis. \"Movie menampilkan iklan Mintegral\").", 11f, C_DIM, false))
        root.addView(btn("Notifikasi iklan: ${if (Notifier.enabled(this)) "AKTIF (ketuk untuk matikan)" else "MATI (ketuk untuk aktifkan)"}") {
            Notifier.setEnabled(this, !Notifier.enabled(this)); refresh(true)
        })

        // DNS
        root.addView(section("DNS PRIBADI (BLOKIR IKLAN)"))
        val adg = DnsManager.adguardOn(this)
        val fell = DnsManager.fell(this) && DnsManager.mode(this) == "opportunistic"
        when {
            adg -> root.addView(tv("● AdGuard aktif: ${DnsManager.spec(this)}", 12f, C_GREEN, true))
            fell -> root.addView(tv("◐ Mode Otomatis — WiFi ini memblokir DNS AdGuard (router Anda yang memblokir iklan). Kembali ke AdGuard saat pindah jaringan.", 11f, C_AMBER, true))
            else -> {
                root.addView(tv("○ Belum aktif. Isi nama host DNS pribadi dengan ${DnsManager.HOST} agar iklan terblokir untuk semua aplikasi, internet tetap normal.", 11f, C_RED, false))
                root.addView(btn("Aktifkan ${DnsManager.HOST}") { enableDns() })
                root.addView(tv("Tombol di atas butuh izin sekali via ADB:\nadb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS\nAtau manual: Setelan → Jaringan & internet → DNS pribadi → Nama host penyedia DNS pribadi → ${DnsManager.HOST}", 10f, C_DIM, false).apply { setPadding(0, dp(6), 0, dp(4)) })
                root.addView(btn("Buka pengaturan jaringan") { open(Settings.ACTION_WIRELESS_SETTINGS) })
            }
        }
        root.addView(tv("Pengalih otomatis: jika WiFi gagal tersambung saat AdGuard aktif (router memblokir DNS-over-TLS), app pindah ke mode Otomatis dan mengingat WiFi itu; di jaringan lain kembali ke AdGuard.", 10f, C_DIM, false).apply { setPadding(0, dp(6), 0, dp(4)) })
        root.addView(btn("Pengalih otomatis: ${if (DnsManager.auto(this)) "AKTIF (ketuk untuk matikan)" else "MATI (ketuk untuk aktifkan)"}") {
            DnsManager.setAuto(this, !DnsManager.auto(this)); refresh(true)
        })
        val bad = DnsManager.badKeys(this)
        if (bad.isNotEmpty()) {
            root.addView(tv("WiFi yang diingat memblokir AdGuard: ${bad.size} (${bad.joinToString(", ")})", 10f, C_AMBER, false).apply { setPadding(0, dp(4), 0, dp(4)) })
            root.addView(btn("Reset daftar WiFi") { DnsManager.clearBad(this); refresh(true) })
        }

        // efektivitas
        root.addView(section("EFEKTIVITAS PROTEKSI DNS"))
        val mins = DnsManager.minutes(this)
        val cnt = AdDb.get(this).sdkCounts(DnsManager.trackStart(this))
        val offH = mins[0] / 60f; val onH = mins[1] / 60f
        root.addView(card {
            addView(tv("Tanpa proteksi: ${cnt[0]} iklan / ${"%.1f".format(offH)} jam" + if (mins[0] >= 60) " → ${"%.2f".format(cnt[0] / offH)}/jam" else "", 12f, C_TEXT, false))
            addView(tv("Dengan proteksi: ${cnt[1]} iklan / ${"%.1f".format(onH)} jam" + if (mins[1] >= 60) " → ${"%.2f".format(cnt[1] / onH)}/jam" else "", 12f, C_TEXT, false))
            val verdict = when {
                mins[0] < 60 || mins[1] < 60 -> "Data belum cukup (butuh ≥1 jam pemantauan di masing-masing kondisi)."
                cnt[0] == 0 -> "Belum ada iklan terekam tanpa proteksi sebagai pembanding."
                else -> {
                    val pct = ((1f - (cnt[1] / onH) / (cnt[0] / offH)) * 100).toInt().coerceIn(0, 100)
                    "Iklan SDK berkurang ±$pct% saat proteksi aktif."
                }
            }
            addView(tv(verdict, 11f, C_GREEN, true).apply { setPadding(0, dp(6), 0, 0) })
            addView(tv("Jam = waktu layanan berjalan. Iklan yang masih tampil saat proteksi aktif ditandai \"lolos DNS\" di tab Tersangka.", 10f, C_DIM, false).apply { setPadding(0, dp(4), 0, 0) })
        })

        // agar tidak dimatikan
        root.addView(section("AGAR TIDAK DIMATIKAN SISTEM (MIUI/HyperOS)"))
        root.addView(tv("1) Autostart: izinkan Ad Detektif.\n2) Baterai: pilih \"Tanpa batasan\".\n3) Di Recents, tahan kartu Ad Detektif → ikon gembok.", 11f, C_DIM, false))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, 0) }
        row.addView(btn("Autostart") {
            try { startActivity(Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))) }
            catch (_: Exception) { toast("Buka Keamanan → Izin → Autostart") }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(btn("Baterai") { open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATIONS_SETTINGS) }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(row)
    }

    // ===== TAB 1: TERSANGKA =====
    private fun tabSuspects(db: AdDb, a: Boolean) {
        root.addView(btn("Scan riwayat 24 jam (aplikasi tanpa ikon)") { startUsageScan() })
        root.addView(section("TERSANGKA (urut skor)"))
        val byPkg = db.summary().groupBy { it.pkg }
        val hits = db.dnsHits()
        data class Row(val pkg: String, val label: String, val score: Int, val tags: String, val last: Long)
        val rows = byPkg.map { (pkg, list) ->
            var sc = 0
            val tags = ArrayList<String>()
            for (x in list) {
                sc += (Core.weight[x.src] ?: 0) * minOf(x.n, 20)
                tagText(x.src, x.n)?.let { tags.add(it) }
            }
            Row(pkg, list.first().label, sc, tags.joinToString(" · "), list.maxOf { it.last })
        }.filter { it.score > 0 }.sortedByDescending { it.score }.take(15)

        if (rows.isEmpty()) {
            root.addView(tv(if (a) "Belum ada iklan SDK yang tertangkap. Biarkan HP berjalan; saat iklan muncul, kembali ke sini. (Kejadian lain ada di tab LOG → Semua kejadian.)" else "Aktifkan Aksesibilitas dulu agar pemantauan berjalan (tab STATUS).", 12f, C_DIM, false))
            return
        }
        val top = rows.first().score.toFloat()
        for (r in rows) {
            val color = if (r.score >= 20) C_RED else if (r.score >= 8) C_AMBER else C_CYAN
            root.addView(card {
                addView(tv(r.label, 15f, C_TEXT, true))
                addView(tv(r.pkg, 10f, C_DIM, false))
                addView(tv(r.tags, 11f, color, false))
                val hit = hits[r.pkg] ?: 0
                if (hit > 0) addView(tv("lolos DNS ×$hit (tampil walau proteksi aktif)", 11f, C_RED, true))
                addView(bar(r.score / top, color))
                val evs = db.forPkg(r.pkg, 40, Core.AD_SDK)
                val sdkNames = evs.mapNotNull { Core.sdkFromDetail(it.detail) }.distinct()
                if (sdkNames.isNotEmpty()) addView(tv("SDK iklan: ${sdkNames.joinToString(", ")}", 11f, C_CYAN, true))
                addView(tv("Iklan terakhir:", 10f, C_DIM, true).apply { setPadding(0, dp(4), 0, 0) })
                for (e in evs.take(4)) addView(tv("${fmt.format(Date(e.ts))} · ${srcName(e.src)}${if (e.dns == 1) " · DNS aktif" else ""}\n${e.detail}", 10f, C_TEXT, false).apply { setPadding(0, dp(3), 0, 0) })
                addView(tv("skor ${r.score} · terakhir ${fmt.format(Date(r.last))}  — ketuk: info app, tahan: copot", 10f, C_DIM, false))
                setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${r.pkg}"))) }
                setOnLongClickListener { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${r.pkg}"))); true }
            })
        }
    }

    // ===== TAB 2: SDK (pindai statis) =====
    private fun tabSdk(db: AdDb) {
        root.addView(btn("Pindai SDK iklan di semua aplikasi") { startSdkScan() })
        root.addView(tv("Membaca manifest tiap aplikasi (tanpa menjalankannya). Hanya membuktikan SDK iklan ADA, bukan bahwa iklannya tampil.", 10f, C_DIM, false).apply { setPadding(0, dp(6), 0, 0) })
        val at = SdkScan.at(this)
        val list = SdkScan.load(this)
        root.addView(section("APLIKASI BERISI SDK IKLAN (${list.size})"))
        if (at == 0L) { root.addView(tv("Belum pernah dipindai. Ketuk tombol di atas.", 12f, C_DIM, false)); return }
        root.addView(tv("Dipindai ${fmt.format(Date(at))}", 10f, C_DIM, false).apply { setPadding(0, 0, 0, dp(6)) })
        val seen = db.summary().filter { it.src == Core.AD_SDK }.associate { it.pkg to it.n }
        for (x in list.take(80)) {
            root.addView(card {
                addView(tv(x.label, 14f, C_TEXT, true))
                addView(tv(x.pkg, 10f, C_DIM, false))
                addView(tv("SDK: ${x.sdks.joinToString(", ")}", 11f, C_CYAN, false))
                val s = seen[x.pkg] ?: 0
                if (s > 0) addView(tv("pernah tampil ×$s", 11f, C_RED, true))
                setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${x.pkg}"))) }
                setOnLongClickListener { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${x.pkg}"))); true }
            })
        }
    }

    // ===== TAB 3: OVERLAY =====
    private fun tabOverlay() {
        val ov = (audit ?: emptyList()).filter { it.overlay }.sortedBy { it.label.lowercase() }
        root.addView(section("APLIKASI BERIZIN MELAYANG (${ov.size})"))
        if (ov.isEmpty()) root.addView(tv("Tidak ada / sedang memuat…", 12f, C_DIM, false))
        for (x in ov.take(40)) {
            root.addView(card {
                addView(tv(x.label + if (x.hidden) "  [tanpa ikon]" else "", 13f, C_TEXT, true))
                addView(tv(x.pkg, 10f, C_DIM, false))
                setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${x.pkg}"))) }
            })
        }
    }

    // ===== TAB 4: LOG =====
    private fun tabLog(db: AdDb) {
        root.addView(section(if (logAll) "LOG: SEMUA KEJADIAN" else "LOG: HANYA IKLAN SDK"))
        root.addView(btn(if (logAll) "Tampilkan hanya iklan SDK" else "Tampilkan semua kejadian") { logAll = !logAll; refresh(true) })
        if (logAll) root.addView(tv("Semua kejadian = termasuk app muncul tanpa dibuka, jendela melayang, notifikasi, dan app tanpa ikon. Banyak yang bukan iklan.", 10f, C_AMBER, false))
        val ev = db.recent(60, if (logAll) null else Core.AD_SDK)
        if (ev.isEmpty()) root.addView(tv("Kosong.", 12f, C_DIM, false))
        for (e in ev) {
            val c = when (e.src) { Core.BG, Core.HIDDEN -> C_RED; Core.OVERLAY -> C_AMBER; Core.AD_SDK -> C_CYAN; else -> C_DIM }
            root.addView(tv("${fmt.format(Date(e.ts))}  ${e.src}${if (e.dns == 1) "  [DNS]" else ""}", 10f, c, true).apply { setPadding(0, dp(6), 0, 0) })
            root.addView(tv("${e.label} (${e.pkg})", 12f, C_TEXT, false))
            if (e.detail.isNotEmpty()) root.addView(tv(e.detail, 10f, C_DIM, false))
        }
        root.addView(btn("Hapus semua log") { db.clear(); refresh(true) })
    }

    // ---------- pemindaian + animasi radar ----------
    private fun startUsageScan() {
        if (!usageOn()) { toast("Aktifkan Akses Penggunaan dulu"); return }
        runScan(listOf("Membaca riwayat penggunaan 24 jam…", "Memeriksa ikon launcher tiap aplikasi…", "Menyusun hasil…"),
            { Audit.scanUsage(this) }) { c ->
            when {
                c < 0 -> "Gagal membaca riwayat" to C_RED
                c == 0 -> "✓ Selesai — tidak ada aplikasi tanpa ikon yang baru" to C_GREEN
                else -> "Selesai — $c catatan aplikasi tanpa ikon\n(lihat di LOG → Tampilkan semua kejadian)" to C_AMBER
            }
        }
    }

    private fun startSdkScan() {
        runScan(listOf("Membaca daftar aplikasi terpasang…", "Memeriksa komponen iklan di manifest…", "Mencocokkan dengan daftar SDK…"),
            { SdkScan.run(this).size }) { c ->
            when {
                c < 0 -> "Gagal memindai" to C_RED
                c == 0 -> "✓ Tidak ada aplikasi dengan SDK iklan dikenal" to C_GREEN
                else -> "Selesai — $c aplikasi memuat SDK iklan" to C_AMBER
            }
        }
    }

    private fun runScan(steps: List<String>, work: () -> Int, result: (Int) -> Pair<String, Int>) {
        if (scanning) return
        scanning = true
        scanPanel.visibility = View.VISIBLE
        scanStatus.setTextColor(C_GREEN)
        scanStatus.text = steps[0]
        radar.start()
        steps.drop(1).forEachIndexed { i, t -> h.postDelayed({ if (scanning) scanStatus.text = t }, 1000L * (i + 1)) }
        val t0 = System.currentTimeMillis()
        Thread {
            val c = try { work() } catch (_: Exception) { -1 }
            val wait = 2800L - (System.currentTimeMillis() - t0)
            if (wait > 0) try { Thread.sleep(wait) } catch (_: InterruptedException) {}
            runOnUiThread { finishScan(c, result) }
        }.start()
    }

    private fun finishScan(c: Int, result: (Int) -> Pair<String, Int>) {
        scanning = false
        radar.stop(if (c > 0) c else 0)
        val (text, color) = result(c)
        scanStatus.setTextColor(color)
        scanStatus.text = text
        refresh(true)
        h.postDelayed({ if (!scanning) scanPanel.visibility = View.GONE }, 4500)
    }

    // ---------- DNS ----------
    private fun enableDns() {
        if (DnsManager.applyHost(this)) toast("DNS pribadi aktif: ${DnsManager.HOST}")
        else toast("Butuh izin sekali lewat ADB (lihat petunjuk di bawah tombol)")
        refresh(true)
    }

    // ---------- tab bar & helper UI ----------
    private fun buildTabs() {
        tabBar.removeAllViews()
        val names = listOf("STATUS", "TERSANGKA", "SDK", "OVERLAY", "LOG")
        names.forEachIndexed { i, nm ->
            val on = i == tab
            val b = Button(this).apply {
                text = nm; isAllCaps = false; textSize = 9f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                setPadding(0, 0, 0, 0)
                setTextColor(if (on) C_BG else C_GREEN)
                background = GradientDrawable().apply { setColor(if (on) C_GREEN else C_CARD); cornerRadius = dp(8).toFloat() }
                setOnClickListener { tab = i; refresh(true) }
            }
            tabBar.addView(b, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
        }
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
        Core.AD_SDK -> "iklan SDK ×$n"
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
