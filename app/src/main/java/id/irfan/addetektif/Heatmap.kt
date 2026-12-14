package id.irfan.addetektif

import android.content.Context
import java.util.Calendar

/**
 * Heatmap waktu iklan (fitur #6): mengelompokkan kejadian AD_SDK per jam (0-23)
 * dari log tersimpan, lalu merendernya sebagai bar "sparkline" teks monospace.
 * Tanpa izin baru — murni membaca AdDb yang sudah ada.
 */
object Heatmap {
    private const val BLOCKS = "▁▂▃▄▅▆▇█"

    /** Jumlah kejadian AD_SDK per jam selama [days] hari terakhir. */
    fun hourlyCounts(ctx: Context, days: Int): IntArray {
        val out = IntArray(24)
        val cutoff = System.currentTimeMillis() - days.toLong() * 86_400_000L
        for (e in AdDb.get(ctx).recent(3000, Core.AD_SDK)) {
            if (e.ts < cutoff) continue
            val c = Calendar.getInstance().apply { timeInMillis = e.ts }
            out[c.get(Calendar.HOUR_OF_DAY)]++
        }
        return out
    }

    data class Peak(val hour: Int, val count: Int)

    /** Render baris heatmap + ringkasan jam puncak. Return null jika belum ada data. */
    fun render(ctx: Context, days: Int): Pair<String, List<Peak>>? {
        val counts = hourlyCounts(ctx, days)
        val max = counts.maxOrNull() ?: 0
        if (max == 0) return null
        val bars = StringBuilder()
        for (c in counts) {
            val idx = if (c == 0) 0 else ((c.toDouble() / max) * (BLOCKS.length - 1)).toInt().coerceIn(0, BLOCKS.length - 1)
            bars.append(BLOCKS[idx])
        }
        val peaks = counts.mapIndexed { h, c -> Peak(h, c) }
            .filter { it.count > 0 }
            .sortedByDescending { it.count }
            .take(3)
        return bars.toString() to peaks
    }
}
