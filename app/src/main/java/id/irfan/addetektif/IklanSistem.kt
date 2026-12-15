package id.irfan.addetektif

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build

data class KomponenSistem(
    val pkg: String, val label: String, val peran: String, val langkah: String,
    val terpasangAktif: Boolean, val tampil72j: Int, val inti: Boolean,
    val terakhir: Long = 0L, val sejakTanda: Int? = null
)

/**
 * Iklan sistem Xiaomi (MIUI/HyperOS): bukan dari aplikasi pihak ketiga, jadi tidak muncul di tab SDK.
 * Memeriksa komponen bawaan yang dikenal sebagai sumber iklan/rekomendasi, berapa kali tampil di layar
 * dalam 72 jam (Akses Penggunaan), dan menunjukkan langkah mematikannya. Jalur menu bisa beda per versi/wilayah.
 */
object IklanSistem {
    internal data class Def(val pkg: String, val peran: String, val langkah: String, val inti: Boolean = false)

    private const val LANGKAH_MSA =
        "Pengaturan → Sidik jari, data wajah & kunci layar (atau Kata sandi & keamanan) → Otorisasi & pencabutan → matikan \"msa\" → Cabut. " +
            "Perlu internet; jika gagal, ulangi beberapa kali lalu mulai ulang HP. Pengaturan → Aplikasi → msa → Notifikasi juga bisa dimatikan."
    private const val LANGKAH_UMUM =
        "Buka app → menu ⋮ atau profil → Pengaturan (lanjutan) → matikan \"Tampilkan iklan\" dan rekomendasi personal. Nama menu bisa berbeda."

    internal val katalog = listOf(
        Def("com.miui.msa.global", "MSA (MIUI System Ads) — layanan iklan sistem, sumber utama iklan di app bawaan", LANGKAH_MSA, true),
        Def("com.miui.systemAdSolution", "MSA versi ROM China — layanan iklan sistem", LANGKAH_MSA, true),
        Def("com.miui.analytics", "Analytics Xiaomi — pengumpul data penggunaan untuk personalisasi iklan",
            "Pengaturan → Kata sandi & keamanan (atau Sidik jari, data wajah & kunci layar) → Privasi → Layanan iklan → matikan rekomendasi iklan personal. Ini hanya mengurangi personalisasi, bukan jumlah iklan."),
        Def("com.miui.securitycenter", "Keamanan — menampilkan rekomendasi/iklan di app dan menu Pembersih",
            "Keamanan → ikon gir → matikan \"Tampilkan rekomendasi\"; buka menu Pembersih dan matikan juga di sana."),
        Def("com.android.thememanager", "Tema — iklan dan rekomendasi konten",
            "Tema → akun (kanan bawah) → ikon gir → matikan \"Tampilkan iklan\" dan rekomendasi personal."),
        Def("com.miui.player", "Musik — iklan dan rekomendasi",
            "Musik → profil → Pengaturan → matikan notifikasi permanen; di Pengaturan lanjutan matikan \"Tampilkan iklan\" dan rekomendasi personal."),
        Def("com.mi.globalbrowser", "Mi Browser — iklan dan layanan personal",
            "Browser → profil → Pengaturan → Privasi & keamanan → matikan \"Layanan personal\"; di Lanjutan matikan \"Tampilkan iklan\"."),
        Def("com.miui.videoplayer", "Mi Video — iklan dan rekomendasi online", LANGKAH_UMUM),
        Def("com.android.providers.downloads.ui", "Unduhan — rekomendasi/iklan", LANGKAH_UMUM),
        Def("com.mi.android.globalminusscreen", "App Vault — saran app dan iklan",
            "App Vault → menu → Kelola layanan → matikan saran app dan iklan."),
        Def("com.miui.android.fashiongallery", "Glance/Wallpaper carousel — konten dan iklan di layar kunci",
            "Pengaturan → Layar kunci → Glance untuk Mi → Kebijakan privasi → matikan \"Rekomendasi untuk Anda\"."),
        Def("com.xiaomi.mipicks", "GetApps — promosi app lewat notifikasi",
            "Pengaturan → Aplikasi → GetApps → Notifikasi → matikan notifikasi promosi.")
    )

    private fun sp(ctx: Context) = ctx.getSharedPreferences("iklansistem", Context.MODE_PRIVATE)

    /** Waktu pengguna menandai "sudah kumatikan"; 0 jika belum. Hitungan "sejak ditandai" dimulai dari sini. */
    fun tanda(ctx: Context): Long = sp(ctx).getLong("tanda", 0L)
    fun tandai(ctx: Context) { sp(ctx).edit().putLong("tanda", System.currentTimeMillis()).apply() }
    fun hapusTanda(ctx: Context) { sp(ctx).edit().remove("tanda").apply() }

    fun terpasang(ctx: Context, pkg: String): Boolean = try { ctx.packageManager.getApplicationInfo(pkg, 0); true } catch (_: Exception) { false }

    /** Tampilkan fitur ini hanya di HP Xiaomi/Redmi/POCO atau jika ada komponennya. */
    fun relevan(ctx: Context): Boolean =
        Build.MANUFACTURER.equals("xiaomi", true) || Build.BRAND.lowercase() in setOf("xiaomi", "redmi", "poco") ||
            katalog.any { terpasang(ctx, it.pkg) }

    /** Komponen inti dulu, lalu yang paling sering tampil, lalu nama. */
    internal fun urut(l: List<KomponenSistem>): List<KomponenSistem> =
        l.sortedWith(compareByDescending<KomponenSistem> { it.inti }.thenByDescending { it.tampil72j }.thenBy { it.label.lowercase() })

    /** Blokir; panggil dari thread latar. */
    fun periksa(ctx: Context): List<KomponenSistem> {
        val counts = HashMap<String, Int>()
        val sejak = HashMap<String, Int>()
        val last = HashMap<String, Long>()
        val tanda = tanda(ctx)
        if (Lapor.usageOn(ctx)) {
            try {
                val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                val end = System.currentTimeMillis()
                val ev = usm.queryEvents(end - 72L * 3600_000L, end)
                val e = UsageEvents.Event()
                val dikenal = katalog.map { it.pkg }.toSet()
                while (ev.hasNextEvent()) {
                    ev.getNextEvent(e)
                    if (e.eventType != UsageEvents.Event.MOVE_TO_FOREGROUND) continue
                    val p = e.packageName ?: continue
                    if (p !in dikenal) continue
                    counts[p] = (counts[p] ?: 0) + 1
                    last[p] = e.timeStamp
                    if (tanda > 0 && e.timeStamp >= tanda) sejak[p] = (sejak[p] ?: 0) + 1
                }
            } catch (_: Exception) {}
        }
        val pm = ctx.packageManager
        return urut(katalog.mapNotNull { d ->
            val ai = try { pm.getApplicationInfo(d.pkg, 0) } catch (_: Exception) { return@mapNotNull null }
            KomponenSistem(d.pkg, Core.label(ctx, d.pkg), d.peran, d.langkah, ai.enabled, counts[d.pkg] ?: 0, d.inti,
                last[d.pkg] ?: 0L, if (tanda > 0) (sejak[d.pkg] ?: 0) else null)
        })
    }
}
