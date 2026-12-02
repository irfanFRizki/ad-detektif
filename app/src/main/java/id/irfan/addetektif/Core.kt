package id.irfan.addetektif

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.inputmethod.InputMethodManager

object Core {
    const val BG = "BG_LAUNCH"        // app muncul di depan tanpa interaksi pengguna
    const val OVERLAY = "OVERLAY"     // jendela melayang/toast di atas aplikasi lain
    const val AD_SDK = "AD_SDK"       // activity milik SDK iklan tampil
    const val HIDDEN = "USAGE_HIDDEN" // tampil di layar tapi tanpa ikon launcher
    const val NOTIF = "NOTIF"         // notifikasi (konstanta kompatibilitas)
    const val FG = "FG"               // pembukaan normal (konteks saja)

    // Skor tersangka HANYA dari iklan SDK yang terbukti (nama SDK dikenali); kejadian lain hanya masuk Log lengkap.
    val weight = mapOf(AD_SDK to 5)
    val dedupeMs = mapOf(
        BG to 15_000L,
        OVERLAY to 30_000L,
        HIDDEN to 0L,
        AD_SDK to 15_000L,
        NOTIF to 5_000L,
        FG to 5_000L
    )

    // Kunci paket (tidak peka huruf besar/kecil). "com.unity3d" polos SENGAJA tidak dipakai: itu runtime game Unity, bukan iklan.
    private val sdks = listOf(
        "com.google.android.gms.ads" to "Google AdMob",
        "com.facebook.ads" to "Meta Audience Network",
        "com.unity3d.ads" to "Unity Ads",
        "com.unity3d.services.ads" to "Unity Ads",
        "com.applovin" to "AppLovin",
        "com.vungle" to "Vungle/Liftoff",
        "com.ironsource" to "ironSource",
        "com.bytedance.sdk.openadsdk" to "Pangle (TikTok)",
        "com.pangle" to "Pangle (TikTok)",
        "com.mbridge" to "Mintegral",
        "com.mintegral" to "Mintegral",
        "com.startapp" to "StartApp",
        "com.inmobi" to "InMobi",
        "com.chartboost" to "Chartboost",
        "net.pubnative" to "PubNative",
        "com.adcolony" to "AdColony",
        "com.mopub" to "MoPub",
        "com.fyber" to "Fyber",
        "com.smaato" to "Smaato"
    )

    // Nama umum: peka huruf besar/kecil agar "DownloadActivity" dkk tidak ikut cocok.
    private val generic = listOf("AdActivity", "InterstitialActivity")

    /** Nama SDK iklan dari nama kelas/komponen, atau null jika bukan SDK iklan. */
    fun sdkName(cls: String): String? {
        sdks.firstOrNull { cls.contains(it.first, ignoreCase = true) }?.let { return it.second }
        if (generic.any { cls.contains(it) }) return "SDK iklan (umum)"
        return null
    }

    fun sdkFromDetail(detail: String): String? =
        Regex("^\\[SDK: (.+?)\\]").find(detail)?.groupValues?.get(1)

    private var ignoredAt = 0L
    private var ignoredSet: Set<String> = emptySet()
    private var homeSet: Set<String> = emptySet()
    private val last = HashMap<String, Long>()

    @Synchronized
    private fun reload(ctx: Context) {
        val now = System.currentTimeMillis()
        if (now - ignoredAt < 60_000 && ignoredSet.isNotEmpty()) return
        val pm = ctx.packageManager
        val home = HashSet<String>()
        try {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY)
                .forEach { home.add(it.activityInfo.packageName) }
        } catch (_: Exception) {}
        val s = HashSet<String>(home)
        s.addAll(
            listOf(
                "android",
                "com.android.systemui",
                "com.android.settings",
                "com.google.android.permissioncontroller",
                "com.android.permissioncontroller",
                ctx.packageName
            )
        )
        try {
            val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.enabledInputMethodList.forEach { s.add(it.packageName) }
        } catch (_: Exception) {}
        homeSet = home
        ignoredSet = s
        ignoredAt = now
    }

    fun ignored(ctx: Context): Set<String> {
        reload(ctx)
        return ignoredSet
    }

    fun isHome(ctx: Context, pkg: String): Boolean {
        reload(ctx)
        return pkg in homeSet
    }

    fun label(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        @Suppress("DEPRECATION")
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) {
        pkg
    }

    @Synchronized
    fun log(ctx: Context, pkg: String, src: String, detail: String) {
        if (pkg.isEmpty() || pkg in ignored(ctx)) return
        val now = System.currentTimeMillis()
        val key = "$pkg|$src"
        val win = dedupeMs[src] ?: 5_000L
        if (now - (last[key] ?: 0L) < win) return
        last[key] = now
        val lbl = label(ctx, pkg)
        AdDb.get(ctx).add(now, pkg, lbl, src, detail, 0)
    }
}
