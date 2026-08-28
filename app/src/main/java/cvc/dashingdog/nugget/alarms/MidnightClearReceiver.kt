package cvc.dashingdog.nugget.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cvc.dashingdog.nugget.NuggetApplication
import cvc.dashingdog.nugget.logic.SystemDateProvider
import cvc.dashingdog.nugget.logic.NuggetState
import cvc.dashingdog.nugget.notifications.NuggetNotificationManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Fires at the scheduled midnight time. Re-validates the rollover condition
 * using the current local date (requirements §5) to handle timezone shifts
 * and long sleep/reboot gaps.
 *
 * Responsibilities:
 * 1. Evaluate midnight rollover with current date/time.
 * 2. If genuinely past expiry: clear the nugget, remove notification.
 * 3. If not past expiry (timezone shift): reschedule midnight alarm for corrected time.
 * 4. Reschedule reminder alarm per the unified fire/reschedule rule.
 *
 * Timezone/date-line edge cases (§5):
 * - currentDate > postedDate → clear (genuinely past expiry)
 * - currentDate == postedDate → reschedule (tz shifted west, not midnight yet)
 * - currentDate < postedDate → reschedule to day after postedDate (tz crossed east)
 */
class MidnightClearReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Midnight receivers have ~10s before system teardown.
        runBlocking {
            performMidnightClear(context)
        }
    }

    private suspend fun performMidnightClear(context: Context) {
        val app = context.applicationContext as? NuggetApplication ?: return
        val repository = app.repository
        val dateProvider = SystemDateProvider()

        // Validate midnight condition. This either clears (if genuinely past
        // expiry) or reschedules (if tz shift detected).
        val rolloverResult = repository.evaluateRollover()

        // If no nugget was ever set, evaluateRollover returns null (safe no-op).
        // In that case, just reschedule the reminder.
        if (rolloverResult == null) {
            rescheduleAlarms(context, dateProvider)
            return
        }

        // After rollover evaluation, re-read state. If it was cleared,
        // nuggetState is now NO_NUGGET_SET and we need to dismiss the notification.
        val stateAfterClear = repository.state.first()
        if (stateAfterClear.nuggetState == NuggetState.NO_NUGGET_SET) {
            NuggetNotificationManager(context).clear()
        }

        // Reschedule both alarms per the unified rule. The reminder state
        // was reset to PENDING by evaluateRollover, so the reminder will
        // be scheduled for today's reminder time.
        rescheduleAlarms(context, dateProvider)
    }

    private suspend fun rescheduleAlarms(
        context: Context,
        dateProvider: SystemDateProvider
    ) {
        val repository = (context.applicationContext as NuggetApplication).repository
        val state = repository.state.first()
        val scheduler = AlarmScheduler(context)

        scheduler.scheduleIfNeeded(
            nuggetState = state.nuggetState,
            reminderState = state.reminderState,
            reminderMinutesSinceMidnight = state.reminderMinutesSinceMidnight,
            postedDate = state.postedDate,
            dateProvider = dateProvider
        )
    }
}