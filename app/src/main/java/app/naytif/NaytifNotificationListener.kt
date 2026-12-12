package app.naytif

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Runs in the background whenever naytif has notification access, even with the app
 * closed. It captures new notifications into [NotificationStore] and runs the
 * auto-delete timers.
 */
class NaytifNotificationListener : NotificationListenerService() {

    companion object {
        private const val TAG = "Naytif"
        private const val AUTO_DELETE_CHECK_MS = 30_000L

        @Volatile
        var instance: NaytifNotificationListener? = null

        /** Removes a notification from the inbox and, if it's still showing, from the status bar. */
        fun dismiss(key: String) {
            AppInfo.contentIntents.remove(key)
            instance?.cancelQuietly(key)
            NotificationStore.remove(key)
        }
    }

    private val handler = Handler(Looper.getMainLooper())

    private val autoDeleteTick = object : Runnable {
        override fun run() {
            NotificationStore.removeExpired(System.currentTimeMillis()).forEach {
                AppInfo.contentIntents.remove(it)
                cancelQuietly(it)
            }
            handler.postDelayed(this, AUTO_DELETE_CHECK_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        NotificationStore.init(this)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        Log.d(TAG, "Listener connected")
        activeNotifications?.forEach { capture(it) }
        handler.removeCallbacks(autoDeleteTick)
        handler.post(autoDeleteTick)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        handler.removeCallbacks(autoDeleteTick)
        if (instance === this) instance = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoDeleteTick)
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        capture(sbn)
    }

    // No onNotificationRemoved on purpose: swiping a notification away in the status bar
    // leaves it in the inbox. It goes when the user deletes it or its timer runs out.

    private fun capture(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return // our own
        // Ongoing notifications (music, downloads, "USB debugging connected", ...) aren't messages.
        if (sbn.isOngoing) return
        // A bundle's summary repeats the notifications inside it.
        if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = sbn.notification.extras
        sbn.notification.contentIntent?.let { AppInfo.contentIntents[sbn.key] = it }
        NotificationStore.upsert(
            CapturedNotification(
                key = sbn.key,
                packageName = sbn.packageName,
                appName = AppInfo.label(this, sbn.packageName),
                title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "",
                text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "",
                postTime = sbn.postTime
            )
        )
    }

    private fun cancelQuietly(key: String) {
        try {
            cancelNotification(key)
        } catch (e: RuntimeException) {
            // Not connected right now, or the notification is already gone.
            Log.w(TAG, "Couldn't cancel $key", e)
        }
    }
}
