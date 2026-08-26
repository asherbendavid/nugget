package cvc.dashingdog.nugget.logic

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Requirements §5 edge case + §8 "Rollover-then-reminder ordering test"
 * (Critical). This is deliberately written as a pure-logic test — no
 * DataStore involved — mirroring exactly the sequencing NuggetRepository
 * performs: evaluate rollover first, apply it, THEN evaluate the reminder
 * against the resulting state. The reminder must never be silently
 * deferred to the next day's configured time just because it was evaluated
 * slightly early relative to a delayed clear.
 */
class RolloverReminderOrderingTest {

    @Test
    fun `large tz shift - rollover resolves before reminder is evaluated, reminder fires same cycle`() {
        val postedDate = LocalDate.of(2026, 8, 26)
        val reminderMinutes = 480 // 08:00

        // Device has jumped forward such that it's now well past both
        // midnight (rollover due) AND today's configured reminder time —
        // e.g. a large timezone shift or long sleep gap landing at 09:00
        // the next day.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 27, 9, 0))

        // Step 1: evaluate rollover first, exactly as NuggetRepository does.
        val rolloverResult = MidnightRollover.evaluate(postedDate, fake)
        assertEquals(RolloverResult.Clear(LocalDateTime.of(2026, 8, 28, 0, 0)), rolloverResult)

        // Step 2: apply the Clear -> reset to NO_NUGGET_SET / ReminderState.PENDING,
        // exactly as NuggetRepository.evaluateRollover() does on a Clear result.
        val nuggetStateAfterRollover = NuggetState.NO_NUGGET_SET
        val reminderStateAfterRollover = ReminderState.PENDING

        // Step 3: evaluate the reminder immediately against the POST-rollover
        // state, in the same cycle — not deferred to tomorrow's reminder time.
        val reminderAction = ReminderScheduler.evaluate(
            reminderStateAfterRollover, nuggetStateAfterRollover, reminderMinutes, fake
        )

        // It's 09:00, reminder time (08:00) has passed, and no nugget has
        // been set yet today (post-rollover) -> must fire now, not schedule
        // for a future time.
        assertEquals(ReminderAction.FireNow, reminderAction)
    }

    @Test
    fun `large tz shift with nugget already set before rollover was due - reminder skips, not fires`() {
        // Same timezone-jump scenario, but the user had already set a nugget
        // for the new "today" by coincidence of ordering. Confirms the skip
        // gate still applies correctly post-rollover, not just FireNow.
        val postedDate = LocalDate.of(2026, 8, 26)
        val reminderMinutes = 480

        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 27, 9, 0))

        val rolloverResult = MidnightRollover.evaluate(postedDate, fake)
        assertEquals(RolloverResult.Clear(LocalDateTime.of(2026, 8, 28, 0, 0)), rolloverResult)

        // Simulate: after rollover cleared state, assume the (unusual but
        // possible) case a nugget got set for the new day before this
        // reminder evaluation ran.
        val nuggetStateAfterRollover = NuggetState.NUGGET_SET
        val reminderStateAfterRollover = ReminderState.PENDING

        val reminderAction = ReminderScheduler.evaluate(
            reminderStateAfterRollover, nuggetStateAfterRollover, reminderMinutes, fake
        )

        assertEquals(ReminderAction.SkipNow, reminderAction)
    }
}