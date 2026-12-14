package id.irfan.addetektif

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Klien Hermes (endpoint kompatibel OpenAI di router). Yang dikirim hanya metadata hasil pindai Waspada
 * (nama, package, tingkat, skor, alasan) — bukan isi SMS, notifikasi, atau data pribadi lain.
 * API key disimpan terenkripsi (Keystore) dan diinput pengguna; tidak ada key di dalam APK.
 */
internal object Hermes {
    const val DEFAULT_BASE = "http://192.168.7.1:20128/v1"
    private const val MAX_APPS = 25

    fun baseUrl(ctx: Context): String = AdGuard.get(ctx, "hermes_base")?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE
    fun apiKey(ctx: Context): String = AdGuard.get(ctx, "hermes_key").orEmpty()
    fun isConfigured(ctx: Context): Boolean = apiKey(ctx).isNotBlank()

    fun save(ctx: Context, base: String, key: String) {
        val normalized = normalizeBase(base)
        require(key.isNotBlank()) { "API key kosong" }
        AdGuard.put(ctx, "hermes_base", normalized)
        AdGuard.put(ctx, "hermes_key", key.trim())
    }

    internal fun normalizeBase(input: String): String {
        var s = input.trim().ifBlank { DEFAULT_BASE }
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
        s = s.trimEnd('/').removeSuffix("/chat/completions")
        val u = URL(s)
        require(u.host.isNotBlank() && u.userInfo == null) { "URL Hermes tidak valid" }
        if (u.path.isEmpty()) s += "/v1"
        return s
    }

    internal fun buildPrompt(apps: List<SinyalApp>, now: Long): String = buildString {
        appendLine("Kamu asisten keamanan Android. Berikut hasil pindai lokal aplikasi yang diberi tanda waspada.")
        appendLine("Skor hanya indikator, bukan bukti. Untuk setiap aplikasi beri: keputusan (HAPUS / TINJAU / AMAN), alasan singkat 1 kalimat.")
        appendLine("Tutup dengan ringkasan 2 kalimat. Jawab dalam bahasa Indonesia, ringkas, tanpa basa-basi.")
        appendLine()
        apps.take(MAX_APPS).forEachIndexed { i, a ->
            val (score, reasons) = Waspada.skor(a, now)
            appendLine("${i + 1}. ${a.label} (${a.pkg}) | ${Waspada.tingkat(a, now)} | skor $score | pemasang: ${a.installer ?: "tidak diketahui"}")
            reasons.forEach { appendLine("   - $it") }
        }
    }

    internal fun buildContextPrompt(context: String, data: String): String = buildString {
        appendLine("Kamu asisten keamanan Android. Analisis data berikut dari tab $context di Ad Detektif.")
        appendLine("Data adalah indikator lokal, bukan bukti. Jangan menyimpulkan hal yang tidak didukung data.")
        appendLine("Berikan temuan, risiko/keterbatasan, dan langkah pemeriksaan berikutnya secara ringkas.")
        appendLine("Jawab dalam bahasa Indonesia, ringkas, tanpa basa-basi.")
        appendLine()
        append(data.take(12_000))
    }

    internal fun parseReply(body: String): String {
        val choices = JSONObject(body).optJSONArray("choices") ?: JSONArray()
        return choices.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty().trim()
    }

    /** Blokir; panggil dari thread latar. Melempar Exception berpesan Indonesia jika gagal. */
    fun analisis(ctx: Context, apps: List<SinyalApp>, now: Long): String =
        analisisPrompt(ctx, buildPrompt(apps, now))

    fun analisisContext(ctx: Context, context: String, data: String): String {
        require(data.isNotBlank()) { "Data dari tab $context kosong" }
        return analisisPrompt(ctx, buildContextPrompt(context, data))
    }

    private fun analisisPrompt(ctx: Context, prompt: String): String {
        val key = apiKey(ctx)
        if (key.isBlank()) throw IllegalStateException("API key Hermes belum diisi")
        val base = baseUrl(ctx)
        val model = pilihModel(base, key)
        val payload = JSONObject()
            .put("model", model)
            .put("temperature", 0.2)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
        val c = URL("$base/chat/completions").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000; c.readTimeout = 120000; c.requestMethod = "POST"; c.doOutput = true
            c.setRequestProperty("Authorization", "Bearer $key")
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(payload.toString().toByteArray()) }
            val code = c.responseCode
            if (code == 401 || code == 403) throw IllegalStateException("API key ditolak Hermes ($code)")
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Hermes membalas HTTP $code")
            return parseReply(text).ifBlank { throw IllegalStateException("Balasan Hermes kosong") }
        } catch (e: java.net.SocketTimeoutException) {
            throw IllegalStateException("Hermes tidak merespons (timeout)")
        } catch (e: java.net.ConnectException) {
            throw IllegalStateException("Tidak bisa terhubung ke Hermes — pastikan HP satu WiFi dengan router")
        } finally { c.disconnect() }
    }

    private fun pilihModel(base: String, key: String): String = try {
        val c = URL("$base/models").openConnection() as HttpURLConnection
        c.connectTimeout = 5000; c.readTimeout = 8000
        c.setRequestProperty("Authorization", "Bearer $key")
        try {
            val data = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optJSONArray("data")
            data?.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() } ?: "default"
        } finally { c.disconnect() }
    } catch (_: Exception) { "default" }
}
