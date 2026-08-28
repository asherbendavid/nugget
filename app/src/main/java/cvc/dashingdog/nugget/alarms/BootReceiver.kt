package cvc.dashingdog.nugget.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cvc.dashingdog.nugget.NuggetApplication
import cvc.dashingdog.nugget.logic.SystemDateProvider
import cvc.dashingdog.nugget.logic.NuggetState
import cvc.dashingdog.nugget.notifications.NuggetNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Triggered on BOOT_COMPLETED. Runs before any Activity is guaranteed to exist.
 *
 * Responsibilities:
 * 1. Read saved state from DataStore.
 * 2. Validate midnight rollover (apply any pending clear from before reboot).
 * 3. If nugget is still set after rollover check, restore the persistent notification.
 * 4. Reschedule both alarms per the unified fire/reschedule rule (§4B).
 *
 * Requirements §4D scenarios covered:
 * - Nugget set, not expired → notification restored, both alarms rescheduled
 * - No nugget set → both alarms rescheduled
 * - Booted past reminder time → reminder evaluated immediately (catch-up)
 * - Timezone shift during boot → midnight re-validated and rescheduled correctly
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        // Boot receivers have ~10s before the system tears down the process.
        // Use runBlocking to ensure DataStore reads/writes complete.
        runBlocking {
            performBootRecovery(context)
        }
    }

    private suspend fun performBootRecovery(context: Context) {
        val app = context.applicationContext as? NuggetApplication ?: return
        val repository = app.repository
        val dateProvider = SystemDateProvider()

        // Read current saved state.
        val currentState = repository.state.first()

        // Apply any pending midnight rollover from before the reboot.
        repository.evaluateRollover()

        // Re-read state after rollover evaluation (may have changed).
        val stateAfterRollover = repository.state.first()

        // If a nugget is still active after rollover validation, restore the
        // persistent notification so it shows immediately upon boot.
        if (stateAfterRollover.nuggetState == NuggetState.NUGGET_SET) {
            NuggetNotificationManager(context).show(stateAfterRollover.nuggetText)
        }

        // Reschedule both alarms per the unified rule. This handles:
        // - Rebooting before reminder time: schedules reminder for later
        // - Rebooting past reminder time: evaluates to FireNow, catches up
        // - Midnight validation corrects timezone shifts
        val scheduler = AlarmScheduler(context)
        scheduler.scheduleIfNeeded(
            nuggetState = stateAfterRollover.nuggetState,
            reminderState = stateAfterRollover.reminderState,
            reminderMinutesSinceMidnight = stateAfterRollover.reminderMinutesSinceMidnight,
            postedDate = stateAfterRollover.postedDate,
            dateProvider = dateProvider
        )
    }
}