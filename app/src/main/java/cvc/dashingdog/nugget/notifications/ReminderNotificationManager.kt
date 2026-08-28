package cvc.dashingdog.nugget.notifications

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat

/**
 * Manages the reminder notification (distinct from the persistent nugget notification).
 * Posts a non-persistent reminder notification when it's time to enter today's nugget,
 * but only if one hasn't been set yet.
 *
 * This is a separate notification from NuggetNotificationManager's persistent notification
 * (requirements §2, §4B).
 *
 * If this class already exists in Phase 1, this file can be skipped.
 */
class ReminderNotificationManager(private val context: Context) {

    companion object {
        private const val REMINDER_NOTIFICATION_ID = 2 // Must differ from persistent notification ID
        private const val REMINDER_CHANNEL_ID = "nugget_reminder_channel"
        private const val REMINDER_CHANNEL_NAME = "Nugget Reminder"
    }

    private val notificationManager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /**
     * Post the reminder notification. This is a one-shot, dismissible notification
     * (unlike the persistent nugget notification).
     */
    fun showReminder() {
        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setContentTitle("Time to set your nugget")
            .setContentText("Add today's thought")
            .setSmallIcon(android.R.drawable.ic_dialog_info) // Replace with app icon in Phase 3
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        notificationManager.notify(REMINDER_NOTIFICATION_ID, notification)
    }

    /**
     * Cancel the reminder notification (called if a nugget is set after the reminder
     * fires but before it's dismissed).
     */
    fun cancelReminder() {
        notificationManager.cancel(REMINDER_NOTIFICATION_ID)
    }
}