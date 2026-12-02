package id.irfan.addetektif

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Mencatat paket + judul notifikasi non-pesan (promosi/iklan). Isi notifikasi tidak disimpan. */
class AdNotificationListener : NotificationListenerService() {
    private val skip = setOf(
        Notification.CATEGORY_MESSAGE, Notification.CATEGORY_CALL, Notification.CATEGORY_EMAIL,
        Notification.CATEGORY_ALARM, Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_PROGRESS,
        Notification.CATEGORY_NAVIGATION, Notification.CATEGORY_REMINDER
    )

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (n.category in skip) return
        val title = n.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        Core.log(this, sbn.packageName, Core.NOTIF, title.take(80))
    }
}
