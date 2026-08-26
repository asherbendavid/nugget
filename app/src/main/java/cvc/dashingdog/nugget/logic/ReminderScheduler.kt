package cvc.dashingdog.nugget.logic

import java.time.LocalDateTime

/**
 * Result of evaluating the reminder notification on a reschedule trigger
 * (app start, boot, midnight rollover — requirements §4B).
 *
 * FireNow is ONLY ever returned when the reminder time has genuinely
 * arrived AND no nugget has been set yet today. The "should we actually
 * notify" check is deliberately done inside ReminderScheduler.evaluate,
 * not left to the caller — a name like "FireNow" is too easy to misread as
 * unconditional months later when re-reading caller code in isolation.
 * Callers should treat FireNow as always safe to act on directly.
 */
sealed class ReminderAction {
    object FireNow : ReminderAction()
    object SkipNow : ReminderAction()
    data class ScheduleFor(val time: LocalDateTime) : ReminderAction()
    object NoAction : ReminderAction()
}

/**
 * Implements the unified fire/reschedule rule from requirements §4B, with
 * the skip-if-already-set check folded directly into this function (see
 * ReminderAction doc comment for why).
 */
object ReminderScheduler {

    /**
     * @param reminderMinutesSinceMidnight configured reminder time, e.g. 480 = 08:00
     */
    fun evaluate(
        reminderState: ReminderState,
        nuggetState: NuggetState,
        reminderMinutesSinceMidnight: Int,
        dateProvider: DateProvider
    ): ReminderAction {
        // Already resolved this cycle — nothing to do until next midnight rollover
        // resets ReminderState back to PENDING.
        if (reminderState != ReminderState.PENDING) return ReminderAction.NoAction

        val now = dateProvider.now()
        val reminderTimeToday = now.toLocalDate().atStartOfDay()
            .plusMinutes(reminderMinutesSinceMidnight.toLong())

        if (now.isBefore(reminderTimeToday)) {
            return ReminderAction.ScheduleFor(reminderTimeToday)
        }

        // Reminder time has arrived (possibly a catch-up after boot/doze/long gap).
        // Gate on nugget state right here, at the point of decision.
        return if (nuggetState == NuggetState.NUGGET_SET) {
            ReminderAction.SkipNow
        } else {
            ReminderAction.FireNow
        }
    }
}