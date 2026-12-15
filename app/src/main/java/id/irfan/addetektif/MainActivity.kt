package id.irfan.addetektif

import android.app.Activity
import android.app.AppOpsManager
import android.content.ComponentName
import android.widget.EditText
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.content.Intent
import android.graphics.Typeface
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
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
import android.widget.HorizontalScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    companion object {
        private const val C_BG = 0xFF0B0F0C.toInt()
        private const val C_CARD = 0xFF141A16.toInt()
        private const val C_GREEN = 0xFF39FF88.toInt()
        private const val C_CYAN = 0xFF22D3EE.toInt()
        private const val C_RED = 0xFFFF5C5C.toInt()
        private const val C_AMBER = 0xFFFFB84D.toInt()
        private const val C_TEXT = 0xFFE6EDE8.toInt()
        private const val C_DIM = 0xFF7B8A80.toInt()
        private const val REQUEST_SAVE_REPORT = 47

        // Changelog in-app (fitur #12): pembaruan per versi, ditampilkan di tab STATUS.
        val CHANGELOG = listOf(
            "0.8.1" to listOf(
                "Perbaikan: iklan sistem Xiaomi tidak lagi berlabel \"AKTIF\" yang menyesatkan; kini \"Paket: terpasang\" + tombol \"Tandai: sudah kumatikan\" agar terlihat apakah komponen masih tampil setelah dimatikan"
            ),
            "0.8.0" to listOf(
                "Dihapus: analisis AI (Hermes)",
                "Baru: Lapor iklan satu ketukan (tombol di STATUS + ubin Quick Settings) — tersangka dari riwayat 5 menit terakhir, domain dicocokkan otomatis dengan Query Log AdGuard",
                "Baru: Pemeriksa iklan sistem Xiaomi/HyperOS (MSA dan app bawaan) beserta langkah mematikannya"
            ),
            "0.6.0" to listOf(
                "Baru: Bandingkan antar-scan — naik/turun iklan SDK & app ber-SDK antara dua scan terakhir",
                "Baru: Kartu aksi cepat di TERSANGKA (cabut izin melayang, force-stop, bersihkan log)",
                "Baru: Mode mBanking sekali ketuk — matikan Aksesibilitas + daftar aplikasi bank terdeteksi",
                "Baru: Heatmap jam kemunculan iklan di tab LOG",
                "Baru: Blokir domain AdGuard satu ketukan dari laporan Query Log",
                "Baru: Deteksi kloning/sideloading (tab SDK) dan riwayat versi di STATUS"
            ),
            "0.5.0" to listOf(
                "OPENWRT: laporan Markdown .md, kredensial terenkripsi Keystore, pencarian app"
            )
        )
    }

    private val h = Handler(Looper.getMainLooper())
    private val scanExecutor = Executors.newSingleThreadExecutor()
    private var waspadaScanning = false
    private var laporBusy = false
    private var sistem: List<KomponenSistem>? = null
    private var sistemBusy = false
    private val sistemRelevan by lazy { IklanSistem.relevan(this) }
    private var cloneFlags: List<CloneScan.Flag>? = null
    private var cloneScanning = false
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
    private var waspada: List<SinyalApp>? = null
    private var waspadaAt = 0L
    private var selectedTarget = ""
    private var recordingSince = 0L
    private var openWrtConnected = false
    private var showOpenWrtCredentials = true
    private var connectedRouterUrl = ""
    private var pendingMarkdownReport: String? = null
    private var lastReportDomains: List<String> = emptyList()
    private var heatmapDays = 3
    private val createdAt = System.currentTimeMillis()
    private val fmt = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())
    private val tick = object : Runnable {
        override fun run() {
            refresh(false)
            h.postDelayed(this, 4000)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = C_BG
        window.navigationBarColor = C_BG
        tab = intent?.getIntExtra("tab", 5) ?: 5
        AdGuard.forget(this, "hermes_key", "hermes_base") // sisa dari fitur analisis AI yang sudah dihapus
        openWrtConnected = AdGuard.isConnected(this)
        connectedRouterUrl = AdGuard.saved(this, "base").orEmpty()
        showOpenWrtCredentials = !openWrtConnected
        sv = ScrollView(this).apply { background = radialBackground() }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(40))
        }
        sv.addView(root)
        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                setColor(0xFF101A14.toInt())
                setStroke(dp(1), 0xFF2D4436.toInt())
            }
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }
        radar = RadarView(this)
        scanStatus = tv("", 12f, C_GREEN, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), 0)
        }
        scanPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(24), dp(16), dp(14))
            visibility = View.GONE
            background = GradientDrawable().apply { setColor(C_CARD) }
        }
        scanPanel.addView(radar, LinearLayout.LayoutParams(dp(170), dp(170)))
        scanPanel.addView(scanStatus, LinearLayout.LayoutParams(-1, -2))

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = radialBackground()
        }
        outer.addView(scanPanel, LinearLayout.LayoutParams(-1, -2))
        outer.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        outer.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabBar)
        }, LinearLayout.LayoutParams(-1, -2))
        setContentView(outer)
    }

    @Deprecated("Deprecated in Android API; used for the system document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SAVE_REPORT || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                writer.write(pendingMarkdownReport ?: return)
            } ?: throw IllegalStateException("Tidak bisa membuka file tujuan")
            toast("Laporan Markdown tersimpan")
        } catch (e: Exception) {
            toast("Gagal menyimpan laporan: ${e.message ?: e.javaClass.simpleName}")
        }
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
                runOnUiThread {
                    audit = a
                    auditAt = System.currentTimeMillis()
                    refresh(true)
                }
            }.start()
        }
        h.post(tick)
    }

    override fun onPause() {
        super.onPause()
        h.removeCallbacks(tick)
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        scanExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun a11yOn(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return s.split(':').any { it.startsWith("$packageName/") }
    }

    @Suppress("DEPRECATION")
    private fun usageOn(): Boolean {
        val ops = getSystemService(APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
    }

    private fun refresh(force: Boolean) {
        val db = AdDb.get(this)
        val a = a11yOn()
        val u = usageOn()
        val running = AdAccessibilityService.alive
        val beat = AdAccessibilityService.lastBeat
        val grace = System.currentTimeMillis() - createdAt < 5000
        val s = "$tab|$logAll|${db.maxId()}|$a$u|$running$grace|$beat|${audit?.size}|${SdkScan.at(this)}|${AdAccessibilityService.durMin(this)}|${AdAccessibilityService.deadline / 30000}|$recordingSince|${Compare.count(this)}|${BankProfile.enabled(this)}|$heatmapDays|$cloneScanning|${cloneFlags?.size}|$laporBusy|${Lapor.at(this)}|$sistemBusy|${sistem?.size}"
        if (!force && s == sig) return
        sig = s
        val y = if (shownTab == tab) sv.scrollY else 0
        shownTab = tab
        buildTabs()
        root.removeAllViews()
        when (tab) {
            0 -> tabStatus(a, u, running, beat, grace)
            1 -> tabSuspects(db, a)
            2 -> tabSdk(db)
            3 -> tabLog(db)
            4 -> tabWaspada()
            5 -> tabOpenWrt()
        }
        sv.post { sv.scrollTo(0, y) }
    }

    // ===== LAPOR IKLAN: satu ketukan saat iklan muncul =====
    private fun tabLapor() {
        root.addView(section("LAPOR IKLAN"))
        root.addView(card {
            addView(tv("Iklan baru muncul? Ketuk tombol di bawah. Ad Detektif membaca riwayat 5 menit terakhir lalu menunjuk tersangka — tanpa layanan latar belakang, aman untuk mBanking.", 10f, C_DIM, false))
            addView(btn(if (laporBusy) "Menganalisis…" else "Iklan muncul sekarang!") {
                if (laporBusy) return@btn
                if (!usageOn()) { toast("Aktifkan Akses Penggunaan dulu"); return@btn }
                laporBusy = true
                refresh(true)
                val appCtx = applicationContext
                Thread {
                    try { Lapor.capture(appCtx) } catch (_: Exception) {}
                    runOnUiThread {
                        laporBusy = false
                        if (!isFinishing && !isDestroyed) refresh(true)
                    }
                }.start()
            })
            addView(tv("Lebih cepat: tambahkan ubin “Iklan muncul!” ke panel Quick Settings (tarik panel dari atas → ikon pensil). Cukup ketuk ubin saat iklan tampil.", 10f, C_DIM, false).apply { setPadding(0, dp(6), 0, 0) })
        })
        Lapor.load(this).take(3).forEach { l ->
            root.addView(card {
                addView(tv("LAPORAN · ${fmt.format(Date(l.ts))}", 11f, C_CYAN, true))
                when {
                    !l.usageOk -> addView(tv("Akses Penggunaan mati saat laporan dibuat, jadi tidak ada data.", 10f, C_RED, false))
                    l.kandidat.isEmpty() -> addView(tv("Tidak ada kandidat dalam 5 menit terakhir. Iklan mungkin datang dari jendela melayang/layanan yang tidak meninggalkan jejak aktivitas.", 10f, C_AMBER, false))
                    else -> {
                        l.kandidat.forEachIndexed { i, k ->
                            val color = if (i == 0 && k.skor >= 100) C_RED else if (k.skor >= 50) C_AMBER else C_TEXT
                            addView(tv("${i + 1}. ${k.label} · skor ${k.skor}", 12f, color, true).apply {
                                setPadding(0, dp(6), 0, 0)
                                setOnClickListener { openAppInfo(k.pkg) }
                            })
                            k.alasan.forEach { addView(tv("• $it", 10f, C_DIM, false)) }
                        }
                        addView(tv("Skor hanya indikator; ketuk nama untuk membuka Info App.", 9f, C_DIM, false).apply { setPadding(0, dp(6), 0, 0) })
                    }
                }
                if (l.usageOk) {
                    addView(tv("DOMAIN DI QUERY LOG · ±1 MENIT SEBELUM LAPORAN", 10f, C_CYAN, true).apply { setPadding(0, dp(10), 0, dp(2)) })
                    if (l.dns.isEmpty()) {
                        if (l.dnsNote.isNotBlank()) addView(tv(l.dnsNote, 10f, C_AMBER, false))
                        addView(btn(if (laporBusy) "Mencocokkan…" else "Cocokkan Query Log") {
                            if (laporBusy) return@btn
                            laporBusy = true
                            refresh(true)
                            val appCtx = applicationContext
                            Thread {
                                try { Lapor.attachDns(appCtx, l.ts) } catch (_: Exception) {}
                                runOnUiThread {
                                    laporBusy = false
                                    if (!isFinishing && !isDestroyed) refresh(true)
                                }
                            }.start()
                        })
                    } else {
                        l.dns.take(10).forEach { d ->
                            val color = when {
                                d.iklan && !d.blocked -> C_RED
                                d.iklan -> C_GREEN
                                else -> C_DIM
                            }
                            val status = if (d.blocked) "DIBLOK" else "LOLOS"
                            addView(tv("${if (d.iklan) "● " else "○ "}${d.host} ×${d.n} · $status", 10f, color, d.iklan))
                        }
                        if (l.dns.size > 10) addView(tv("+${l.dns.size - 10} domain lain", 9f, C_DIM, false))
                        addView(tv("Merah = domain iklan yang LOLOS. Hanya korelasi IP klien dan waktu; tidak membuktikan app tertentu yang meminta domain itu.", 9f, C_DIM, false).apply { setPadding(0, dp(4), 0, 0) })
                    }
                }
            })
        }
    }

    // ===== IKLAN SISTEM XIAOMI (MSA & app bawaan) =====
    private fun tabIklanSistem() {
        root.addView(section("IKLAN SISTEM XIAOMI · MSA & APP BAWAAN"))
        root.addView(card {
            addView(tv("Di HP Xiaomi/HyperOS, iklan sering datang dari komponen sistem (MSA dan app bawaan), bukan dari aplikasi yang kamu pasang, jadi tidak muncul di tab SDK.", 10f, C_DIM, false))
            addView(tv("LANGKAH UTAMA", 10f, C_CYAN, true).apply { setPadding(0, dp(8), 0, dp(2)) })
            addView(tv("1. Pengaturan → Sidik jari, data wajah & kunci layar (atau Kata sandi & keamanan) → Otorisasi & pencabutan → matikan \"msa\" → Cabut. Perlu internet; ulangi jika gagal.", 10f, C_TEXT, false))
            addView(tv("2. Pengaturan → Privasi → Layanan iklan → matikan rekomendasi iklan personal. Ini hanya mengurangi personalisasi; jumlah iklan di app bawaan tidak berkurang.", 10f, C_TEXT, false))
            addView(tv("Hanya iklan sistem Xiaomi yang terpengaruh; iklan dari aplikasi pihak ketiga tidak. Jalur menu bisa berbeda per versi dan wilayah.", 9f, C_DIM, false).apply { setPadding(0, dp(4), 0, 0) })
            addView(btn(if (sistemBusy) "Memeriksa…" else "Periksa komponen iklan sistem") {
                if (sistemBusy) return@btn
                sistemBusy = true
                refresh(true)
                val appCtx = applicationContext
                Thread {
                    val hasil = try { IklanSistem.periksa(appCtx) } catch (_: Exception) { emptyList() }
                    runOnUiThread {
                        sistemBusy = false
                        sistem = hasil
                        if (!isFinishing && !isDestroyed) refresh(true)
                    }
                }.start()
            })
        })
        val hasil = sistem ?: return
        if (hasil.isEmpty()) {
            root.addView(card { addView(tv("Tidak ada komponen iklan sistem Xiaomi yang dikenal di HP ini.", 11f, C_GREEN, false)) })
            return
        }
        if (!Lapor.usageOn(this)) root.addView(tv("Akses Penggunaan mati, jadi jumlah tampil tidak diketahui.", 10f, C_AMBER, false))
        val tanda = IklanSistem.tanda(this)
        root.addView(card {
            addView(tv("CARA MEMBACA HASIL", 10f, C_CYAN, true))
            addView(tv("\"Paket terpasang\" BUKAN berarti iklannya masih jalan. Mencabut otorisasi msa tidak menghapus atau menonaktifkan app-nya, dan Android tidak mengizinkan Ad Detektif membaca status pencabutan itu. Ukuran yang bisa dipercaya: apakah komponen masih muncul di layar SETELAH kamu mematikannya.", 10f, C_TEXT, false))
            addView(tv(
                if (tanda > 0) "Ditandai sudah dimatikan: ${fmt.format(Date(tanda))}. Pakai HP seperti biasa beberapa hari, lalu periksa lagi."
                else "Setelah mengikuti langkah di atas, ketuk tombol di bawah. Hitungan \"sejak ditandai\" baru mulai dari saat itu; angka 72 jam masih mencakup waktu sebelum kamu mematikannya.",
                10f, C_DIM, false
            ).apply { setPadding(0, dp(4), 0, 0) })
            addView(btn(if (tanda > 0) "Tandai ulang: sudah kumatikan (mulai dari sekarang)" else "Tandai: sudah kumatikan") {
                IklanSistem.tandai(this@MainActivity)
                sistem = null
                toast("Ditandai. Periksa lagi nanti untuk melihat hasilnya")
                refresh(true)
            })
            if (tanda > 0) addView(btn("Hapus tanda") { IklanSistem.hapusTanda(this@MainActivity); sistem = null; refresh(true) })
        })
        hasil.forEach { c ->
            root.addView(card {
                addView(tv(c.label, 13f, C_TEXT, true))
                addView(tv(c.pkg, 9f, C_DIM, false))
                addView(tv(if (c.terpasangAktif) "Paket: terpasang" else "Paket: dinonaktifkan", 10f, C_DIM, false))
                val rentang = when {
                    c.tampil72j == 0 -> "Tampil di layar (72 jam): 0×"
                    else -> "Tampil di layar (72 jam): ${c.tampil72j}× · terakhir ${fmt.format(Date(c.terakhir))}"
                }
                addView(tv(rentang, 11f, if (c.tampil72j > 0) C_AMBER else C_DIM, true))
                c.sejakTanda?.let { n ->
                    addView(tv("Sejak ditandai: $n×" + if (n == 0) " (belum tampil lagi)" else " (MASIH tampil setelah dimatikan)", 11f, if (n == 0) C_GREEN else C_RED, true))
                }
                addView(tv(c.peran, 10f, C_DIM, false))
                addView(tv("CARA MEMATIKAN: ${c.langkah}", 9f, C_TEXT, false).apply { setPadding(0, dp(4), 0, 0) })
                setOnClickListener { openAppInfo(c.pkg) }
            })
        }
        root.addView(tv("Ketuk kartu untuk membuka Info App. \"Tampil N×\" hanya menghitung saat komponen itu muncul di layar. Layanan latar belakang seperti msa bisa aktif tanpa pernah tampil di layar, jadi 0× bukan bukti bersih; hasil lebih bermakna jika iklan sistem yang kamu lihat memang berupa layar/jendela.", 9f, C_DIM, false))
    }

    // ===== TAB 0: STATUS =====
    private fun tabStatus(a: Boolean, u: Boolean, running: Boolean, beat: Long, grace: Boolean) {
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        brand.addView(TextView(this).apply {
            text = "◈"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(C_GREEN)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF1A4A2B.toInt(), 0xFF0F2216.toInt())).apply {
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), C_GREEN)
            }
            elevation = dp(8).toFloat()
        }, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(10) })
        brand.addView(tv("AD DETEKTIF", 22f, C_GREEN, true))
        root.addView(brand)
        root.addView(
            tv("Pelacak iklan yang muncul tanpa dibuka", 12f, C_DIM, false)
                .apply { setPadding(0, 0, 0, dp(14)) }
        )

        tabLapor()
        if (sistemRelevan) tabIklanSistem()

        root.addView(card {
            when {
                !a -> addView(tv("○ Pemantauan real-time MATI (aman untuk mBanking)", 12f, C_AMBER, true))
                BankProfile.enabled(this@MainActivity) -> addView(tv("● Mode mBanking AKTIF — Aksesibilitas dimatikan", 12f, C_GREEN, true))
                running -> {
                    val left = ((AdAccessibilityService.deadline - System.currentTimeMillis()) / 60000L).coerceAtLeast(0L)
                    addView(tv("● Memantau — mati otomatis ±$left menit lagi", 12f, C_GREEN, true))
                    addView(tv("Matikan dulu sebelum membuka mBanking (aplikasi bank menolak berjalan saat Aksesibilitas aktif).", 10f, C_AMBER, false))
                }
                grace -> addView(tv("… memeriksa layanan", 12f, C_DIM, false))
                else -> addView(tv("○ Aksesibilitas tercentang di pengaturan tapi layanan tidak berjalan. Matikan lalu nyalakan lagi.", 12f, C_RED, true))
            }
            addView(tv("Durasi pantau (lalu mati sendiri):", 11f, C_DIM, false).apply { setPadding(0, dp(8), 0, dp(4)) })
            val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            for ((m, t) in listOf(30 to "30 mnt", 120 to "2 jam", 360 to "6 jam")) {
                row.addView(
                    toggleBtn(t, AdAccessibilityService.durMin(this@MainActivity) == m) {
                        AdAccessibilityService.setDurMin(this@MainActivity, m)
                        refresh(true)
                    },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(2); marginEnd = dp(2) }
                )
            }
            addView(row)
            if (running) {
                addView(
                    btn("Matikan pemantauan sekarang") {
                        try { AdAccessibilityService.instance?.disableSelf() } catch (_: Exception) {}
                        h.postDelayed({ refresh(true) }, 700)
                    },
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
                )
            } else {
                addView(
                    btn("Mulai pantau (buka Aksesibilitas)") { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
                )
            }
        })

        // ===== Mode mBanking (sekali ketuk) =====
        root.addView(section("MODE MBANKING"))
        root.addView(card {
            val mbOn = BankProfile.enabled(this@MainActivity)
            if (mbOn) {
                addView(tv("● Mode mBanking AKTIF — pemantauan mati, aman membuka aplikasi bank.", 12f, C_GREEN, true))
                addView(btn("Selesai mBanking — kembali ke pemantauan") {
                    BankProfile.setEnabled(this@MainActivity, false)
                    refresh(true)
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
            } else {
                addView(tv("Sekali ketuk: matikan Aksesibilitas sekarang juga agar aplikasi bank bisa dibuka tanpa risiko overlay/iklan muncul di atas sesi perbankan.", 10f, C_DIM, false))
                addView(btn("Aktifkan mode mBanking (matikan Aksesibilitas)") {
                    BankProfile.activate(this@MainActivity)
                    toast("Mode mBanking aktif — pemantauan dimatikan")
                    h.postDelayed({ refresh(true) }, 700)
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
            }
            scanExecutor.execute {
                val banks = try { BankProfile.detectBanks(this@MainActivity) } catch (_: Exception) { emptyList() }
                runOnUiThread {
                    if (isFinishing || isDestroyed || tab != 0) return@runOnUiThread
                    removeAllViews()
                    addView(tv(if (mbOn) "● Mode mBanking AKTIF — pemantauan mati, aman membuka aplikasi bank." else "Mode mBanking: matikan Aksesibilitas sekali ketuk sebelum membuka mBanking.", 11f, if (mbOn) C_GREEN else C_AMBER, true))
                    if (banks.isEmpty()) {
                        addView(tv("Tidak ada aplikasi bank/e-wallet yang dikenali di perangkat ini.", 10f, C_DIM, false))
                    } else {
                        addView(tv("Aplikasi keuangan terdeteksi (ketuk = info app):", 10f, C_DIM, false).apply { setPadding(0, dp(6), 0, dp(2)) })
                        for ((pkg, label) in banks) {
                            addView(tv("• $label ($pkg)", 11f, C_CYAN, false).apply {
                                setOnClickListener { openAppInfo(pkg) }
                            })
                        }
                    }
                }
            }
        }, LinearLayout.LayoutParams(-1, -2))

        root.addView(section("IZIN"))
        permRow("Aksesibilitas (deteksi real-time)", a) { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        permRow("Akses Penggunaan (riwayat 24 jam)", u) { open(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        if (!a) {
            root.addView(
                tv(
                    "Android 13+: jika tombol aktifkan abu-abu, buka Info Aplikasi Ad Detektif → menu ⋮ → \"Izinkan setelan terbatas\", lalu ulangi.",
                    11f,
                    C_AMBER,
                    false
                ).apply { setPadding(0, dp(4), 0, dp(6)) }
            )
            root.addView(btn("Buka Info Aplikasi") { openAppInfo(packageName) })
        }

        root.addView(section("RIWAYAT 72 JAM (TANPA LAYANAN)"))
        root.addView(btn("Scan riwayat iklan") { startUsageScan() })
        root.addView(
            tv(
                "Membaca riwayat Android: iklan SDK yang pernah tampil (beserta app yang sedang dipakai saat itu) dan app tanpa ikon. Tidak butuh layanan latar belakang. Butuh Akses Penggunaan.",
                10f,
                C_DIM,
                false
            ).apply { setPadding(0, dp(6), 0, 0) }
        )

        val list = audit ?: emptyList()
        val ovCount = list.count { it.overlay }
        val hidCount = list.count { it.hidden }
        root.addView(section("AUDIT IZIN & APLIKASI TERSEMBUNYI"))
        if (audit == null) {
            root.addView(tv("Memuat daftar aplikasi…", 12f, C_DIM, false))
        } else {
            root.addView(
                tv(
                    "$ovCount aplikasi berizin melayang · $hidCount tanpa ikon launcher",
                    11f,
                    C_DIM,
                    false
                ).apply { setPadding(0, 0, 0, dp(6)) }
            )
            for (x in list.sortedWith(compareByDescending<AuditApp> { it.overlay && it.hidden }.thenBy { it.label.lowercase() }).take(25)) {
                val badges = listOfNotNull(
                    if (x.overlay) "izin melayang" else null,
                    if (x.hidden) "tanpa ikon" else null
                ).joinToString(" · ")
                root.addView(card {
                    addView(tv(x.label, 13f, C_TEXT, true))
                    addView(tv(x.pkg, 10f, C_DIM, false))
                    addView(tv(badges, 11f, if (x.overlay) C_AMBER else C_CYAN, false))
                    setOnClickListener { openAppInfo(x.pkg) }
                    setOnLongClickListener { uninstallPkg(x.pkg); true }
                })
            }
        }

        // ===== Bandingkan antar-scan (fitur #2) =====
        root.addView(section("BANDINGKAN ANTAR-SCAN"))
        val pair = Compare.lastTwo(this)
        if (pair == null) {
            root.addView(
                tv(
                    "Belum ada dua scan untuk dibandingkan. Jalankan \"Scan riwayat iklan\" (atau pindai SDK) dua kali — misalnya sebelum dan sesudah memasang aplikasi baru — lalu hasil naik/turun akan muncul di sini.",
                    10f, C_DIM, false
                )
            )
        } else {
            val (old, now) = pair
            val labels = HashMap<String, String>()
            for (s in AdDb.get(this).summary()) labels[s.pkg] = s.label
            for ((pkg, lbl) in audit.orEmpty().map { it.pkg to it.label }) labels[pkg] = lbl
            root.addView(tv("${fmt.format(Date(old.at))} → ${fmt.format(Date(now.at))}", 10f, C_DIM, false).apply { setPadding(0, 0, 0, dp(6)) })
            val diff = Compare.adDiff(old, now)
            if (diff.isEmpty()) {
                root.addView(tv("Jumlah iklan SDK tidak berubah antar scan.", 11f, C_GREEN, false))
            }
            for (d in diff.take(10)) {
                val delta = d.after - d.before
                val name = labels[d.pkg] ?: d.pkg
                root.addView(card {
                    addView(tv(name, 13f, C_TEXT, true))
                    addView(tv(d.pkg, 10f, C_DIM, false))
                    addView(
                        tv("iklan SDK: ${d.before} → ${d.after}  (${if (delta > 0) "+" else ""}$delta)", 12f,
                            if (delta > 0) C_RED else C_GREEN, true)
                    )
                    setOnClickListener { openAppInfo(d.pkg) }
                })
            }
            val added = Compare.sdkAdded(old, now)
            val removed = Compare.sdkRemoved(old, now)
            if (added.isNotEmpty() || removed.isNotEmpty()) {
                root.addView(
                    tv(
                        "SDK statis: +${added.size} app baru ber-SDK iklan" +
                            if (removed.isNotEmpty()) " · −${removed.size} tidak lagi terdeteksi" else "",
                        11f, if (added.isNotEmpty()) C_AMBER else C_CYAN, false
                    ).apply { setPadding(0, dp(4), 0, 0) }
                )
                for (p in added.take(6)) root.addView(tv("• baru: ${labels[p] ?: p} ($p)", 10f, C_AMBER, false))
                for (p in removed.take(6)) root.addView(tv("• hilang: ${labels[p] ?: p} ($p)", 10f, C_DIM, false))
            }
            root.addView(
                btn("Reset riwayat perbandingan") {
                    Compare.clear(this)
                    toast("Snapshot perbandingan dihapus")
                    refresh(true)
                },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            )
        }

        // ===== Changelog / riwayat versi (fitur #12) =====
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "?" } catch (_: Exception) { "?" }
        val seenVer = getSharedPreferences("mon", MODE_PRIVATE).getString("seenVer", "") ?: ""
        if (seenVer != ver) getSharedPreferences("mon", MODE_PRIVATE).edit().putString("seenVer", ver).apply()
        root.addView(section("RIWAYAT VERSI · v$ver"))
        CHANGELOG.forEach { (v, items) ->
            val isNew = v == ver && seenVer != v
            root.addView(tv(if (isNew) "$v  (pembaruan terbaru)" else v, 12f, if (isNew) C_GREEN else C_CYAN, true)
                .apply { setPadding(0, dp(6), 0, dp(2)) })
            for (it in items) root.addView(tv("· $it", 10f, C_TEXT, false).apply { setPadding(dp(6), 0, 0, 0) })
        }
    }

    // ===== TAB OPENWRT: MANUAL QUERY LOG CAPTURE =====
    private fun tabOpenWrt() {
        root.addView(section("OPENWRT · ADGUARD QUERY LOG"))
        val savedUrl = AdGuard.saved(this, "base").orEmpty().removePrefix("http://").removePrefix("https://")
        val url = EditText(this).apply { hint = "IP router, contoh 192.168.1.1"; setText(savedUrl); setSingleLine(true); isEnabled = !openWrtConnected }
        root.addView(url)
        if (showOpenWrtCredentials || !openWrtConnected) {
            val username = EditText(this).apply { hint = "Username LuCI"; setText(AdGuard.saved(this@MainActivity, "user")); setSingleLine(true) }
            val password = EditText(this).apply { hint = "Password LuCI"; inputType = 129; setText(AdGuard.saved(this@MainActivity, "pass")); setSingleLine(true) }
            root.addView(username); root.addView(password)
            root.addView(btn("Simpan & hubungkan") {
                try {
                    AdGuard.save(this, url.text.toString(), username.text.toString(), password.text.toString())
                    openWrtConnected = false
                    AdGuard.setConnected(this, false)
                    Thread {
                        val connected = try { AdGuard.query(this, 1, ""); true } catch (_: Exception) { false }
                        AdGuard.setConnected(this, connected)
                        runOnUiThread {
                            openWrtConnected = connected
                            connectedRouterUrl = AdGuard.saved(this, "base").orEmpty()
                            showOpenWrtCredentials = !connected
                            toast(if (connected) "Terhubung ke OpenWrt" else "Koneksi OpenWrt gagal; periksa IP dan kredensial")
                            refresh(true)
                        }
                    }.start()
                } catch (e: Exception) { toast(e.message ?: "IP router tidak valid") }
            })
        } else {
            root.addView(tv("● Terhubung ke OpenWrt · $connectedRouterUrl", 12f, C_GREEN, true))
            root.addView(btn("Ubah koneksi / sambungkan ulang") { showOpenWrtCredentials = true; openWrtConnected = false; refresh(true) })
        }
        root.addView(tv("Masukkan IP/host saja (http:// ditambahkan otomatis). Query Log menunjukkan domain lolos/diblok untuk IP klien dan jendela rekaman; tidak bisa memastikan domain dipicu app tertentu.", 10f, C_DIM, false))
        root.addView(section("SCAN MANUAL · DOMAIN LOLOS / TERBLOK"))
        root.addView(tv("Pilih app, lalu mulai rekam dan gunakan app tersebut secara manual. Hentikan untuk membaca Query Log. Hasil berdasarkan klien+waktu; tidak membuktikan app sebagai penyebab DNS.", 10f, C_AMBER, false))
        root.addView(section("REKAM MANUAL"))
        val apps = AdGuard.installedApps(this)
        if (apps.isEmpty()) {
            return
        }
        val search = EditText(this).apply { hint = "Cari nama app atau package ID"; setSingleLine(true) }
        val spinner = Spinner(this)
        var filteredApps = apps
        fun updateAppOptions(query: String) {
            filteredApps = AdGuard.filterApps(apps, query)
            spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, filteredApps.map { "${it.second} (${it.first})" })
        }
        updateAppOptions("")
        root.addView(search)
        root.addView(spinner)
        val targetButton = btn(if (recordingSince == 0L) "Mulai rekam & buka app" else "Selesai — ambil Query Log") {
            val pkg = if (recordingSince == 0L) filteredApps.getOrNull(spinner.selectedItemPosition)?.first else selectedTarget
            if (pkg == null) return@btn
            if (recordingSince == 0L) {
                if (!openWrtConnected) { toast("Hubungkan ke OpenWrt terlebih dahulu"); return@btn }
                selectedTarget = pkg; recordingSince = System.currentTimeMillis()
                try { startActivity(packageManager.getLaunchIntentForPackage(pkg) ?: throw IllegalStateException("App tidak punya launcher")) }
                catch (e: Exception) { recordingSince = 0L; toast(e.message ?: "Tidak bisa membuka app") }
            } else {
                val start = recordingSince; val target = selectedTarget
                recordingSince = 0L
                Thread {
                    val result = try {
                        val entries = AdGuard.query(this, 1000, "")
                        val ip = AdGuard.localIp()
                        val endedAt = System.currentTimeMillis()
                        val locals = ClientMatch.localAddresses() + listOfNotNull(ip).mapNotNull { ClientMatch.key(it) }
                        val rawClientEntries = entries.filter { ClientMatch.matches(it.client, locals) }
                        val relevant = rawClientEntries.filter { QueryLogWindow.contains(it.time, start, endedAt) }
                        val validTimes = entries.map { it.time }.filter { it > 0 }
                        val oldest = validTimes.minOrNull()
                        val newest = validTimes.maxOrNull()
                        val logOverlaps = oldest != null && newest != null && QueryLogWindow.overlaps(start, endedAt, oldest, newest)
                        buildString {
                            appendLine("# Ad Detektif · laporan AdGuard Query Log")
                            appendLine()
                            appendLine("- **Target app:** ${apps.firstOrNull { it.first == target }?.second ?: target} (`$target`)")
                            appendLine("- **Mulai rekam:** ${fmt.format(Date(start))}")
                            appendLine("- **Selesai ambil log:** ${fmt.format(Date())}")
                            appendLine("- **IP HP saat selesai:** ${ip ?: "tidak tersedia"}")
                            appendLine("- **Cakupan Query Log:** ${entries.size} entri terbaru (request limit 1000; jumlah entri yang diterima dibatasi router; log di luar jendela ini tidak termasuk)")
                            appendLine("- **Entri raw dari IP HP, IPv4 atau IPv6 (tanpa filter waktu):** ${rawClientEntries.size}")
                            appendLine("- **Rentang waktu log yang diterima:** ${oldest?.takeIf { it > 0 }?.let { fmt.format(Date(it)) } ?: "tidak tersedia"} — ${newest?.takeIf { it > 0 }?.let { fmt.format(Date(it)) } ?: "tidak tersedia"}")
                            appendLine("- **Jendela rekaman (toleransi ±5 dtk):** ${fmt.format(Date(start - 5000))} — ${fmt.format(Date(endedAt + 5000))}")
                            val blocked = relevant.filter { AdGuard.isBlockedReason(it.reason) }
                            val passed = relevant.filterNot { AdGuard.isBlockedReason(it.reason) }
                            appendLine("- **Cocok waktu dan IP:** ${relevant.size} dari ${entries.size} entri")
                            appendLine("- **Kemungkinan lolos:** ${passed.size}")
                            appendLine("- **Kemungkinan diblokir:** ${blocked.size}")
                            appendLine()
                            appendLine("> Korelasi hanya berdasarkan IP klien dan waktu; tidak membuktikan app target memicu DNS. Alasan non-blocked tidak membuktikan koneksi berhasil.")
                            if (relevant.isEmpty()) {
                                appendLine("\nTidak ditemukan entri yang cocok; ini bukan bukti bahwa tidak ada aktivitas DNS.")
                                if (rawClientEntries.isNotEmpty()) appendLine("Ada entri raw dari IP HP, tetapi tidak ada yang cocok dalam jendela waktu rekaman.")
                                if (rawClientEntries.isEmpty()) {
                                    val inWindow = entries.filter { QueryLogWindow.contains(it.time, start, endedAt) }.groupingBy { it.client }.eachCount().entries.sortedByDescending { it.value }.take(8)
                                    appendLine("Tidak ada entri dari IPv4/IPv6 HP sama sekali. Klien yang terlihat di jendela rekaman: " + (inWindow.joinToString(", ") { "${it.key} (${it.value})" }.ifBlank { "tidak ada" }) + ".")
                                }
                                if (oldest != null && newest != null && !logOverlaps) appendLine("Petunjuk: rentang log yang dikembalikan tidak bertumpang tindih dengan jendela rekaman; log lama mungkin terpotong karena batas 200 entri router.")
                            }
                            appendLine()
                            appendLine("## Entri DNS")
                            appendLine()
                            appendLine("| Waktu | Domain (query / target rule) | Tipe | Client | Reason | Rule | Service | Upstream | Status | ms |")
                            appendLine("|---|---|---|---|---|---|---|---|---|---:|")
                            relevant.forEach { entry ->
                                fun cell(value: String) = value.replace("|", "\\|").replace("\n", " ").replace("\r", " ").ifBlank { "—" }
                                val domain = entry.host.ifBlank { entry.ruleDomain.takeIf { it.isNotBlank() }?.let { "$it (dari rule)" }.orEmpty() }
                                appendLine("| ${fmt.format(Date(entry.time))} | ${cell(domain)} | ${cell(entry.type)} | ${cell(entry.client)} | ${cell(entry.reason)} | ${cell(entry.rules)} | ${cell(entry.serviceName)} | ${cell(entry.upstream)} | ${cell(entry.status)} | ${String.format(Locale.US, "%.2f", entry.elapsedMs)} |")
                            }
                        }
                    } catch (e: Exception) { "# Gagal mengambil Query Log\n\n${e.message ?: e.javaClass.simpleName}" }
                    runOnUiThread {
                        pendingMarkdownReport = result
                        root.addView(section("LAPORAN MARKDOWN"))
                        root.addView(tv("Laporan ${result.length} karakter siap. Simpan sebagai .md atau bagikan teks.", 11f, C_TEXT, false))
                        root.addView(btn("Simpan laporan .md") {
                            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "text/markdown"
                                putExtra(Intent.EXTRA_TITLE, "ad-detektif-querylog-${System.currentTimeMillis()}.md")
                            }, REQUEST_SAVE_REPORT)
                        })
                        root.addView(btn("Bagikan laporan") {
                            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/markdown").putExtra(Intent.EXTRA_TEXT, result), "Bagikan laporan"))
                        })
                        sv.post { sv.fullScroll(View.FOCUS_DOWN) }
                    }
                }.start()
                refresh(true)
            }
        }
        root.addView(tv("Pilih app, mulai rekam, buka app target, lalu kembali dan hentikan. Query log hanya indikasi DNS, bukan bukti bahwa target app menyebabkannya.", 10f, C_DIM, false))
        root.addView(targetButton)
        val recording = recordingSince != 0L
        search.isEnabled = !recording
        spinner.isEnabled = !recording
        targetButton.isEnabled = recording || filteredApps.isNotEmpty()
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateAppOptions(s?.toString().orEmpty())
                targetButton.isEnabled = recordingSince != 0L || filteredApps.isNotEmpty()
            }
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
    }

    // ===== TAB 1: TERSANGKA =====
    private fun tabSuspects(db: AdDb, a: Boolean) {
        root.addView(btn("Scan riwayat iklan") { startUsageScan() })
        root.addView(section("TERSANGKA (urut skor iklan SDK)"))

        val byPkg = db.summary().groupBy { it.pkg }
        data class Row(val pkg: String, val label: String, val score: Int, val count: Int, val last: Long)

        val rows = byPkg.mapNotNull { (pkg, list) ->
            var sc = 0
            var cnt = 0
            for (x in list) {
                val w = Core.weight[x.src] ?: 0
                if (w > 0) {
                    sc += w * minOf(x.n, 20)
                    cnt += x.n
                }
            }
            if (sc <= 0) null else Row(pkg, list.first().label, sc, cnt, list.maxOf { it.last })
        }.sortedByDescending { it.score }.take(15)

        if (rows.isEmpty()) {
            root.addView(
                tv(
                    if (a) {
                        "Belum ada iklan SDK. Tekan \"Scan riwayat iklan\" (butuh Akses Penggunaan) atau nyalakan pantau sementara di tab STATUS."
                    } else {
                        "Tekan \"Scan riwayat iklan\" — tidak perlu Aksesibilitas."
                    },
                    12f,
                    C_DIM,
                    false
                )
            )
            return
        }

        val top = rows.first().score.toFloat()
        for (r in rows) {
            val color = if (r.score >= 20) C_RED else if (r.score >= 8) C_AMBER else C_CYAN
            root.addView(card {
                addView(tv(r.label, 15f, C_TEXT, true))
                addView(tv(r.pkg, 10f, C_DIM, false))
                addView(tv("iklan SDK ×${r.count}", 11f, color, false))
                addView(bar(r.score / top, color))

                val evs = db.forPkg(r.pkg, 40, Core.AD_SDK)
                val sdkNames = evs.mapNotNull { Core.sdkFromDetail(it.detail) }.distinct()
                if (sdkNames.isNotEmpty()) {
                    addView(tv("SDK iklan: ${sdkNames.joinToString(", ")}", 11f, C_CYAN, true))
                }
                addView(tv("Iklan terakhir:", 10f, C_DIM, true).apply { setPadding(0, dp(4), 0, 0) })
                for (e in evs.take(4)) {
                    addView(
                        tv("${fmt.format(Date(e.ts))} · iklan SDK\n${e.detail}", 10f, C_TEXT, false)
                            .apply { setPadding(0, dp(3), 0, 0) }
                    )
                }
                addView(
                    tv("skor ${r.score} · terakhir ${fmt.format(Date(r.last))}  — ketuk: info app, tahan: copot", 10f, C_DIM, false)
                        .apply { setPadding(0, dp(4), 0, 0) }
                )
                // ===== Kartu aksi cepat (fitur #3) =====
                val acts = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
                acts.addView(
                    toggleBtn("Cabut izin melayang", false) { revokeOverlay(r.pkg) },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(3); topMargin = dp(6) }
                )
                acts.addView(
                    toggleBtn("Hentikan paksa", false) { forceStop(r.pkg) },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(3); marginEnd = dp(3); topMargin = dp(6) }
                )
                acts.addView(
                    toggleBtn("Bersihkan log", false) {
                        db.deletePkg(r.pkg)
                        toast("Log ${r.label} dibersihkan")
                        refresh(true)
                    },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(3); topMargin = dp(6) }
                )
                addView(acts)
                setOnClickListener { openAppInfo(r.pkg) }
                setOnLongClickListener { uninstallPkg(r.pkg); true }
            })
        }
    }

    // ===== TAB WASPADA: APP BERISIKO =====
    private fun tabWaspada() {
        root.addView(section("WASPADA · APLIKASI BERISIKO"))
        root.addView(tv("Indikator lokal untuk membantu pemeriksaan, bukan bukti aplikasi berbahaya. Tidak meminta izin baru.", 10f, C_DIM, false))
        root.addView(btn(if (waspadaScanning) "Sedang memindai…" else "Pindai aplikasi") {
            if (waspadaScanning) return@btn
            waspadaScanning = true
            refresh(true)
            scanExecutor.execute {
                val found = try { Waspada.pindai(this) } catch (_: Exception) { emptyList() }
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        waspada = found
                        waspadaAt = System.currentTimeMillis()
                        waspadaScanning = false
                        refresh(true)
                    }
                }
            }
        })
        if (waspadaScanning) root.addView(tv("Memindai izin dan akses khusus…", 11f, C_CYAN, false))

        val list = waspada
        if (list == null) {
            root.addView(tv("Belum dipindai. Tekan tombol di atas.", 12f, C_DIM, false))
            return
        }
        root.addView(tv("Dipindai ${fmt.format(Date(waspadaAt))} · ${list.size} aplikasi perlu ditinjau", 10f, C_DIM, false))
        if (list.isEmpty()) root.addView(tv("Tidak ditemukan indikator yang mencapai ambang tampilan.", 12f, C_GREEN, false))
        for (app in list) {
            val (score, reasons) = Waspada.skor(app, System.currentTimeMillis())
            val level = Waspada.tingkat(app, System.currentTimeMillis()) ?: continue
            val color = if (level == "TINGGI") C_RED else if (level == "SEDANG") C_AMBER else C_CYAN
            root.addView(card {
                addView(tv(app.label, 14f, C_TEXT, true))
                addView(tv(app.pkg, 10f, C_DIM, false))
                addView(tv("$level · skor $score", 12f, color, true))
                reasons.forEach { addView(tv("• $it", 10f, C_DIM, false)) }
                setOnClickListener { openAppInfo(app.pkg) }
                setOnLongClickListener { uninstallPkg(app.pkg); true }
            })
        }
    }

    /** Cabut izin "tampil di atas aplikasi lain" lewat layar pengaturan khusus izin itu. */
    private fun revokeOverlay(pkg: String) {
        try {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$pkg"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            toast("Matikan sakelar izin melayang, lalu kembali ke sini")
        } catch (_: Exception) {
            openAppInfo(pkg)
        }
    }

    /** Force-stop: butuh "Izinkan setelan terbatas" (Android 13+); jika ditolak, arahkan ke Info Aplikasi. */
    private fun forceStop(pkg: String) {
        try {
            (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager).killBackgroundProcesses(pkg)
            toast("Proses latar $pkg dihentikan (app masih bisa berjalan ulang sendiri)")
        } catch (_: Exception) {
            toast("Butuh izin — buka Info Aplikasi lalu pilih Paksa Berhenti")
            openAppInfo(pkg)
        }
    }

    // ===== TAB 2: LOG =====
    private fun tabLog(db: AdDb) {
        root.addView(section(if (logAll) "LOG: SEMUA KEJADIAN" else "LOG: HANYA IKLAN SDK"))

        val toggle = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8))
        }
        toggle.addView(
            toggleBtn("Hanya iklan SDK", !logAll) {
                logAll = false
                refresh(true)
            },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) }
        )
        toggle.addView(
            toggleBtn("Semua", logAll) {
                logAll = true
                refresh(true)
            },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4) }
        )
        root.addView(toggle)

        // ===== Heatmap waktu iklan (fitur #6) =====
        root.addView(section("HEATMAP JAM IKLAN"))
        val rangeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(4))
        }
        for ((d, t) in listOf(1 to "24 jam", 3 to "3 hari", 7 to "7 hari")) {
            rangeRow.addView(
                toggleBtn(t, heatmapDays == d) {
                    heatmapDays = d
                    refresh(true)
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(2); marginEnd = dp(2) }
            )
        }
        root.addView(rangeRow)
        val heat = Heatmap.render(this, heatmapDays)
        if (heat == null) {
            root.addView(tv("Belum ada catatan iklan SDK pada rentang ini. Jalankan \"Scan riwayat iklan\" dulu.", 10f, C_DIM, false))
        } else {
            root.addView(card {
                addView(tv("▁█ tinggi · ▁ rendah · tiap bar = 1 jam (00 → 23)", 9f, C_DIM, false))
                addView(tv(heat.first, 15f, C_CYAN, true).apply { setPadding(0, dp(4), 0, dp(4)) })
                addView(tv("00                                12                               23", 8f, C_DIM, false))
                addView(
                    tv(
                        "Jam puncak: " + heat.second.joinToString(" · ") { p -> String.format(Locale.getDefault(), "%02d:00 (%d×)", p.hour, p.count) },
                        11f, C_AMBER, true
                    ).apply { setPadding(0, dp(4), 0, 0) }
                )
            })
        }

        if (logAll) {
            root.addView(
                tv(
                    "Semua = termasuk app muncul tanpa dibuka (BG_LAUNCH), jendela melayang/toast (OVERLAY), dan app tanpa ikon (USAGE_HIDDEN).",
                    10f,
                    C_AMBER,
                    false
                ).apply { setPadding(0, 0, 0, dp(6)) }
            )
        }

        val ev = db.recent(60, if (logAll) null else Core.AD_SDK)
        if (ev.isEmpty()) {
            root.addView(tv("Kosong.", 12f, C_DIM, false))
        }
        for (e in ev) {
            val c = when (e.src) {
                Core.BG, Core.HIDDEN -> C_RED
                Core.OVERLAY -> C_AMBER
                Core.AD_SDK -> C_CYAN
                else -> C_DIM
            }
            root.addView(tv("${fmt.format(Date(e.ts))}  ${e.src}", 10f, c, true).apply { setPadding(0, dp(6), 0, 0) })
            root.addView(tv("${e.label} (${e.pkg})", 12f, C_TEXT, false))
            if (e.detail.isNotEmpty()) root.addView(tv(e.detail, 10f, C_DIM, false))
        }
        root.addView(
            btn("Hapus semua log") {
                db.clear()
                refresh(true)
            },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        )
    }

    // ===== TAB 2: SDK (pindai statis) =====
    private fun tabSdk(db: AdDb) {
        root.addView(btn("Pindai SDK iklan di semua aplikasi") { startSdkScan() })
        root.addView(
            tv("Membaca manifest tiap aplikasi (tanpa menjalankannya). Hanya membuktikan SDK iklan ADA, bukan bahwa iklannya tampil. Tanpa layanan latar belakang.", 10f, C_DIM, false)
                .apply { setPadding(0, dp(6), 0, 0) }
        )
        val at = SdkScan.at(this)
        val list = SdkScan.load(this)
        root.addView(section("APLIKASI BERISI SDK IKLAN (${list.size})"))
        if (at == 0L) {
            root.addView(tv("Belum pernah dipindai. Ketuk tombol di atas.", 12f, C_DIM, false))
            return
        }
        root.addView(tv("Dipindai ${fmt.format(Date(at))}", 10f, C_DIM, false).apply { setPadding(0, 0, 0, dp(6)) })
        val seen = db.summary().filter { it.src == Core.AD_SDK }.associate { it.pkg to it.n }
        for (x in list.take(80)) {
            root.addView(card {
                addView(tv(x.label, 14f, C_TEXT, true))
                addView(tv(x.pkg, 10f, C_DIM, false))
                addView(tv("SDK: ${x.sdks.joinToString(", ")}", 11f, C_CYAN, false))
                val n = seen[x.pkg] ?: 0
                if (n > 0) addView(tv("pernah tampil ×$n", 11f, C_RED, true))
                setOnClickListener { openAppInfo(x.pkg) }
                setOnLongClickListener { uninstallPkg(x.pkg); true }
            })
        }

        // ===== Deteksi kloning / sideloading (fitur #8) =====
        root.addView(section("KLONING & SIDELOAD"))
        root.addView(
            tv("Heuristik lokal: sumber pemasangan, flag debuggable, dan kemiripan nama paket. Hasil hanya indikasi — bukan bukti aplikasi palsu.", 10f, C_DIM, false)
                .apply { setPadding(0, 0, 0, dp(6)) }
        )
        root.addView(btn(if (cloneScanning) "Sedang memindai…" else "Pindai kloning / sideload") { startCloneScan() })
        if (cloneScanning) root.addView(tv("Memeriksa aplikasi terpasang…", 11f, C_CYAN, false))
        val flags = cloneFlags
        if (flags != null) {
            if (flags.isEmpty()) {
                root.addView(tv("✓ Tidak ada kandidat klon/sideload dari heuristik.", 12f, C_GREEN, false))
            } else {
                root.addView(tv("${flags.size} kandidat:", 11f, C_AMBER, true).apply { setPadding(0, dp(6), 0, dp(4)) })
                for (f in flags.take(40)) {
                    root.addView(card {
                        addView(tv(f.label, 13f, C_TEXT, true))
                        addView(tv(f.pkg, 10f, C_DIM, false))
                        addView(tv(f.reason, 11f, C_AMBER, false))
                        setOnClickListener { openAppInfo(f.pkg) }
                        setOnLongClickListener { uninstallPkg(f.pkg); true }
                    })
                }
            }
        }
    }

    private fun startCloneScan() {
        if (cloneScanning) return
        cloneScanning = true
        refresh(true)
        scanExecutor.execute {
            val found = try { CloneScan.run(this) } catch (_: Exception) { emptyList() }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    cloneFlags = found
                    cloneScanning = false
                    refresh(true)
                }
            }
        }
    }

    // ---------- pemindaian + animasi radar ----------
    private fun startUsageScan() {
        if (!usageOn()) {
            toast("Aktifkan Akses Penggunaan dulu")
            open(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            return
        }
        runScan(
            listOf("Membaca riwayat penggunaan 72 jam…", "Mencari activity SDK iklan…", "Menyusun hasil…"),
            { Audit.scanUsage(this) }
        ) { c ->
            when {
                c < 0 -> "Gagal membaca riwayat" to C_RED
                c == 0 -> "✓ Selesai — tidak ada catatan baru" to C_GREEN
                else -> "Selesai — $c catatan baru\n(lihat tab TERSANGKA dan LOG)" to C_AMBER
            }
        }
    }

    private fun startSdkScan() {
        runScan(
            listOf("Membaca daftar aplikasi terpasang…", "Memeriksa komponen iklan di manifest…", "Mencocokkan dengan daftar SDK…"),
            { SdkScan.run(this).size }
        ) { c ->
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

    // ---------- tab bar & helper UI ----------
    private fun buildTabs() {
        tabBar.removeAllViews()
        val names = listOf("STATUS", "TERSANGKA", "SDK", "LOG", "WASPADA", "OPENWRT")
        names.forEachIndexed { i, nm ->
            val on = i == tab
            val b = Button(this).apply {
                text = nm
                isAllCaps = false
                textSize = 11f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                setPadding(0, 0, 0, 0)
                setTextColor(if (on) C_TEXT else C_GREEN)
                background = if (on) GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF2F8A56.toInt(), 0xFF1E5A38.toInt())).apply {
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), C_GREEN)
                } else GradientDrawable().apply {
                    setColor(C_CARD)
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), 0xFF2D4436.toInt())
                }
                if (on) {
                    elevation = dp(8).toFloat()
                    setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                    background = LayerDrawable(arrayOf(background, glowDrawable()))
                }
                setOnClickListener {
                    tab = i
                    refresh(true)
                }
            }
            b.minWidth = dp(58)
            tabBar.addView(b, LinearLayout.LayoutParams(-2, dp(44)).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
    }

    private fun permRow(name: String, on: Boolean, go: () -> Unit) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        r.addView(tv((if (on) "● " else "○ ") + name, 12f, if (on) C_GREEN else C_RED, false), LinearLayout.LayoutParams(0, -2, 1f))
        if (!on) r.addView(btn("Aktifkan") { go() })
        root.addView(r)
    }

    private fun open(action: String) {
        try {
            startActivity(Intent(action))
        } catch (_: Exception) {
            toast("Tidak bisa membuka pengaturan")
        }
    }

    private fun openAppInfo(pkg: String) {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
        } catch (_: Exception) {
            toast("Tidak bisa membuka info aplikasi")
        }
    }

    private fun uninstallPkg(pkg: String) {
        try {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
        } catch (_: Exception) {
            toast("Tidak bisa membuka dialog copot pemasangan")
        }
    }

    private fun radialBackground() = object : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(canvas: Canvas) {
            val b = bounds
            canvas.drawColor(C_BG)
            paint.shader = RadialGradient(b.exactCenterX(), -b.height() * 0.2f, b.width() * 0.8f,
                intArrayOf(0xFF2A5D3E.toInt(), 0x002A5D3E), null, Shader.TileMode.CLAMP)
            canvas.drawRect(b, paint)
            paint.shader = null
        }
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
        override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
    }

    private fun glowDrawable() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(0x4039FF88, 0x0039FF88)).apply { cornerRadius = dp(10).toFloat() }

    private fun cardBackground(): Drawable {
        val base = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF18271D.toInt(), 0xFF101A14.toInt())).apply {
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), 0xFF2D4436.toInt())
        }
        val shimmer = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0x0039FF88, 0x0F39FF88, 0x0039FF88))
        return LayerDrawable(arrayOf(base, shimmer)).apply {
            setLayerHeight(1, dp(3))
            setLayerWidth(1, -1)
            setLayerGravity(1, Gravity.TOP)
        }
    }

    private fun section(t: String) = tv(t, 12f, C_CYAN, true).apply { setPadding(0, dp(18), 0, dp(6)) }

    private fun tv(t: String, sp: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = t
        textSize = sp
        setTextColor(color)
        typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun btn(t: String, click: () -> Unit) = Button(this).apply {
        text = t
        isAllCaps = false
        textSize = 11f
        setTextColor(C_BG)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        background = GradientDrawable().apply {
            setColor(C_GREEN)
            cornerRadius = dp(8).toFloat()
        }
        setOnClickListener { click() }
    }

    private fun toggleBtn(t: String, active: Boolean, click: () -> Unit) = Button(this).apply {
        text = t
        isAllCaps = false
        textSize = 11f
        setTextColor(if (active) C_BG else C_GREEN)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        background = GradientDrawable().apply {
            setColor(if (active) C_GREEN else C_CARD)
            cornerRadius = dp(8).toFloat()
        }
        setOnClickListener { click() }
    }

    private fun card(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = cardBackground()
        elevation = dp(3).toFloat()
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        build()
    }

    private fun bar(frac: Float, color: Int): View {
        val box = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(5)).apply { topMargin = dp(6); bottomMargin = dp(4) }
        }
        val f = maxOf(0.03f, minOf(1f, frac))
        box.addView(View(this).apply { setBackgroundColor(color) }, LinearLayout.LayoutParams(0, -1, f))
        box.addView(View(this), LinearLayout.LayoutParams(0, -1, 1f - f + 0.0001f))
        return box
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
