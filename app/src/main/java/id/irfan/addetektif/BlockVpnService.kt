package id.irfan.addetektif

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.FileInputStream

object Blocker {
    private const val P = "blk"
    fun get(ctx: Context): Set<String> =
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getStringSet("s", emptySet())!!.toSet()
    fun set(ctx: Context, s: Set<String>) {
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putStringSet("s", HashSet(s)).apply()
    }
}

/**
 * VPN lokal "lubang hitam": hanya aplikasi yang dipilih yang diarahkan ke sini,
 * paketnya dibuang -> aplikasi itu tanpa internet (iklan online tidak muncul), aplikasi lain normal.
 */
class BlockVpnService : VpnService() {
    private var pfd: ParcelFileDescriptor? = null
    private var t: Thread? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { rebuild(); return START_STICKY }

    private fun rebuild() {
        close()
        val apps = Blocker.get(this)
        if (apps.isEmpty()) { stopSelf(); return }
        val b = Builder().setSession("Ad Detektif")
            .addAddress("10.255.0.2", 32).addRoute("0.0.0.0", 0)
            .addAddress("fd00:ad::2", 128).addRoute("::", 0)
        var n = 0
        for (p in apps) try { b.addAllowedApplication(p); n++ } catch (_: Exception) {}
        if (n == 0) { stopSelf(); return }
        val fd = b.establish() ?: return
        pfd = fd
        t = Thread {
            try {
                val ins = FileInputStream(fd.fileDescriptor)
                val buf = ByteArray(32767)
                while (ins.read(buf) >= 0) { /* buang */ }
            } catch (_: Exception) {}
        }.also { it.start() }
    }

    private fun close() {
        try { pfd?.close() } catch (_: Exception) {}
        pfd = null
        t?.interrupt(); t = null
    }

    override fun onRevoke() { close(); super.onRevoke() }
    override fun onDestroy() { close(); super.onDestroy() }
}
