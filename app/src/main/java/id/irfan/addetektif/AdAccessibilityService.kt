package id.irfan.addetektif

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * - Jendela baru dari paket lain tanpa klik/sentuhan pengguna sebelumnya -> BG_LAUNCH
 * - Jendela sistem/melayang milik aplikasi lain -> OVERLAY (+ cuplikan teks iklan)
 * - Activity milik SDK iklan -> AD_SDK / BG_LAUNCH (+ nama SDK dan cuplikan teks iklan)
 * Teks layar HANYA diambil untuk jendela iklan/melayang (maks. 6 potongan pendek), tidak untuk aplikasi biasa.
 */
class AdAccessibilityService : AccessibilityService() {
    private var lastInteraction = 0L
    private var lastPkg = ""
    private var lastWin = 0L
    private val main = Handler(Looper.getMainLooper())

    companion object {
        @Volatile var alive = false
        @Volatile var lastBeat = 0L
    }

    private val tick = object : Runnable {
        override fun run() {
            lastBeat = System.currentTimeMillis()
            DnsManager.tickMinute(applicationContext)
            main.postDelayed(this, 60_000)
        }
    }

    override fun onServiceConnected() {
        alive = true
        lastBeat = System.currentTimeMillis()
        DnsManager.init(applicationContext)
        WatchdogJob.schedule(applicationContext)
        main.removeCallbacks(tick)
        main.postDelayed(tick, 60_000)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        alive = false
        main.removeCallbacks(tick)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        alive = false
        main.removeCallbacks(tick)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        e ?: return
        val now = System.currentTimeMillis()
        lastBeat = now
        when (e.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> lastInteraction = now
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> if (now - lastWin > 1500) {
                lastWin = now
                scanWindows()
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                onWindow(e.packageName?.toString() ?: "", e.className?.toString() ?: "", now)
        }
    }

    private fun onWindow(pkg: String, cls: String, now: Long) {
        if (pkg.isEmpty()) return
        if (pkg in Core.ignored(this)) {
            if (Core.isHome(this, pkg)) lastPkg = pkg
            return
        }
        val sdk = Core.sdkName(cls)
        val interacted = now - lastInteraction < 2500
        val changed = pkg != lastPkg
        lastPkg = pkg
        if (sdk == null) {
            // bukan SDK iklan -> hanya konteks untuk Log lengkap, tidak masuk daftar tersangka
            if (changed) Core.log(this, pkg, if (interacted) Core.FG else Core.BG, cls)
        } else {
            val src = Core.AD_SDK
            val pre = if (interacted) "" else "[tanpa dibuka] "
            // beri waktu layar iklan terbentuk sebelum membaca cuplikan teksnya
            main.postDelayed({
                val txt = snippet(try { rootInActiveWindow } catch (_: Exception) { null })
                Core.log(this, pkg, src, "[SDK: $sdk] $pre$cls" + if (txt.isNotEmpty()) " — teks: $txt" else "")
            }, 700)
        }
    }

    private fun scanWindows() {
        val ws = try { windows } catch (_: Exception) { return }
        for (w in ws) {
            if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            val r = try { w.root } catch (_: Exception) { null } ?: continue
            val p = r.packageName?.toString()
            val txt = if (!p.isNullOrEmpty() && p !in Core.ignored(this)) snippet(r) else ""
            @Suppress("DEPRECATION") r.recycle()
            if (!p.isNullOrEmpty()) Core.log(this, p, Core.OVERLAY, "jendela melayang" + if (txt.isNotEmpty()) " — teks: $txt" else " (bisa juga toast)")
        }
    }

    private fun snippet(root: AccessibilityNodeInfo?): String {
        root ?: return ""
        val out = LinkedHashSet<String>()
        val q = ArrayDeque<AccessibilityNodeInfo>()
        q.add(root)
        var seen = 0
        while (q.isNotEmpty() && seen < 80 && out.size < 6) {
            val n = q.removeFirst(); seen++
            if (!n.isPassword) {
                n.text?.toString()?.trim()?.takeIf { it.length in 2..80 }?.let { out.add(it) }
                n.contentDescription?.toString()?.trim()?.takeIf { it.length in 2..80 }?.let { out.add(it) }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
        }
        return out.joinToString(" | ").take(200)
    }
}
