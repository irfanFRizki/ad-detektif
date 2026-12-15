package id.irfan.addetektif

import android.content.Context
import android.content.pm.PackageManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class QueryEntry(
    val time: Long, val host: String, val ruleDomain: String, val type: String, val client: String, val reason: String,
    val rules: String, val serviceName: String, val upstream: String, val status: String, val elapsedMs: Double
)

internal object QueryLogDomains {
    private val adGuardRule = Regex("\\|\\|([a-z0-9_-]+(?:\\.[a-z0-9_-]+)+)\\^")
    private val hostsRule = Regex("(?im)^\\s*(?:0\\.0\\.0\\.0|127\\.0\\.0\\.1)\\s+([a-z0-9_-]+(?:\\.[a-z0-9_-]+)+)(?:\\s|$)")

    fun questionHost(question: Any?, fallback: Any? = null): String {
        fun value(source: Any?, vararg names: String): String? {
            val pairs = when (source) {
                is JSONObject -> source.keys().asSequence().map { it to source.opt(it) }
                is Map<*, *> -> source.entries.asSequence().map { it.key.toString() to it.value }
                else -> return null
            }
            return pairs.firstOrNull { (key, _) -> names.any { key.equals(it, true) } }?.second?.toString()
        }
        fun clean(host: String?): String = host?.trim()?.trimEnd('.')?.takeUnless { it.isBlank() || it == "null" }.orEmpty()
        val questionHost = when (question) {
            is String -> clean(question)
            else -> clean(value(question, "host")).ifBlank { clean(value(question, "name")) }
        }
        return questionHost.ifBlank { clean(value(fallback, "host", "domain", "name")) }
    }

    fun ruleDomain(rules: String): String = rules.split("; ").firstNotNullOfOrNull { rule ->
        if (rule.contains("@@")) null
        else (adGuardRule.find(rule)?.groupValues?.get(1) ?: hostsRule.find(rule)?.groupValues?.get(1))
    }.orEmpty()
}

internal object ClientMatch {
    private val ipv4 = Regex("^[0-9]{1,3}(\\.[0-9]{1,3}){3}$")
    private val ipv6 = Regex("^[0-9a-fA-F:.]*:[0-9a-fA-F:.]*$")

    /** Kunci byte dari IP literal (IPv4/IPv6, boleh dengan port, kurung, atau zona); null jika bukan IP. */
    fun key(raw: String): List<Byte>? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        s = if (s.startsWith("[")) s.substring(1).substringBefore(']')
        else if (s.count { it == ':' } == 1) s.substringBefore(':')
        else s
        s = s.substringBefore('%')
        if (!ipv4.matches(s) && !ipv6.matches(s)) return null
        return try { InetAddress.getByName(s).address.toList() } catch (_: Exception) { null }
    }

    fun matches(client: String, locals: Set<List<Byte>>): Boolean = key(client)?.let { it in locals } ?: false

    /** Semua alamat IP milik HP (IPv4 dan IPv6 termasuk alamat privacy extension). */
    fun localAddresses(): Set<List<Byte>> = try {
        java.net.NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterNot { it.isLoopbackAddress }
            .map { it.address.toList() }.toSet()
    } catch (_: Exception) { emptySet() }
}

internal object QueryLogWindow {
    fun contains(time: Long, start: Long, end: Long): Boolean = time in (start - 5000)..(end + 5000)
    fun overlaps(start: Long, end: Long, oldest: Long, newest: Long): Boolean = oldest <= end && newest >= start
}

