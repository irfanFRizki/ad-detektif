package id.irfan.addetektif

import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

/** Ubin Quick Settings "Iklan muncul!": tarik panel, ketuk, selesai — tanpa membuka app. */
class LaporTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE; label = "Iklan muncul!"; updateTile() }
    }

    override fun onClick() {
        val ctx = applicationContext
        val main = Handler(Looper.getMainLooper())
        Thread {
            val laporan = try { Lapor.capture(ctx) } catch (_: Exception) { null }
            main.post { Toast.makeText(ctx, Lapor.ringkas(laporan), Toast.LENGTH_LONG).show() }
        }.start()
    }
}
