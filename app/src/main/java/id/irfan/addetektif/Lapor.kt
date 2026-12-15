package id.irfan.addetektif

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class Bukti(val skor: Int, val alasan: String)
data class Kandidat(val pkg: String, val label: String, val skor: Int, val alasan: List<String>)
data class Laporan(val ts: Long, val kandidat: List<Kandidat>, val usageOk: Boolean)

/**
 * "Iklan muncul sekarang!" — satu ketukan saat iklan tampil. Membaca riwayat penggunaan 5 menit terakhir
 * (tanpa layanan latar belakang) lalu menunjuk tersangka dari bukti yang ada: activity SDK iklan, app tanpa ikon,
 * app berizin melayang yang aktif, dan SDK iklan terpasang dari hasil pindai SDK. Hasilnya indikator, bukan vonis.
 */
object Lapor {
    private const val WINDOW_MS = 5 * 60_000L
    private const val MAX_KEPT = 20
    private const val MAX_KANDIDAT = 5

    fun usageOn(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }

    internal fun recency(agoSec: Long): Int = when {
        agoSec <= 30 -> 20
        agoSec <= 120 -> 10
        else -> 0
    }

    /** Urutkan paket berdasarkan jumlah skor bukti; alasan terkuat di atas. */
    internal fun rank(bukti: Map<String, List<Bukti>>, top: Int = MAX_KANDIDAT): List<Pair<String, List<Bukti>>> =
        bukti.entries
            .sortedByDescending { it.value.sumOf { b -> b.skor } }
            .take(top)
            .map { it.key to it.value.sortedByDescending { b -> b.skor } }

    /** Blokir; panggil dari thread latar. */
    fun capture(ctx: Context): Laporan {
        val now = System.currentTimeMillis()
        if (!usageOn(ctx)) return save(ctx, Laporan(now, emptyList(), false))

        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val pm = ctx.packageManager
        val ign = Core.ignored(ctx)
        val sdkTerpasang = SdkScan.load(ctx).associateBy { it.pkg }
        val izinMelayang = try { Audit.run(ctx).filter { it.overlay }.map { it.pkg }.toSet() } catch (_: Exception) { emptySet() }

        // paket -> (jenis bukti -> bukti); kejadian yang lebih baru menimpa yang lama dari jenis yang sama
        val acc = LinkedHashMap<String, MutableMap<String, Bukti>>()
        fun add(pkg: String, jenis: String, skor: Int, alasan: String) {
            acc.getOrPut(pkg) { LinkedHashMap() }[jenis] = Bukti(skor, alasan)
        }

        val ev = usm.queryEvents(now - WINDOW_MS, now)
        val e = UsageEvents.Event()
        var lastFg: String? = null
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            if (e.eventType != UsageEvents.Event.MOVE_TO_FOREGROUND) continue
            val p = e.packageName ?: continue
            if (Core.isHome(ctx, p)) { lastFg = null; continue }
            if (p in ign) continue
            val cls = e.className ?: ""
            val ago = ((now - e.timeStamp) / 1000).coerceAtLeast(0)
            val bonus = recency(ago)
            val sdk = Core.sdkName(cls)
            when {
                sdk != null -> add(p, "sdk", 100 + bonus, "Activity iklan SDK $sdk tampil $ago dtk sebelum laporan")
                pm.getLaunchIntentForPackage(p) == null -> {
                    add(p, "hidden", 60 + bonus, "Tampil di layar tanpa ikon launcher ($ago dtk sebelum laporan)")
                    lastFg = p
                }
                else -> {
                    if (p in izinMelayang) add(p, "overlay", 35 + bonus, "Berizin melayang dan aktif $ago dtk sebelum laporan")
                    lastFg = p
                }
            }
        }
        lastFg?.let { add(it, "konteks", 15, "App terakhir yang dipakai sebelum laporan (konteks, bukan bukti)") }
        if (sdkTerpasang.isNotEmpty()) {
            acc.keys.forEach { p -> sdkTerpasang[p]?.let { add(p, "terpasang", 25, "Memuat SDK iklan: ${it.sdks.joinToString(", ")}") } }
        }

        val kandidat = rank(acc.mapValues { it.value.values.toList() }).map { (pkg, bukti) ->
            Kandidat(pkg, Core.label(ctx, pkg), bukti.sumOf { it.skor }, bukti.map { it.alasan })
        }
        return save(ctx, Laporan(now, kandidat, true))
    }

    fun ringkas(l: Laporan?): String {
        if (l == null) return "Gagal mencatat laporan iklan"
        val jam = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(l.ts))
        return when {
            !l.usageOk -> "Akses Penggunaan belum aktif — buka Ad Detektif untuk mengaktifkan"
            l.kandidat.isEmpty() -> "Dicatat $jam. Tidak ada kandidat dalam 5 menit terakhir"
            else -> "Dicatat $jam. Tersangka: ${l.kandidat.first().label} (skor ${l.kandidat.first().skor})"
        }
    }

    // ---------- penyimpanan (SharedPreferences, JSON) ----------
    private fun sp(ctx: Context) = ctx.getSharedPreferences("lapor", Context.MODE_PRIVATE)

    fun at(ctx: Context): Long = sp(ctx).getLong("at", 0L)

    private fun save(ctx: Context, l: Laporan): Laporan {
        val all = listOf(l) + load(ctx)
        val arr = JSONArray()
        all.take(MAX_KEPT).forEach { r ->
            arr.put(JSONObject().put("ts", r.ts).put("ok", r.usageOk).put("k", JSONArray().apply {
                r.kandidat.forEach { k ->
                    put(JSONObject().put("p", k.pkg).put("l", k.label).put("s", k.skor).put("a", JSONArray(k.alasan)))
                }
            }))
        }
        sp(ctx).edit().putString("data", arr.toString()).putLong("at", l.ts).apply()
        return l
    }

    fun load(ctx: Context): List<Laporan> = try {
        val arr = JSONArray(sp(ctx).getString("data", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val ks = o.getJSONArray("k")
            Laporan(o.getLong("ts"), (0 until ks.length()).map { j ->
                val k = ks.getJSONObject(j)
                val a = k.getJSONArray("a")
                Kandidat(k.getString("p"), k.getString("l"), k.getInt("s"), (0 until a.length()).map { a.getString(it) })
            }, o.optBoolean("ok", true))
        }
    } catch (_: Exception) { emptyList() }

    fun clear(ctx: Context) { sp(ctx).edit().clear().apply() }
}
