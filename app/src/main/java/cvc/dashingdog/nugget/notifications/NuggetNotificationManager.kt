package cvc.dashingdog.nugget.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import cvc.dashingdog.nugget.R

/**
 * Wraps posting/clearing the persistent nugget notification.
 *
 * Phase 1 scope only: this shows/updates/clears the notification in real
 * time as the app runs (called directly from the ViewModel/Activity after
 * a state change). No alarms, no BroadcastReceivers, no boot handling —
 * that's Phase 2. This class has no knowledge of scheduling; it only knows
 * how to render a given nugget string as a notification, or clear it.
 *
 * Caller is responsible for checking POST_NOTIFICATIONS permission
 * (Android 13+) before calling show() — this class does not request
 * permission itself. If permission is not granted, show() silently no-ops
 * rather than crashing, per requirements §2 "must never block the user
 * from using the app if notification permission is denied."
 */
class NuggetNotificationManager(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "nugget_persistent_channel"
        const val NOTIFICATION_ID = 1001
    }

    init {
        createChannelIfNeeded()
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW // persistent info, not urgent/noisy
            ).apply {
                description = context.getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    /**
     * Show or update the persistent notification with the given nugget
     * text. Non-dismissible (ongoing) per requirements §2.
     *
     * No-ops silently if POST_NOTIFICATIONS permission is not granted
     * (checked via NotificationManagerCompat, which is the safe way to
     * check this without needing a runtime permission check duplicated
     * here) — caller/UI layer is responsible for the yellow-bar degrade
     * warning (Phase 3), this class just declines to crash.
     */
    fun show(nuggetText: String) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.today_s_nugget))
            .setContentText(nuggetText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(nuggetText))
            .setOngoing(true) // non-dismissible per §2
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    /** Clear the persistent notification (e.g. on midnight rollover). */
    fun clear() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }
}