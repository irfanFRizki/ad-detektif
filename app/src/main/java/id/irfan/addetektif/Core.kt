package id.irfan.addetektif

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.inputmethod.InputMethodManager

object Core {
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

    @Suppress("DEPRECATION")
    fun ignored(ctx: Context): Set<String> {
        val pm = ctx.packageManager
        val s = HashSet<String>()
        try {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            pm.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY)
                .forEach { s.add(it.activityInfo.packageName) }
        } catch (_: Exception) {}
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
        return s
    }

    fun label(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) {
        pkg
    }
}
