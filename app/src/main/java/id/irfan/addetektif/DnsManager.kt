package id.irfan.addetektif

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/**
 * Pengalih DNS pribadi otomatis (butuh WRITE_SECURE_SETTINGS via ADB).
 * - AdGuard (mode "hostname") dipakai di data seluler dan WiFi biasa.
 * - Jika WiFi gagal tervalidasi saat AdGuard aktif (router memblokir DNS-over-TLS) -> pindah ke "opportunistic"
 *   (Otomatis) dan ingat WiFi itu (berdasar alamat DNS router) agar berikutnya langsung dialihkan tanpa putus.
 * - Saat pindah ke jaringan lain -> kembali ke AdGuard.
 * Juga mencatat menit pemantauan dengan/tanpa proteksi untuk indikator efektivitas.
 */
object DnsManager {
    const val HOST = "dns.adguard.com"
    private val main = Handler(Looper.getMainLooper())
    private var started = false
    private var curNet: Network? = null
    private var curCaps: NetworkCapabilities? = null
    private var curKey = ""
    private var pending: Runnable? = null

    private fun p(ctx: Context) = ctx.getSharedPreferences("dns", Context.MODE_PRIVATE)
    fun auto(ctx: Context) = p(ctx).getBoolean("auto", true)
    fun setAuto(ctx: Context, v: Boolean) { p(ctx).edit().putBoolean("auto", v).apply() }
    fun badKeys(ctx: Context): Set<String> = p(ctx).getStringSet("bad", emptySet())!!.toSet()
    fun clearBad(ctx: Context) { p(ctx).edit().remove("bad").apply() }
    private fun addBad(ctx: Context, k: String) { p(ctx).edit().putStringSet("bad", HashSet(badKeys(ctx) + k)).apply() }
    fun fell(ctx: Context) = p(ctx).getBoolean("fell", false)
    private fun setFell(ctx: Context, v: Boolean) { p(ctx).edit().putBoolean("fell", v).apply() }

    fun mode(ctx: Context): String = Settings.Global.getString(ctx.contentResolver, "private_dns_mode") ?: ""
    fun spec(ctx: Context): String = Settings.Global.getString(ctx.contentResolver, "private_dns_specifier") ?: ""
    fun adguardOn(ctx: Context) = mode(ctx) == "hostname" && spec(ctx).contains("adguard", ignoreCase = true)
    /** Ada proteksi iklan DNS: AdGuard aktif, atau sedang di WiFi yang routernya sudah memblokir iklan. */
    fun protectedNow(ctx: Context) = adguardOn(ctx) || (fell(ctx) && mode(ctx) == "opportunistic")

    private fun put(ctx: Context, mode: String, host: String?): Boolean = try {
        if (host != null) Settings.Global.putString(ctx.contentResolver, "private_dns_specifier", host)
        Settings.Global.putString(ctx.contentResolver, "private_dns_mode", mode)
    } catch (_: SecurityException) { false }

    fun applyHost(ctx: Context): Boolean { val ok = put(ctx, "hostname", HOST); if (ok) setFell(ctx, false); return ok }
    private fun applyOpportunistic(ctx: Context): Boolean = put(ctx, "opportunistic", null)

    @Synchronized
    fun init(ctx: Context) {
        if (started) return
        val app = ctx.applicationContext
        try {
            val cm = app.getSystemService(ConnectivityManager::class.java)
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { main.post { curNet = network; curCaps = null; curKey = "" } }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    main.post { curNet = network; curCaps = caps; evaluate(app) }
                }
                override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) {
                    main.post { curKey = lp.dnsServers.firstOrNull()?.hostAddress ?: ""; evaluate(app) }
                }
                override fun onLost(network: Network) {
                    main.post { if (curNet == network) { curNet = null; curCaps = null; curKey = ""; cancelPending() } }
                }
            })
            started = true
        } catch (_: Exception) {}
    }

    private fun cancelPending() { pending?.let { main.removeCallbacks(it) }; pending = null }

    private fun evaluate(ctx: Context) {
        if (!auto(ctx)) return
        val caps = curCaps ?: return
        if (fell(ctx) && mode(ctx) != "opportunistic") setFell(ctx, false)   // pengguna mengubah manual
        if (!adguardOn(ctx) && !fell(ctx)) return                              // pengguna tidak memakai AdGuard
        val wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val bad = wifi && curKey.isNotEmpty() && curKey in badKeys(ctx)
        val m = mode(ctx)

        if (bad) {
            cancelPending()
            if (m == "hostname" && applyOpportunistic(ctx)) setFell(ctx, true)
            return
        }
        if (m == "hostname" && wifi && !validated) {
            if (pending == null) {
                val net = curNet
                val r = Runnable {
                    pending = null
                    val c = curCaps
                    if (curNet == net && c != null && !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) && mode(ctx) == "hostname") {
                        if (curKey.isNotEmpty()) addBad(ctx, curKey)
                        if (applyOpportunistic(ctx)) {
                            setFell(ctx, true)
                            Notifier.info(ctx, "DNS dialihkan ke mode Otomatis", "WiFi ini memblokir DNS AdGuard (kemungkinan routernya sudah memblokir iklan).")
                        }
                    }
                }
                pending = r
                main.postDelayed(r, 10_000)
            }
            return
        }
        if (validated) cancelPending()
        if (m == "opportunistic" && fell(ctx)) applyHost(ctx)   // jaringan lain -> kembali ke AdGuard
    }

    // ---- pemantauan menit (untuk indikator efektivitas) ----
    fun tickMinute(ctx: Context) {
        val sp = p(ctx)
        val e = sp.edit()
        if (!sp.contains("start")) e.putLong("start", System.currentTimeMillis())
        val k = if (protectedNow(ctx)) "min_on" else "min_off"
        e.putInt(k, sp.getInt(k, 0) + 1).apply()
    }
    fun trackStart(ctx: Context): Long = p(ctx).getLong("start", 0L)
    /** [menit tanpa proteksi, menit dengan proteksi] */
    fun minutes(ctx: Context): IntArray = intArrayOf(p(ctx).getInt("min_off", 0), p(ctx).getInt("min_on", 0))
}
