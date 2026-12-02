package id.irfan.addetektif

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

data class AuditApp(val pkg: String, val label: String, val overlay: Boolean, val hidden: Boolean)

object Audit {
    private const val OVERLAY_PERM = "android.permission.SYSTEM_ALERT_WINDOW"

    /** Aplikasi non-sistem yang boleh melayang di atas aplikasi lain dan/atau tanpa ikon launcher. */
    @Suppress("DEPRECATION")
    fun run(ctx: Context): List<AuditApp> {
        val pm = ctx.packageManager
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val ign = Core.ignored(ctx)
        val out = ArrayList<AuditApp>()
        for (pi in pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)) {
            val ai = pi.applicationInfo ?: continue
            val sys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (sys || pi.packageName in ign) continue
            var overlay = false
            if (pi.requestedPermissions?.contains(OVERLAY_PERM) == true) {
                val mode = try {
                    ops.checkOpNoThrow("android:system_alert_window", ai.uid, pi.packageName)
                } catch (_: Exception) {
                    -1
                }
                overlay = mode == AppOpsManager.MODE_ALLOWED ||
                    (mode == AppOpsManager.MODE_DEFAULT && pm.checkPermission(OVERLAY_PERM, pi.packageName) == PackageManager.PERMISSION_GRANTED)
            }
            val hidden = pm.getLaunchIntentForPackage(pi.packageName) == null
            if (overlay || hidden) out.add(AuditApp(pi.packageName, Core.label(ctx, pi.packageName), overlay, hidden))
        }
        return out
    }

    /**
     * Pindai riwayat penggunaan 72 jam (butuh Akses Penggunaan; Android biasanya menyimpan beberapa hari saja):
     * - activity milik SDK iklan yang pernah tampil -> AD_SDK, lengkap dengan konteks "saat memakai <app>" / "tanpa app dibuka"
     * - aplikasi tanpa ikon launcher yang pernah tampil -> USAGE_HIDDEN
     * Tidak butuh layanan latar belakang, jadi aman untuk mBanking.
     */
    @Suppress("DEPRECATION")
    fun scanUsage(ctx: Context): Int {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val ev = usm.queryEvents(end - 72L * 3600_000L, end)
        val e = UsageEvents.Event()
        val ign = Core.ignored(ctx)
        val pm = ctx.packageManager
        val db = AdDb.get(ctx)
        var n = 0
        var prevPkg = ""
        var prevTs = 0L
        var screenTs = 0L
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            val t = e.eventType
            if (t == 15 || t == 18) {            // layar menyala / kunci dibuka
                screenTs = e.timeStamp
                prevPkg = ""
                continue
            }
            if (t != UsageEvents.Event.MOVE_TO_FOREGROUND) continue
            val p = e.packageName ?: continue
            val cls = e.className ?: ""
            val sdk = Core.sdkName(cls)
            if (sdk != null && p !in ign) {
                val where = when {
                    prevPkg.isEmpty() ->
                        if (screenTs > 0 && e.timeStamp - screenTs < 20_000) "tepat setelah layar menyala/dibuka kunci (tanpa membuka app)"
                        else "dari layar utama (tanpa app dibuka)"
                    prevPkg == p -> "di dalam aplikasi itu sendiri"
                    else -> "saat memakai ${Core.label(ctx, prevPkg)} (${(e.timeStamp - prevTs) / 1000} dtk sebelumnya)"
                }
                if (db.add(e.timeStamp, p, Core.label(ctx, p), Core.AD_SDK, "[SDK: $sdk] $cls — $where", 0)) n++
                continue                           // iklan tidak mengubah "app yang sedang dipakai"
            }
            if (Core.isHome(ctx, p)) { prevPkg = ""; prevTs = e.timeStamp; continue }
            if (p in ign) continue
            prevPkg = p; prevTs = e.timeStamp
            if (pm.getLaunchIntentForPackage(p) == null) {
                if (db.add(e.timeStamp, p, Core.label(ctx, p), Core.HIDDEN, cls, 0)) n++
            }
        }
        return n
    }
}
