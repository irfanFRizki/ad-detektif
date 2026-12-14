package id.irfan.addetektif

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Telephony
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

/** Sinyal lokal untuk membantu pemeriksaan; skor bukan bukti perilaku berbahaya. */
data class SinyalApp(
    val pkg: String,
    val label: String,
    val sistem: Boolean,
    val installer: String?,
    val installedAt: Long,
    val izinSmsBaca: Boolean,
    val izinSmsKirim: Boolean,
    val aksesibilitasAktif: Boolean,
    val notifListenerAktif: Boolean,
    val adminAktif: Boolean,
    val tanpaIkon: Boolean,
    val izinMelayang: Boolean,
    val mintaPasangApp: Boolean,
    val cocokDaftarBahaya: Boolean
)

object Waspada {
    private val officialStores = setOf(
        "com.android.vending", "com.xiaomi.mipicks", "com.xiaomi.market",
        "com.sec.android.app.samsungapps", "com.huawei.appmarket", "com.heytap.market",
        "com.vivo.appstore", "com.amazon.venezia", "org.fdroid.fdroid", "org.fdroid.basic"
    )
    private val lureWords = listOf("paket", "resi", "kurir", "tilang", "undangan", "foto")
    private const val DAY = 24L * 60 * 60 * 1000

    /** Berkas hanya memuat package yang diverifikasi manual beserta sumbernya; baris komentar diabaikan. */
    internal fun bacaDaftarBahaya(lines: Sequence<String>): Set<String> = lines
        .map { it.substringBefore('#').trim() }
        .filter { it.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) }
        .toSet()

    private val safePackagePrefixes = listOf("android", "com.android.", "com.google.")
    private fun isPaketInti(pkg: String): Boolean = safePackagePrefixes.any { pkg == it || pkg.startsWith(it) }
    private fun ditandatanganiPlatform(pm: PackageManager, pkg: String): Boolean = try {
        pm.checkSignatures("android", pkg) == PackageManager.SIGNATURE_MATCH
    } catch (_: Exception) { false }

    fun skor(s: SinyalApp, sekarang: Long): Pair<Int, List<String>> {
        var score = 0
        val reasons = mutableListOf<String>()
        fun add(condition: Boolean, points: Int, reason: String) {
            if (condition) { score += points; reasons += reason }
        }
        val sideload = s.installer !in officialStores
        add(sideload, 2, "Dipasang dari luar toko resmi")
        add(s.izinSmsBaca, 4, "Dapat membaca atau menerima SMS")
        add(s.izinSmsKirim, 2, "Dapat mengirim SMS")
        add(s.aksesibilitasAktif, 3, "Aksesibilitas aktif")
        add(s.notifListenerAktif, 3, "Akses notifikasi aktif")
        add(s.adminAktif, 3, "Admin perangkat aktif")
        add(s.tanpaIkon, 2, "Tidak memiliki ikon launcher")
        add(s.izinMelayang, 1, "Izin tampil di atas aplikasi lain")
        add(s.mintaPasangApp, 1, "Dapat meminta pemasangan aplikasi")
        val recent = s.installedAt > 0 && sekarang >= s.installedAt && sekarang - s.installedAt <= 7 * DAY
        add(sideload && recent && lureWords.any { s.label.contains(it, ignoreCase = true) }, 2, "Nama aplikasi menyerupai umpan penipuan dan baru dipasang")
        add(s.cocokDaftarBahaya, 10, "Package cocok dengan daftar bahaya")
        return score to reasons
    }

    fun tingkat(s: SinyalApp, sekarang: Long): String? {
        val (score, _) = skor(s, sekarang)
        return when {
            s.installer !in officialStores && s.izinSmsBaca -> "TINGGI"
            score >= 8 -> "TINGGI"
            score >= 4 -> "SEDANG"
            score >= 2 -> "RENDAH"
            else -> null
        }
    }

    @Suppress("DEPRECATION")
    fun pindai(ctx: Context): List<SinyalApp> {
        val pm = ctx.packageManager
        val now = System.currentTimeMillis()
        val a11y = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val activeA11y = a11y.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .mapNotNull { it.resolveInfo?.serviceInfo?.packageName }.toSet()
        val listeners = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
            .orEmpty().split(':').mapNotNull { runCatching { android.content.ComponentName.unflattenFromString(it)?.packageName }.getOrNull() }.toSet()
        val admins = (ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager)
            .activeAdmins.orEmpty().map { it.packageName }.toSet()
        val smsDefault = Telephony.Sms.getDefaultSmsPackage(ctx)
        val dangerPackages = try {
            ctx.assets.open("daftar_bahaya.txt").bufferedReader().useLines(::bacaDaftarBahaya)
        } catch (_: Exception) { emptySet() }
        return pm.getInstalledApplications(PackageManager.GET_META_DATA).mapNotNull { app ->
            val pkg = app.packageName
            if (pkg == ctx.packageName || pkg == smsDefault) return@mapNotNull null
            if (isPaketInti(pkg)) return@mapNotNull null
            if (ditandatanganiPlatform(pm, pkg)) return@mapNotNull null
            val packageInfo = try { pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS) } catch (_: Exception) { null }
            val permissions = packageInfo?.requestedPermissions.orEmpty().toSet()
            fun granted(permission: String) = pm.checkPermission(permission, pkg) == PackageManager.PERMISSION_GRANTED
            val installer = try {
                if (android.os.Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg).installingPackageName
                else pm.getInstallerPackageName(pkg)
            } catch (_: Exception) { null }
            val label = try { pm.getApplicationLabel(app).toString() } catch (_: Exception) { pkg }
            val system = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            val installedAt = packageInfo?.firstInstallTime ?: 0L
            SinyalApp(
                pkg, label, system, installer, installedAt,
                ("android.permission.READ_SMS" in permissions && granted("android.permission.READ_SMS")) ||
                    ("android.permission.RECEIVE_SMS" in permissions && granted("android.permission.RECEIVE_SMS")),
                "android.permission.SEND_SMS" in permissions && granted("android.permission.SEND_SMS"),
                pkg in activeA11y, pkg in listeners, pkg in admins,
                pm.getLaunchIntentForPackage(pkg) == null,
                "android.permission.SYSTEM_ALERT_WINDOW" in permissions && try {
                    val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
                    ops.checkOpNoThrow("android:system_alert_window", app.uid, pkg) == AppOpsManager.MODE_ALLOWED
                } catch (_: Exception) { false },
                "android.permission.REQUEST_INSTALL_PACKAGES" in permissions && try {
                    val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
                    ops.checkOpNoThrow("android:request_install_packages", app.uid, pkg) == AppOpsManager.MODE_ALLOWED
                } catch (_: Exception) { false },
                pkg in dangerPackages
            )
        }.filter { !it.sistem && tingkat(it, now) != null }.sortedByDescending { skor(it, now).first }
    }
}
