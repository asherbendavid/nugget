package cvc.dashingdog.nugget.logic

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Result of evaluating whether "midnight" has genuinely passed for a
 * posted nugget (requirements §5).
 *
 * Clear and Reschedule both carry the LocalDateTime the next evaluation
 * should be scheduled/checked against, since the caller (NuggetRepository /
 * Phase 2 AlarmScheduler) needs that regardless of which branch fired.
 */
sealed class RolloverResult {
    data class Clear(val nextMidnight: LocalDateTime) : RolloverResult()
    data class Reschedule(val nextMidnight: LocalDateTime) : RolloverResult()
}

/**
 * Implements requirements §5: rather than trusting a fixed scheduled
 * timestamp, re-validate at every fire by comparing the nugget's posted
 * local date to the current local date. This makes rollover self-correcting
 * under timezone shifts and long sleep/reboot gaps, rather than relying on
 * a single trusted alarm firing exactly once.
 */
object MidnightRollover {

    /**
     * @param postedDate the local date the currently-active nugget was saved on
     * @param dateProvider injectable clock
     */
    fun evaluate(
        postedDate: LocalDate,
        dateProvider: DateProvider
    ): RolloverResult {
        val now = dateProvider.now()
        val currentDate = dateProvider.today()

        return when {
            // Genuinely past expiry (even if very late, e.g. long sleep/reboot gap).
            currentDate > postedDate ->
                RolloverResult.Clear(nextMidnightAfter(now))

            // Not actually midnight yet from this nugget's perspective (e.g. device
            // shifted timezone west, "today" hasn't rolled over again yet).
            currentDate == postedDate ->
                RolloverResult.Reschedule(nextMidnightAfter(now))

            // currentDate < postedDate: device jumped back a date (date-line crossed
            // eastbound). Treat the originally posted day as still "today" until
            // local time genuinely advances past it — reschedule for local midnight
            // of the day AFTER postedDate, not the day after currentDate.
            else ->
                RolloverResult.Reschedule(postedDate.plusDays(1).atStartOfDay())
        }
    }

    private fun nextMidnightAfter(dateTime: LocalDateTime): LocalDateTime =
        dateTime.toLocalDate().plusDays(1).atStartOfDay()
}