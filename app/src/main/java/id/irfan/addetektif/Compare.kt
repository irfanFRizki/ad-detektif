package id.irfan.addetektif

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Bandingkan antar-scan (fitur #2): setiap kali scan riwayat atau pindai SDK selesai,
 * snapshot ringkasan disimpan. Snapshot lama vs baru menghasilkan daftar naik/turun:
 * jumlah kemunculan iklan SDK, total kejadian per paket, dan aplikasi ber-SDK iklan.
 */
object Compare {
    private const val MAX = 10

    data class Snap(
        val at: Long,
        val adCount: Map<String, Int>,   // pkg -> jumlah kejadian AD_SDK
        val evCount: Map<String, Int>,   // pkg -> jumlah semua kejadian tercatat
        val sdkPkgs: Set<String>         // pkg yang manifest-nya memuat SDK iklan
    )

    private fun sp(ctx: Context) = ctx.getSharedPreferences("compare", Context.MODE_PRIVATE)

    fun save(ctx: Context) {
        try {
            val db = AdDb.get(ctx)
            val ad = HashMap<String, Int>()
            val ev = HashMap<String, Int>()
            for (s in db.summary()) {
                ev[s.pkg] = (ev[s.pkg] ?: 0) + s.n
                if (s.src == Core.AD_SDK) ad[s.pkg] = (ad[s.pkg] ?: 0) + s.n
            }
            val o = JSONObject()
                .put("at", System.currentTimeMillis())
                .put("ad", JSONObject(ad as Map<*, *>))
                .put("ev", JSONObject(ev as Map<*, *>))
                .put("sdk", JSONArray(SdkScan.load(ctx).map { it.pkg }))
            val arr = JSONArray(loadJson(ctx).toString() + o.toString())
            while (arr.length() > MAX) arr.remove(0)
            sp(ctx).edit().putString("snaps", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun loadJson(ctx: Context): JSONArray =
        try { JSONArray(sp(ctx).getString("snaps", "[]")) } catch (_: Exception) { JSONArray() }

    fun count(ctx: Context): Int = loadJson(ctx).length()

    private fun parse(o: JSONObject): Snap {
        fun ints(n: String): Map<String, Int> {
            val out = HashMap<String, Int>()
            val j = o.optJSONObject(n) ?: return out
            val k = j.keys()
            while (k.hasNext()) { val key = k.next(); out[key] = j.optInt(key, 0) }
            return out
        }
        val sdk = LinkedHashSet<String>()
        o.optJSONArray("sdk")?.let { a -> for (i in 0 until a.length()) sdk.add(a.optString(i)) }
        return Snap(o.optLong("at"), ints("ad"), ints("ev"), sdk)
    }

    /** Dua snapshot terakhir (lama, baru), atau null jika belum ada. */
    fun lastTwo(ctx: Context): Pair<Snap, Snap>? {
        val arr = loadJson(ctx)
        if (arr.length() < 2) return null
        return try {
            parse(arr.getJSONObject(arr.length() - 2)) to parse(arr.getJSONObject(arr.length() - 1))
        } catch (_: Exception) {
            null
        }
    }

    fun clear(ctx: Context) { sp(ctx).edit().remove("snaps").apply() }

    data class DiffRow(val pkg: String, val label: String, val before: Int, val after: Int)

    /** Perubahan jumlah iklan SDK per paket antara dua snapshot (hanya yang berubah). */
    fun adDiff(old: Snap, now: Snap): List<DiffRow> {
        val pkgs = old.adCount.keys + now.adCount.keys
        return pkgs.mapNotNull { p ->
            val b = old.adCount[p] ?: 0
            val a = now.adCount[p] ?: 0
            if (a == b) null else DiffRow(p, "", b, a)
        }.sortedWith(compareByDescending<DiffRow> { it.after - it.before }.thenByDescending { it.after })
    }

    /** Aplikasi yang baru terdeteksi / hilang dari hasil pindai SDK statis. */
    fun sdkAdded(old: Snap, now: Snap): Set<String> = now.sdkPkgs - old.sdkPkgs
    fun sdkRemoved(old: Snap, now: Snap): Set<String> = old.sdkPkgs - now.sdkPkgs
}
