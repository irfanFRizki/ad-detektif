package id.irfan.addetektif

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

/**
 * Deteksi aplikasi kloning / sideload (fitur #8): heuristik lokal berbasis
 * installer asal, paket dengan nama mirip, dan flag debuggable. Tidak butuh izin baru
 * (QUERY_ALL_PACKAGES sudah dipakai untuk audit). Hasil hanya indikasi — bukan bukti.
 */
object CloneScan {
    data class Flag(val pkg: String, val label: String, val reason: String)

    @Suppress("DEPRECATION")
    fun run(ctx: Context): List<Flag> {
        val pm = ctx.packageManager
        val ign = Core.ignored(ctx)
        val pkgs = ArrayList<Pair<String, ApplicationInfo>>()
        for (ai in pm.getInstalledApplications(0)) {
            val sys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (sys || ai.packageName in ign) continue
            pkgs.add(ai.packageName to ai)
        }
        val out = ArrayList<Flag>()
        val byBase = HashMap<String, MutableList<String>>()
        for ((pkg, ai) in pkgs) {
            // 1) Sideload: dipasang dari file APK / pengelola file, bukan toko aplikasi resmi.
            val installer = try { pm.getInstallerPackageName(pkg) ?: installerSource(pm, pkg) } catch (_: Exception) { null }
            if (installer == null || installer.contains("FileManager", true) ||
                installer.contains("filemanager", true) || installer == "com.android.shell" ||
                installer.contains("sideloader", true) || installer.contains("unknown", true)
            ) {
                out.add(Flag(pkg, Core.label(ctx, pkg), "dipasang langsung (sideload)${installer?.let { "; sumber: $it" } ?: ""}"))
                continue
            }
            // 2) Aplikasi debuggable dari "toko" = kemungkinan build hasil modifikasi/kloning.
            if ((ai.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                out.add(Flag(pkg, Core.label(ctx, pkg), "debuggable — mungkin hasil modifikasi/repack"))
                continue
            }
            // 3) Kemiripan nama: kelompokkan berdasarkan segmen terakhir yang mirip.
            val base = pkg.substringAfterLast('.').lowercase().replace(Regex("[^a-z0-9]"), "")
            if (base.length >= 4) byBase.getOrPut(base) { ArrayList() }.add(pkg)
        }
        // 4) Dua paket non-sistem dengan "nama inti" sama -> kandidat klon (mis. app vs app.clone).
        for ((base, list) in byBase) {
            if (list.size < 2) continue
            for (p in list) {
                if (out.none { it.pkg == p }) {
                    out.add(Flag(p, Core.label(ctx, p), "nama mirip dengan ${list.filter { it != p }.joinToString()} (kemungkinan klon)"))
                }
            }
        }
        return out.sortedBy { it.label.lowercase() }
    }

    private fun installerSource(pm: PackageManager, pkg: String): String? = try {
        pm.getInstallSourceInfo(pkg).installingPackageName
    } catch (_: Exception) {
        null
    }
}
