package id.irfan.addetektif

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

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
    }

    private val h = Handler(Looper.getMainLooper())
    private lateinit var scanBtn: Button
    private lateinit var scanPanel: LinearLayout
    private lateinit var radar: RadarView
    private lateinit var scanStatus: TextView
    private lateinit var resultsBox: LinearLayout
    private var scanning = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = C_BG
        window.navigationBarColor = C_BG

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(40))
        }

        root.addView(tv("Ad Detektif", 22f, C_GREEN, true))
        root.addView(
            tv("Pindai aplikasi ber-SDK iklan sekali pakai", 12f, C_DIM, false)
                .apply { setPadding(0, dp(2), 0, dp(16)) }
        )

        scanBtn = btn("Pindai sekarang", C_GREEN, C_BG) { startScan() }
        root.addView(scanBtn, LinearLayout.LayoutParams(-1, -2))

        radar = RadarView(this)
        scanStatus = tv("", 12f, C_GREEN, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), 0)
        }
        scanPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(20), dp(16), dp(16))
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(C_CARD)
                cornerRadius = dp(10).toFloat()
            }
        }
        scanPanel.addView(radar, LinearLayout.LayoutParams(dp(170), dp(170)))
        scanPanel.addView(scanStatus, LinearLayout.LayoutParams(-1, -2))
        root.addView(scanPanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        resultsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(16), 0, 0)
        }
        root.addView(resultsBox, LinearLayout.LayoutParams(-1, -2))

        val sv = ScrollView(this).apply {
            setBackgroundColor(C_BG)
            addView(root, LinearLayout.LayoutParams(-1, -2))
        }
        setContentView(sv)
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun startScan() {
        if (scanning) return
        scanning = true
        scanBtn.isEnabled = false
        scanBtn.alpha = 0.5f
        resultsBox.removeAllViews()
        scanPanel.visibility = View.VISIBLE
        scanStatus.setTextColor(C_GREEN)
        val steps = listOf(
            "Membaca daftar aplikasi terpasang…",
            "Memeriksa komponen iklan di manifest…",
            "Mencocokkan dengan daftar SDK…"
        )
        scanStatus.text = steps[0]
        radar.start()
        steps.drop(1).forEachIndexed { i, t ->
            h.postDelayed({ if (scanning) scanStatus.text = t }, 900L * (i + 1))
        }

        val t0 = System.currentTimeMillis()
        Thread {
            val res = try {
                SdkScan.run(this)
            } catch (_: Exception) {
                null
            }
            val wait = 2500L - (System.currentTimeMillis() - t0)
            if (wait > 0) try { Thread.sleep(wait) } catch (_: InterruptedException) {}
            runOnUiThread { finishScan(res) }
        }.start()
    }

    private fun finishScan(res: List<SdkApp>?) {
        scanning = false
        scanBtn.isEnabled = true
        scanBtn.alpha = 1f
        val count = res?.size ?: 0
        radar.stop(count)
        when {
            res == null -> {
                scanStatus.setTextColor(C_RED)
                scanStatus.text = "Gagal memindai aplikasi terpasang"
            }
            res.isEmpty() -> {
                scanStatus.setTextColor(C_GREEN)
                scanStatus.text = "✓ Tidak ada aplikasi dengan SDK iklan dikenal"
            }
            else -> {
                scanStatus.setTextColor(C_AMBER)
                scanStatus.text = "Selesai — ${res.size} aplikasi memuat SDK iklan"
            }
        }
        if (res != null) renderResults(res)
    }

    private fun renderResults(list: List<SdkApp>) {
        resultsBox.removeAllViews()
        if (list.isNotEmpty()) {
            resultsBox.addView(
                tv(
                    "HASIL (${list.size}) — ketuk: info app · tahan: copot",
                    11f,
                    C_CYAN,
                    true
                ).apply { setPadding(0, 0, 0, dp(8)) }
            )
            for (x in list) {
                resultsBox.addView(card {
                    addView(tv(x.label, 14f, C_TEXT, true))
                    addView(tv(x.pkg, 10f, C_DIM, false))
                    addView(tv("SDK: ${x.sdks.joinToString(", ")}", 11f, C_CYAN, false))
                    setOnClickListener { openAppInfo(x.pkg) }
                    setOnLongClickListener {
                        uninstallPkg(x.pkg)
                        true
                    }
                })
            }
        }
        val selfBtn = btn("Hapus aplikasi ini", C_RED, C_BG) { uninstallPkg(packageName) }
        resultsBox.addView(selfBtn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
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

    private fun tv(t: String, sp: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = t
        textSize = sp
        setTextColor(color)
        typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun btn(t: String, bg: Int, fg: Int, click: () -> Unit) = Button(this).apply {
        text = t
        isAllCaps = false
        textSize = 12f
        setTextColor(fg)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        background = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(8).toFloat()
        }
        setOnClickListener { click() }
    }

    private fun card(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = GradientDrawable().apply {
            setColor(C_CARD)
            cornerRadius = dp(10).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        build()
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
