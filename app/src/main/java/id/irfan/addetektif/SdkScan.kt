package id.irfan.addetektif

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

data class SdkApp(val pkg: String, val label: String, val sdks: List<String>)

/** Pindai statis: baca komponen manifest tiap aplikasi (tanpa menjalankannya) dan cocokkan dengan SDK iklan. */
object SdkScan {
    private val meta = mapOf(
        "com.google.android.gms.ads.APPLICATION_ID" to "Google AdMob",
        "applovin.sdk.key" to "AppLovin"
    )

    @Suppress("DEPRECATION")
    fun run(ctx: Context): List<SdkApp> {
        val pm = ctx.packageManager
        val ign = Core.ignored(ctx)
        val out = ArrayList<SdkApp>()
        for (ai in pm.getInstalledApplications(PackageManager.GET_META_DATA)) {
            val sys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (sys || ai.packageName in ign) continue
            val found = LinkedHashSet<String>()
            try {
                val pi = pm.getPackageInfo(ai.packageName,
                    PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS)
                pi.activities?.forEach { Core.sdkName(it.name)?.let { n -> found.add(n) } }
                pi.services?.forEach { Core.sdkName(it.name)?.let { n -> found.add(n) } }
                pi.receivers?.forEach { Core.sdkName(it.name)?.let { n -> found.add(n) } }
                pi.providers?.forEach { Core.sdkName(it.name)?.let { n -> found.add(n) } }
            } catch (_: Exception) {}
            ai.metaData?.keySet()?.forEach { k -> meta[k]?.let { found.add(it) } }
            if (found.size > 1) found.remove("SDK iklan (umum)")
            if (found.isNotEmpty()) out.add(SdkApp(ai.packageName, Core.label(ctx, ai.packageName), found.toList()))
        }
        out.sortWith(compareByDescending<SdkApp> { it.sdks.size }.thenBy { it.label.lowercase() })
        save(ctx, out)
        return out
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("sdkscan", Context.MODE_PRIVATE)

    private fun save(ctx: Context, l: List<SdkApp>) {
        val s = l.joinToString("\n") { "${it.pkg}\u0001${it.label}\u0001${it.sdks.joinToString(",")}" }
        sp(ctx).edit().putString("data", s).putLong("at", System.currentTimeMillis()).apply()
    }

    fun load(ctx: Context): List<SdkApp> {
        val s = sp(ctx).getString("data", "") ?: ""
        if (s.isEmpty()) return emptyList()
        return s.split("\n").mapNotNull {
            val f = it.split("\u0001")
            if (f.size == 3) SdkApp(f[0], f[1], f[2].split(",")) else null
        }
    }

    fun at(ctx: Context): Long = sp(ctx).getLong("at", 0L)
}
