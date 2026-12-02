package id.irfan.addetektif

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Pemantauan real-time berbasis AccessibilityService:
 * - Jendela baru dari paket lain tanpa klik/sentuhan pengguna dalam 2.5 detik terakhir -> BG_LAUNCH
 * - Jendela sistem/melayang atau toast dari aplikasi lain -> OVERLAY (+ cuplikan teks)
 * - Activity milik SDK iklan -> AD_SDK (+ nama SDK dan cuplikan teks iklan)
 */
class AdAccessibilityService : AccessibilityService() {
    private var lastInteraction = 0L
    private var lastPkg = ""
    private var lastWin = 0L
    private val main = Handler(Looper.getMainLooper())

    companion object {
        @Volatile var alive = false
        @Volatile var lastBeat = 0L
        @Volatile var deadline = 0L
        @Volatile var instance: AdAccessibilityService? = null

        fun durMin(ctx: Context): Int = ctx.getSharedPreferences("mon", Context.MODE_PRIVATE).getInt("dur", 30)
        fun setDurMin(ctx: Context, m: Int) { ctx.getSharedPreferences("mon", Context.MODE_PRIVATE).edit().putInt("dur", m).apply() }
    }

    // Pantau sementara: layanan mematikan dirinya sendiri agar HP tidak panas dan aplikasi bank bisa dibuka lagi.
    private val stopper = Runnable { try { disableSelf() } catch (_: Exception) {} }

    private val tick = object : Runnable {
        override fun run() {
            lastBeat = System.currentTimeMillis()
            main.postDelayed(this, 60_000)
        }
    }

    override fun onServiceConnected() {
        alive = true
        instance = this
        lastBeat = System.currentTimeMillis()
        val d = durMin(this) * 60_000L
        deadline = lastBeat + d
        main.removeCallbacks(stopper)
        main.postDelayed(stopper, d)
        main.removeCallbacks(tick)
        main.postDelayed(tick, 60_000)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        alive = false
        instance = null
        deadline = 0L
        main.removeCallbacks(tick)
        main.removeCallbacks(stopper)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        alive = false
        instance = null
        deadline = 0L
        main.removeCallbacks(tick)
        main.removeCallbacks(stopper)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        e ?: return
        val now = System.currentTimeMillis()
        if (deadline > 0L && now >= deadline) { try { disableSelf() } catch (_: Exception) {}; return }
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
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> onToastOrWindow(e)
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
            if (changed) Core.log(this, pkg, if (interacted) Core.FG else Core.BG, cls)
        } else {
            val pre = if (interacted) "" else "[tanpa dibuka] "
            main.postDelayed({
                val txt = snippet(try { rootInActiveWindow } catch (_: Exception) { null })
                Core.log(
                    this,
                    pkg,
                    Core.AD_SDK,
                    "[SDK: $sdk] $pre$cls" + if (txt.isNotEmpty()) " — teks: $txt" else ""
                )
            }, 700)
        }
    }

    private fun onToastOrWindow(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: ""
        if (pkg.isEmpty() || pkg in Core.ignored(this)) return
        val cls = e.className?.toString() ?: ""
        if (e.parcelableData != null && !cls.contains("Toast", ignoreCase = true)) return
        val txt = e.text
            .mapNotNull { it?.toString()?.trim() }
            .filter { it.length in 2..80 }
            .take(4)
            .joinToString(" | ")
            .take(200)
        Core.log(this, pkg, Core.OVERLAY, "toast" + if (txt.isNotEmpty()) " — teks: $txt" else "")
    }

    private fun scanWindows() {
        val ws = try { windows } catch (_: Exception) { return }
        for (w in ws) {
            if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            val r = try { w.root } catch (_: Exception) { null } ?: continue
            val p = r.packageName?.toString()
            val txt = if (!p.isNullOrEmpty() && p !in Core.ignored(this)) snippet(r) else ""
            @Suppress("DEPRECATION") r.recycle()
            if (!p.isNullOrEmpty()) {
                Core.log(
                    this,
                    p,
                    Core.OVERLAY,
                    "jendela melayang" + if (txt.isNotEmpty()) " — teks: $txt" else " (bisa juga toast)"
                )
            }
        }
    }

    private fun snippet(root: AccessibilityNodeInfo?): String {
        root ?: return ""
        val out = LinkedHashSet<String>()
        val q = ArrayDeque<AccessibilityNodeInfo>()
        q.add(root)
        var seen = 0
        while (q.isNotEmpty() && seen < 80 && out.size < 6) {
            val n = q.removeFirst()
            seen++
            if (!n.isPassword) {
                n.text?.toString()?.trim()?.takeIf { it.length in 2..80 }?.let { out.add(it) }
                n.contentDescription?.toString()?.trim()?.takeIf { it.length in 2..80 }?.let { out.add(it) }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
        }
        return out.joinToString(" | ").take(200)
    }
}
