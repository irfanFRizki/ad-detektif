package id.irfan.addetektif

import android.content.Context

/**
 * Profil "Mode mBanking" (fitur #5): sekali ketuk, pemantauan Aksesibilitas dimatikan
 * dan aplikasi bank yang terdeteksi di-highlight agar tidak ada jendela overlay/iklan
 * muncul di atas sesi perbankan. Tidak butuh izin baru — hanya memakai status layanan
 * yang sudah ada. Mode ini juga otomatis dianggap aktif saat layanan mati dan pengguna
 * mengetuk "Aktifkan mode mBanking".
 */
object BankProfile {
    // Kata kunci nama paket/label untuk menandai aplikasi keuangan (heuristik lokal, tanpa jaringan).
    private val keys = listOf(
        "mbank", "mobile banking", "brimo", "bri", "bni", "livin", "mandiri", "bcamobile", "bcaklik",
        "dana", "ovo", "gopay", "shopeepay", "linkaja", "jenius", "jago", "blu", "neobank", "sea_bank",
        "seabank", "atmbprs", "cyclers", "plus", "mybca", "netmobile", "btn", "bsi", "bank", "payment"
    )
    private val strong = listOf(
        "com.bri.livin", "id.dana", "com.fusionfinance.bima.siappembiayaan",
        "co.id.bankmandiri.newlivin", "com.mandiri.android.mobile", "com.bcamobile.bca",
        "com.bkmt.bri", "id.bmri.lnk", "com.neubank.android.mobile", "com.blibli.queued",
        "vn.com.vng.zalopay", "com.gopay", "com.gojek.gopay", "com.whiz.ovo", "money.transfersend.ovo",
        "com.linkaia.app", "com.linkamp.linkaja", "com.ptbank.btn", "com.bsi.mobile"
    )

    fun enabled(ctx: Context): Boolean =
        ctx.getSharedPreferences("mon", Context.MODE_PRIVATE).getBoolean("mbmode", false)

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences("mon", Context.MODE_PRIVATE).edit().putBoolean("mbmode", on).apply()
    }

    /** Matikan layanan Aksesibilitas + nyalakan mode mBanking. */
    fun activate(ctx: Context) {
        setEnabled(ctx, true)
        try { AdAccessibilityService.instance?.disableSelf() } catch (_: Exception) {}
    }

    /** Aplikasi non-sistem yang terindikasi bank/e-wallet (untuk banner peringatan). */
    @Suppress("DEPRECATION")
    fun detectBanks(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val out = ArrayList<Pair<String, String>>()
        for (pi in pm.getInstalledPackages(0)) {
            val pkg = pi.packageName
            if (pkg == ctx.packageName) continue
            val low = pkg.lowercase()
            val hit = strong.any { low == it || low.startsWith(it) } ||
                keys.any { k -> k.length > 4 && low.contains(k) }
            if (!hit) continue
            out.add(pkg to Core.label(ctx, pkg))
        }
        return out.sortedBy { it.second.lowercase() }.take(12)
    }
}
