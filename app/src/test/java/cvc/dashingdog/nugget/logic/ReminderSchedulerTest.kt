package cvc.dashingdog.nugget.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ReminderSchedulerTest {

    // 08:00 = 480 minutes since midnight, matching NuggetUiState's default.
    private val reminderMinutes = 480

    @Test
    fun `pending, before reminder time, no nugget set - schedules for reminder time`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 7, 0))

        val action = ReminderScheduler.evaluate(
            ReminderState.PENDING, NuggetState.NO_NUGGET_SET, reminderMinutes, fake
        )

        assertTrue(action is ReminderAction.ScheduleFor)
        assertEquals(
            LocalDateTime.of(2026, 8, 26, 8, 0),
            (action as ReminderAction.ScheduleFor).time
        )
    }

    @Test
    fun `pending, at reminder time exactly, no nugget set - fires now`() {
        // Exact-equal-time boundary: "now >= reminderTime" must include
        // equality, not just strictly after.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 8, 0))

        val action = ReminderScheduler.evaluate(
            ReminderState.PENDING, NuggetState.NO_NUGGET_SET, reminderMinutes, fake
        )

        assertEquals(ReminderAction.FireNow, action)
    }

    @Test
    fun `pending, after reminder time (catch-up), no nugget set - fires now`() {
        // Simulates reboot/doze catch-up: reminder time already passed while
        // device was asleep, but state is still PENDING.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 14, 0))

        val action = ReminderScheduler.evaluate(
            ReminderState.PENDING, NuggetState.NO_NUGGET_SET, reminderMinutes, fake
        )

        assertEquals(ReminderAction.FireNow, action)
    }

    @Test
    fun `pending, at or after reminder time, nugget already set - skips`() {
        // The skip check is gated inside evaluate() itself (Chris's design
        // decision) rather than left to the caller.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 9, 0))

        val action = ReminderScheduler.evaluate(
            ReminderState.PENDING, NuggetState.NUGGET_SET, reminderMinutes, fake
        )

        assertEquals(ReminderAction.SkipNow, action)
    }

    @Test
    fun `pending, before reminder time, nugget already set - still schedules, does not skip early`() {
        // Skip is only evaluated once the reminder time has actually
        // arrived — a nugget set early in the day should not cause a
        // premature SkipNow before the reminder time exists to skip.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 7, 0))

        val action = ReminderScheduler.evaluate(
            ReminderState.PENDING, NuggetState.NUGGET_SET, reminderMinutes, fake
        )

        assertTrue(action is ReminderAction.ScheduleFor)
    }

    @Test
    fun `already fired - no action regardless of nugget state`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 20, 0))

        val action = ReminderScheduler.evaluate(
            ReminderState.FIRED, NuggetState.NO_NUGGET_SET, reminderMinutes, fake
        )

        assertEquals(ReminderAction.NoAction, action)
    }

    @Test
    fun `already skipped - no action regardless of nugget state`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 20, 0))

        val action = ReminderScheduler.evaluate(
            ReminderState.SKIPPED, NuggetState.NUGGET_SET, reminderMinutes, fake
        )

        assertEquals(ReminderAction.NoAction, action)
    }
}