package id.irfan.addetektif

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/** Pemeriksa berkala (15 menit): jika Aksesibilitas aktif di pengaturan tapi layanan tidak berjalan -> beri tahu. */
class WatchdogJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Handler(Looper.getMainLooper()).postDelayed({
            if (enabledInSettings(this) && !AdAccessibilityService.alive) {
                Notifier.info(this, "Pemantauan iklan tidak berjalan",
                    "Layanan Aksesibilitas dimatikan sistem. Buka Ad Detektif → Status untuk memperbaiki.")
            }
            jobFinished(p, false)
        }, 5000)
        return true
    }

    override fun onStopJob(p: JobParameters?) = false

    companion object {
        fun enabledInSettings(ctx: Context): Boolean {
            val s = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return s.split(':').any { it.startsWith("${ctx.packageName}/") }
        }

        fun schedule(ctx: Context) {
            try {
                val js = ctx.getSystemService(JobScheduler::class.java)
                if (js.getPendingJob(1) != null) return
                js.schedule(JobInfo.Builder(1, ComponentName(ctx, WatchdogJob::class.java))
                    .setPeriodic(15 * 60 * 1000L).setPersisted(true).build())
            } catch (_: Exception) {}
        }
    }
}
