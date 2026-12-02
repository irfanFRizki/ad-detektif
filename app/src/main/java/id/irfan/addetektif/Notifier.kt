package id.irfan.addetektif

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

object Notifier {
    private const val CH_AD = "ad_caught"
    private const val CH_INFO = "info"
    private val lastAt = HashMap<String, Long>()

    private fun p(ctx: Context) = ctx.getSharedPreferences("notif", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = p(ctx).getBoolean("ad", true)
    fun setEnabled(ctx: Context, v: Boolean) { p(ctx).edit().putBoolean("ad", v).apply() }
    fun granted(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun nm(ctx: Context): NotificationManager {
        val m = ctx.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel(CH_AD, "Iklan terdeteksi", NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, null); enableVibration(false)
        })
        m.createNotificationChannel(NotificationChannel(CH_INFO, "Info pemantauan", NotificationManager.IMPORTANCE_LOW))
        return m
    }

    private fun open(ctx: Context, tab: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).putExtra("tab", tab)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(ctx, tab, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    @Synchronized
    fun adCaught(ctx: Context, pkg: String, label: String, sdk: String?, protectedNow: Boolean) {
        if (!enabled(ctx) || !granted(ctx)) return
        val now = System.currentTimeMillis()
        if (now - (lastAt[pkg] ?: 0L) < 60_000) return
        lastAt[pkg] = now
        try {
            val text = (if (sdk != null) "SDK: $sdk" else "SDK iklan") + if (protectedNow) " · lolos DNS" else ""
            val n = Notification.Builder(ctx, CH_AD)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Iklan terdeteksi: $label")
                .setContentText(text)
                .setContentIntent(open(ctx, 1))
                .setAutoCancel(true)
                .build()
            nm(ctx).notify(pkg.hashCode(), n)
        } catch (_: Exception) {}
    }

    fun info(ctx: Context, title: String, text: String) {
        if (!granted(ctx)) return
        try {
            val n = Notification.Builder(ctx, CH_INFO)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title).setContentText(text)
                .setContentIntent(open(ctx, 0))
                .setAutoCancel(true)
                .build()
            nm(ctx).notify(9001, n)
        } catch (_: Exception) {}
    }
}