internal object AdGuard {
    private const val PREFS = "openwrt_secure"
    private const val KEY = "ad-detektif-openwrt"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    private fun crypt(input: ByteArray, encrypt: Boolean, iv: ByteArray? = null): Pair<ByteArray, ByteArray?> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        if (encrypt) cipher.init(Cipher.ENCRYPT_MODE, secretKey()) else cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, requireNotNull(iv)))
        val bytes = cipher.doFinal(input)
        return if (encrypt) bytes to cipher.iv else bytes to null
    }

    internal fun put(context: Context, name: String, value: String) {
        val (bytes, iv) = crypt(value.toByteArray(), true)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(name, android.util.Base64.encodeToString(requireNotNull(iv) + bytes, android.util.Base64.NO_WRAP)).apply()
    }

    internal fun forget(context: Context, vararg names: String) {
        val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        names.forEach { e.remove(it) }
        e.apply()
    }

    internal fun get(context: Context, name: String): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(name, null)?.let {
        val raw = android.util.Base64.decode(it, android.util.Base64.NO_WRAP)
        crypt(raw.copyOfRange(12, raw.size), false, raw.copyOfRange(0, 12)).first.toString(Charsets.UTF_8)
    }

    fun save(context: Context, baseUrl: String, username: String, password: String) {
        val normalized = normalizeBaseUrl(baseUrl)
        val parsed = URL(normalized)
        require(parsed.protocol in listOf("http", "https") && parsed.host.isNotBlank() && parsed.userInfo == null && parsed.path in listOf("", "/") && parsed.query == null && parsed.ref == null) { "URL harus berupa origin HTTP/HTTPS tanpa kredensial" }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        put(context, "base", normalized); put(context, "user", username); put(context, "pass", password)
        prefs.edit().remove("cookie").apply()
    }

    internal fun normalizeBaseUrl(input: String): String {
        val value = input.trim()
        require(value.isNotEmpty()) { "Masukkan IP atau host router" }
        require(!value.contains("://") && !value.contains('/') && !value.contains('?') && !value.contains('#') && !value.contains('@')) {
            "Masukkan IP/host saja, tanpa skema atau path"
        }
        val parsed = URL("http://$value")
        require(parsed.host.isNotBlank() && parsed.userInfo == null && parsed.path in listOf("", "/") && parsed.query == null && parsed.ref == null) {
            "IP atau host tidak valid"
        }
        return "http://${parsed.authority}"
    }

    internal fun isBlockedReason(reason: String): Boolean = reason.startsWith("Filtered", true) || reason.contains("block", true)

    fun setConnected(context: Context, connected: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("connected", connected).apply()
    }

    fun isConnected(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("connected", false)

    fun saved(context: Context, key: String) = get(context, key)

    fun installedApps(context: Context): List<Pair<String, String>> = context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        .map { it.packageName to context.packageManager.getApplicationLabel(it).toString() }.sortedBy { it.second.lowercase() }

    fun filterApps(apps: List<Pair<String, String>>, query: String): List<Pair<String, String>> {
        val term = query.trim().lowercase()
        return if (term.isEmpty()) apps else apps.filter { (pkg, name) ->
            name.lowercase().contains(term) || pkg.lowercase().contains(term)
        }
    }

    fun localIp(): String? = try {
        DatagramSocket().use { socket -> socket.connect(InetAddress.getByName("192.0.2.1"), 9); socket.localAddress.hostAddress?.takeUnless { it == "0.0.0.0" } }
    } catch (_: Exception) { null }

    fun query(context: Context, limit: Int, search: String): List<QueryEntry> {
        val base = requireNotNull(get(context, "base")) { "Atur koneksi OpenWrt terlebih dahulu" }
        require(URL(base).protocol in listOf("http", "https")) { "URL tidak aman" }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var cookie = get(context, "cookie")
        fun request(path: String, method: String = "GET", body: String? = null): HttpURLConnection {
            val target = URL(base + path)
            require(target.host.equals(URL(base).host, true) && target.protocol == URL(base).protocol) { "Redirect URL tidak diizinkan" }
            val c = target.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 8000; c.readTimeout = 10000; c.requestMethod = method
            if (!cookie.isNullOrBlank()) c.setRequestProperty("Cookie", cookie)
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded"); c.outputStream.use { it.write(body.toByteArray()) } }
            return c
        }
        fun verifiedStatus(): Boolean {
            val status = request("/cgi-bin/luci/admin/services/remotbot/status")
            return try {
                if (status.responseCode != 200) false else {
                    val body = status.inputStream.bufferedReader().use { it.readText() }
                    body.trimStart().startsWith("{")
                }
            } finally { status.disconnect() }
        }
        var ok = verifiedStatus()
        if (!ok) {
            val login = request("/cgi-bin/luci/", "POST", "luci_username=${enc(get(context, "user") ?: "")}&luci_password=${enc(get(context, "pass") ?: "")}")
            val cookies = login.headerFields.entries
                .filter { it.key?.equals("Set-Cookie", ignoreCase = true) == true }
                .flatMap { it.value.orEmpty() }
                .map { it.substringBefore(';').trim() }
                .filter { it.contains('=') && it.substringBefore('=').isNotBlank() }
            val loginOk = try { login.responseCode in 200..399 } finally { login.disconnect() }
            require(loginOk && cookies.isNotEmpty()) { "Login LuCI gagal" }
            cookie = cookies.joinToString("; "); put(context, "cookie", cookie)
            ok = verifiedStatus()
            require(ok) { "Verifikasi RemotWRT gagal" }
        }
        val path = "/cgi-bin/luci/admin/services/remotbot/adguard_querylog?limit=$limit&search=${enc(search)}"
        val queryRequest = request(path)
        val response = try { require(queryRequest.responseCode == 200) { "Query Log HTTP ${queryRequest.responseCode}" }; queryRequest.inputStream.bufferedReader().use { it.readText() } } finally { queryRequest.disconnect() }
        val json = JSONObject(response)
        require(json.optBoolean("ok")) { "Query Log menolak permintaan" }
        val entries = json.optJSONArray("entries") ?: org.json.JSONArray()
        return (0 until entries.length()).mapNotNull { i ->
            val item = entries.optJSONObject(i) ?: return@mapNotNull null
            val question = item.opt("question")
            val rules = item.optJSONArray("rules")?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    val rule = array.optJSONObject(index) ?: return@mapNotNull null
                    listOf(rule.optString("text"), rule.optString("filter", rule.optString("filter_id")))
                        .filter { it.isNotBlank() && it != "null" }.distinct().joinToString(" · ")
                        .ifBlank { rule.toString() }
                }.joinToString("; ")
            }.orEmpty()
            val ruleText = rules
            QueryEntry(
                time = parseTime(item.opt("time")),
                host = QueryLogDomains.questionHost(question, item),
                ruleDomain = if (isBlockedReason(item.optString("reason"))) QueryLogDomains.ruleDomain(ruleText) else "",
                type = (question as? JSONObject)?.let { q -> q.keys().asSequence().firstOrNull { it.equals("type", true) }?.let(q::optString) }.orEmpty(),
                client = item.optString("client"),
                reason = item.optString("reason"),
                rules = rules,
                serviceName = item.optString("service_name"),
                upstream = item.optString("upstream"),
                status = item.optString("status"),
                elapsedMs = item.optString("elapsedMs").toDoubleOrNull() ?: 0.0
            )
        }
    }

    private fun parseTime(v: Any?): Long {
        val text = v?.toString().orEmpty()
        val numeric = text.toLongOrNull()
        if (numeric != null) return if (numeric < 10_000_000_000L) numeric * 1000 else numeric
        return try { Instant.parse(text).toEpochMilli() } catch (_: DateTimeParseException) {
            try { OffsetDateTime.parse(text).toInstant().toEpochMilli() } catch (_: DateTimeParseException) { 0L }
        }
    }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /**
     * Blokir domain satu ketukan lewat API AdGuard Home (bukan LuCI): login sesi ->
     * POST /control/add_url. Dipanggil hanya ketika pengguna menekan tombol blokir di
     * laporan Query Log. Return null jika berhasil, atau pesan error yang bisa ditampilkan.
     */
    fun blockDomain(context: Context, domain: String): String? {
        val base = get(context, "base") ?: return "Atur koneksi OpenWrt terlebih dahulu"
        val clean = domain.trim().removePrefix("||").removeSuffix("^").lowercase(Locale.ROOT)
        if (!Regex("^[a-z0-9_-]+(\\.[a-z0-9_-]+)+$").matches(clean)) return "Domain tidak valid: $domain"
        return try {
            val user = get(context, "user").orEmpty()
            val pass = get(context, "pass").orEmpty()
            // 1) Login ke AdGuard Home untuk mendapatkan cookie sesi sendiri.
            val login = URL("$base/login").openConnection() as HttpURLConnection
            login.requestMethod = "POST"
            login.instanceFollowRedirects = false
            login.connectTimeout = 8000; login.readTimeout = 10000
            login.doOutput = true
            login.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            login.outputStream.use { it.write("name=${enc(user)}&password=${enc(pass)}".toByteArray()) }
            val loginOk = login.responseCode in 200..399
            val cookies = login.headerFields.entries
                .filter { it.key?.equals("Set-Cookie", ignoreCase = true) == true }
                .flatMap { it.value.orEmpty() }
                .map { it.substringBefore(';').trim() }
                .filter { it.contains('=') }
                .joinToString("; ")
            login.disconnect()
            if (!loginOk || cookies.isBlank()) return "Login AdGuard Home gagal — gunakan tombol \"Buka AdGuard\" dan blokir manual"
            // 2) Tambahkan rule pemblokiran.
            val post = URL("$base/control/add_url").openConnection() as HttpURLConnection
            post.requestMethod = "POST"
            post.connectTimeout = 8000; post.readTimeout = 10000
            post.doOutput = true
            post.setRequestProperty("Content-Type", "application/json")
            post.setRequestProperty("Cookie", cookies)
            post.outputStream.use {
                it.write("""{"url":"https://adguard.local/ad-detektif-$clean.txt","data":["||$clean^"]}""".toByteArray())
            }
            val code = post.responseCode
            post.disconnect()
            if (code in 200..299) null else "AdGuard menolak (HTTP $code) — coba blokir manual"
        } catch (e: Exception) {
            "Gagal menghubungi AdGuard: ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
