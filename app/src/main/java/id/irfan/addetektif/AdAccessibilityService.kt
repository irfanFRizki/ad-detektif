package id.irfan.addetektif

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Mencatat NAMA PAKET saja. Isi layar tidak dibaca.
 * - Jendela baru dari paket lain tanpa klik/sentuhan pengguna sebelumnya -> BG_LAUNCH
 * - Jendela bertipe sistem/melayang milik aplikasi lain -> OVERLAY
 * - Activity milik SDK iklan -> AD_SDK
 */
class AdAccessibilityService : AccessibilityService() {
    private var lastInteraction = 0L
    private var lastPkg = ""
    private var lastWin = 0L

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        e ?: return
        val now = System.currentTimeMillis()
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
        val sdk = Core.sdkKeys.any { cls.contains(it, ignoreCase = true) }
        val interacted = now - lastInteraction < 2500
        if (pkg != lastPkg) {
            lastPkg = pkg
            if (interacted) {
                Core.log(this, pkg, if (sdk) Core.AD_SDK else Core.FG, cls)
            } else {
                Core.log(this, pkg, Core.BG, (if (sdk) "[SDK iklan] " else "") + cls)
            }
        } else if (sdk) {
            Core.log(this, pkg, if (interacted) Core.AD_SDK else Core.BG, "[SDK iklan] $cls")
        }
    }

    private fun scanWindows() {
        val ws = try { windows } catch (_: Exception) { return }
        for (w in ws) {
            if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            val r = try { w.root } catch (_: Exception) { null } ?: continue
            val p = r.packageName?.toString()
            @Suppress("DEPRECATION") r.recycle()
            if (!p.isNullOrEmpty()) Core.log(this, p, Core.OVERLAY, "jendela sistem/melayang (bisa juga toast)")
        }
    }
}
