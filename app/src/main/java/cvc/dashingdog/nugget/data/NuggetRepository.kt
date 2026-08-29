package cvc.dashingdog.nugget.data

import cvc.dashingdog.nugget.logic.DateProvider
import cvc.dashingdog.nugget.logic.MidnightRollover
import cvc.dashingdog.nugget.logic.NuggetState
import cvc.dashingdog.nugget.logic.ReminderAction
import cvc.dashingdog.nugget.logic.ReminderScheduler
import cvc.dashingdog.nugget.logic.ReminderState
import cvc.dashingdog.nugget.logic.RolloverResult
import cvc.dashingdog.nugget.logic.NuggetUiState
import cvc.dashingdog.nugget.permissions.PermissionChecker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import android.content.Context
import cvc.dashingdog.nugget.alarms.AlarmScheduler
import cvc.dashingdog.nugget.logic.SystemDateProvider

/**
 * Use-case layer: turns the pure results from logic/ (MidnightRollover,
 * ReminderScheduler) into actual persisted state changes via
 * NuggetDataStore. This is the only place that both reads current state
 * AND decides what to write as a consequence of evaluating logic/.
 */
class NuggetRepository(
    private val dataStore: NuggetDataStore,
    private val dateProvider: DateProvider
) {
    companion object {
        const val MAX_NUGGET_LENGTH = 180
    }

    sealed class SaveResult {
        object Success : SaveResult()
        object RejectedBlank : SaveResult()
        object RejectedTooLong : SaveResult()
    }

    val state: Flow<NuggetUiState> get() = dataStore.state

    /**
     * Defensive guard duplicating the UI layer's blank/length validation
     * (requirements §7). The UI is expected to prevent invalid input from
     * ever reaching here, but this is the trusted boundary for anything
     * that calls saveNugget() — belt-and-braces per Chris's reliability
     * guide robustness-testing habit, not because the UI is expected to
     * fail.
     */
    suspend fun saveNugget(text: String): SaveResult {
        if (text.isBlank()) return SaveResult.RejectedBlank
        if (text.length > MAX_NUGGET_LENGTH) return SaveResult.RejectedTooLong

        val current = dataStore.state.first()
        dataStore.save(
            current.copy(
                nuggetText = text,
                nuggetState = NuggetState.NUGGET_SET,
                postedDate = dateProvider.today()
            )
        )
        return SaveResult.Success
    }

    /**
     * Evaluate whether today's nugget should roll over. Call on app start,
     * boot (Phase 2), and periodically while the app is active.
     *
     * If postedDate is null (no nugget was ever set), rollover has nothing
     * to evaluate — this is a safe no-op, not covered explicitly by the
     * requirements doc's state tables since they assume a nugget exists.
     */
    suspend fun evaluateRollover(): RolloverResult? {
        val current = dataStore.state.first()
        val postedDate = current.postedDate ?: return null

        val result = MidnightRollover.evaluate(postedDate, dateProvider)
        if (result is RolloverResult.Clear) {
            dataStore.save(
                current.copy(
                    nuggetText = "",
                    nuggetState = NuggetState.NO_NUGGET_SET,
                    // Reset per §4B: midnight rollover -> ReminderPending for the new day.
                    reminderState = ReminderState.PENDING,
                    postedDate = null
                )
            )
        }
        return result
    }

    /**
     * Evaluate the reminder notification. Call on app start and on any
     * reschedule trigger (boot, midnight rollover — Phase 2). Persists the
     * resulting ReminderState when the action is FireNow or SkipNow;
     * ScheduleFor/NoAction leave state untouched.
     */
    suspend fun evaluateReminder(): ReminderAction {
        val current = dataStore.state.first()
        val action = ReminderScheduler.evaluate(
            reminderState = current.reminderState,
            nuggetState = current.nuggetState,
            reminderMinutesSinceMidnight = current.reminderMinutesSinceMidnight,
            dateProvider = dateProvider
        )
        when (action) {
            is ReminderAction.FireNow ->
                dataStore.save(current.copy(reminderState = ReminderState.FIRED))
            is ReminderAction.SkipNow ->
                dataStore.save(current.copy(reminderState = ReminderState.SKIPPED))
            is ReminderAction.ScheduleFor, ReminderAction.NoAction -> {
                // No state change; ScheduleFor's timestamp is for the (Phase 2)
                // AlarmScheduler to consume, not persisted here.
            }
        }
        return action
    }

    /**
     * Check current OS permission and battery optimization status, and update
     * the cached state in DataStore if anything has changed.
     *
     * This is called on every app resume (MainActivity.onResume) so that if the
     * user grants/denies notification permission or changes battery optimization
     * settings while the app is backgrounded, the yellow warning bar appears or
     * disappears immediately without needing to manually restart the app.
     *
     * The comparison is done to avoid unnecessary writes — if permission state
     * hasn't changed, DataStore is not touched.
     */
    suspend fun syncPermissionStates(context: Context) {
        val checker = PermissionChecker(context)
        val current = dataStore.state.first()

        val newPermissionState = checker.getNotificationPermissionState()
        val newBatteryState = checker.getBatteryOptimizationState()

        // Only write if something actually changed
        if (current.permissionState != newPermissionState ||
            current.batteryOptimizationState != newBatteryState
        ) {
            dataStore.save(current.copy(
                permissionState = newPermissionState,
                batteryOptimizationState = newBatteryState
            ))
        }
    }

    /**
     * Update the daily reminder time and immediately reschedule the reminder
     * alarm to reflect it — don't wait for the next app resume's
     * scheduleIfNeeded() pass, since the user just explicitly changed this.
     */
    suspend fun setReminderTime(context: Context, minutesSinceMidnight: Int) {
        val current = dataStore.state.first()
        val updated = current.copy(reminderMinutesSinceMidnight = minutesSinceMidnight)
        dataStore.save(updated)

        val scheduler = AlarmScheduler(context)
        scheduler.scheduleIfNeeded(
            nuggetState = updated.nuggetState,
            reminderState = updated.reminderState,
            reminderMinutesSinceMidnight = updated.reminderMinutesSinceMidnight,
            postedDate = updated.postedDate,
            dateProvider = SystemDateProvider()
        )
    }
}