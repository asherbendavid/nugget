package cvc.dashingdog.nugget.alarms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import cvc.dashingdog.nugget.logic.DateProvider
import cvc.dashingdog.nugget.logic.MidnightRollover
import cvc.dashingdog.nugget.logic.NuggetState
import cvc.dashingdog.nugget.logic.ReminderAction
import cvc.dashingdog.nugget.logic.ReminderScheduler
import cvc.dashingdog.nugget.logic.ReminderState
import java.time.LocalDate
import java.time.ZoneId

/**
 * Unified entry point for scheduling both midnight-clear and reminder alarms.
 * Applies the fire/reschedule rule from requirements §4B consistently across
 * app start, boot recovery (Phase 2), and midnight rollover scenarios.
 *
 * Caller provides the current state (nugget, reminder, postedDate) and
 * reminder time config; AlarmScheduler evaluates scheduling decisions via
 * MidnightRollover and ReminderScheduler, then sets AlarmManager intents
 * accordingly.
 *
 * Uses per-receiver request codes to avoid PendingIntent collisions.
 */
class AlarmScheduler(private val context: Context) {

    companion object {
        private const val REQUEST_CODE_MIDNIGHT = 1001
        private const val REQUEST_CODE_REMINDER = 1002
    }

    private val alarmManager: AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /**
     * Reschedule both alarms based on current state. Called on app start,
     * boot (Phase 2), and after midnight rollover. Integrates both
     * MidnightRollover.evaluate() and ReminderScheduler.evaluate() into one
     * atomic call so the caller doesn't have to wire them separately.
     *
     * @param nuggetState current nugget state (NUGGET_SET or NO_NUGGET_SET)
     * @param reminderState current reminder state (PENDING, FIRED, or SKIPPED)
     * @param reminderMinutesSinceMidnight configured reminder time (e.g. 480 = 08:00)
     * @param postedDate date the current nugget was saved on (null if NO_NUGGET_SET)
     * @param dateProvider injectable clock for testability
     */
    suspend fun scheduleIfNeeded(
        nuggetState: NuggetState,
        reminderState: ReminderState,
        reminderMinutesSinceMidnight: Int,
        postedDate: LocalDate?,
        dateProvider: DateProvider
    ) {
        // Determine midnight-clear scheduling.
        // If postedDate is null, there's no nugget to clear, so midnight alarm
        // can remain silent until a nugget is saved.
        if (postedDate != null) {
            val rolloverResult = MidnightRollover.evaluate(postedDate, dateProvider)
            val nextMidnight = when (rolloverResult) {
                is cvc.dashingdog.nugget.logic.RolloverResult.Clear -> rolloverResult.nextMidnight
                is cvc.dashingdog.nugget.logic.RolloverResult.Reschedule -> rolloverResult.nextMidnight
            }
            scheduleMidnightClear(nextMidnight)
        }

        // Determine reminder scheduling per the unified fire/reschedule rule (§4B).
        val reminderAction = ReminderScheduler.evaluate(
            reminderState = reminderState,
            nuggetState = nuggetState,
            reminderMinutesSinceMidnight = reminderMinutesSinceMidnight,
            dateProvider = dateProvider
        )

        when (reminderAction) {
            is ReminderAction.FireNow -> {
                // Reminder has been evaluated and should fire immediately (catch-up).
                // The receiver will post the notification; we just need to make sure
                // it's not scheduled for a future time (cancel any pending reminder alarm).
                cancelReminder()
            }
            is ReminderAction.ScheduleFor -> {
                // Schedule reminder alarm for the calculated time.
                scheduleReminder(reminderAction.time)
            }
            is ReminderAction.SkipNow, ReminderAction.NoAction -> {
                // No reminder scheduling needed. The state has been persisted
                // by the repository; cancel any pending reminder alarm to avoid
                // stale fires.
                cancelReminder()
            }
        }
    }

    /**
     * Schedule the midnight-clear alarm. Fires at the given LocalDateTime
     * (typically midnight or a re-calculated midnight after timezone shift).
     */
    private suspend fun scheduleMidnightClear(nextMidnight: java.time.LocalDateTime) {
        val intent = Intent(context, MidnightClearReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_MIDNIGHT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Convert LocalDateTime to milliseconds since epoch.
        val triggerAtMillis = nextMidnight
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    /**
     * Schedule the reminder alarm. Fires at the given LocalDateTime
     * (typically the user's configured reminder time).
     */
    private suspend fun scheduleReminder(reminderTime: java.time.LocalDateTime) {
        val intent = Intent(context, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REMINDER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerAtMillis = reminderTime
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    /**
     * Cancel the midnight-clear alarm if it's currently scheduled.
     */
    fun cancelMidnightClear() {
        val intent = Intent(context, MidnightClearReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_MIDNIGHT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    /**
     * Cancel the reminder alarm if it's currently scheduled.
     */
    fun cancelReminder() {
        val intent = Intent(context, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REMINDER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }
}