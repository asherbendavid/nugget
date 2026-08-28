package cvc.dashingdog.nugget.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cvc.dashingdog.nugget.NuggetApplication
import cvc.dashingdog.nugget.logic.ReminderAction
import cvc.dashingdog.nugget.logic.SystemDateProvider
import cvc.dashingdog.nugget.notifications.ReminderNotificationManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Fires at the scheduled reminder time. Handles the critical edge case from
 * requirements §5: if a timezone shift is large enough, the reminder time
 * may be reached before the previous day's midnight-clear has fired.
 *
 * Responsibilities:
 * 1. Evaluate midnight rollover FIRST (§5 edge case).
 * 2. Then evaluate reminder against the (potentially updated) state.
 * 3. If action is FireNow, post the reminder notification.
 * 4. If action is SkipNow (nugget already set), skip posting.
 * 5. Reschedule both alarms per the unified rule.
 *
 * Why rollover is evaluated first:
 * Edge case: yesterday's nugget is still technically active when today's
 * reminder time arrives (large tz shift). Clearing first ensures the reminder
 * is evaluated against today's correct state, not yesterday's nugget.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Reminder receivers have ~10s before system teardown.
        runBlocking {
            performReminder(context)
        }
    }

    private suspend fun performReminder(context: Context) {
        val app = context.applicationContext as? NuggetApplication ?: return
        val repository = app.repository
        val dateProvider = SystemDateProvider()

        // Edge case (§5): evaluate rollover FIRST before reminder.
        // If the previous day's nugget is still active due to a timezone shift,
        // clear it now before evaluating today's reminder.
        repository.evaluateRollover()

        // Now evaluate reminder against the (potentially updated) state.
        // NuggetRepository.evaluateReminder already handles persisting the
        // ReminderState (FIRED or SKIPPED) as needed.
        val reminderAction = repository.evaluateReminder()

        // Post a reminder notification only if the action is FireNow.
        // SkipNow means a nugget was already set today, so no notification.
        // NoAction/ScheduleFor means we shouldn't be firing now (shouldn't happen
        // if AlarmScheduler scheduled correctly, but be defensive).
        if (reminderAction is ReminderAction.FireNow) {
            ReminderNotificationManager(context).showReminder()
        }

        // Reschedule both alarms per the unified rule. After evaluating
        // rollover and reminder, state may have changed (reminder state
        // persisted as FIRED or SKIPPED).
        val stateAfterReminder = repository.state.first()
        val scheduler = AlarmScheduler(context)

        scheduler.scheduleIfNeeded(
            nuggetState = stateAfterReminder.nuggetState,
            reminderState = stateAfterReminder.reminderState,
            reminderMinutesSinceMidnight = stateAfterReminder.reminderMinutesSinceMidnight,
            postedDate = stateAfterReminder.postedDate,
            dateProvider = dateProvider
        )
    }
}