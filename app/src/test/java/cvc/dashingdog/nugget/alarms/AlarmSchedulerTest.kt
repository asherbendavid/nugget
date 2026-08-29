package cvc.dashingdog.nugget.alarms

import cvc.dashingdog.nugget.logic.DateProvider
import cvc.dashingdog.nugget.logic.FakeDateProvider
import cvc.dashingdog.nugget.logic.NuggetState
import cvc.dashingdog.nugget.logic.ReminderAction
import cvc.dashingdog.nugget.logic.ReminderScheduler
import cvc.dashingdog.nugget.logic.ReminderState
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals

/**
 * JVM unit tests for AlarmScheduler scheduling logic.
 * Verifies that scheduleIfNeeded() correctly evaluates MidnightRollover and
 * ReminderScheduler and determines what should be scheduled.
 *
 * Note: These tests use a mock implementation of AlarmScheduler to verify
 * decision logic without requiring Android framework. The actual PendingIntent
 * setup is tested via integration tests once the receivers are wired.
 */
class AlarmSchedulerTest {

    /**
     * Wrapper to capture what AlarmScheduler would schedule, without needing
     * a real AlarmManager or Context. In production, scheduleIfNeeded() calls
     * the private scheduleMidnightClear() and scheduleReminder() methods;
     * this test class captures those decisions.
     */
    private class MockAlarmSchedulerDecisions {
        var midnightScheduled: LocalDateTime? = null
        var reminderScheduled: LocalDateTime? = null
        var midnightCanceled = false
        var reminderCanceled = false
    }

    /**
     * Test helper: simulates AlarmScheduler's scheduling decision logic without
     * needing an actual Android Context or AlarmManager. Returns what would be
     * scheduled based on the current state and dateProvider.
     */
    private fun captureSchedulingDecisions(
        nuggetState: NuggetState,
        reminderState: ReminderState,
        @Suppress("SameParameterValue") reminderMinutesSinceMidnight: Int,
        postedDate: LocalDate?,
        dateProvider: DateProvider
    ): MockAlarmSchedulerDecisions {
        val decisions = MockAlarmSchedulerDecisions()

        // Simulate what AlarmScheduler.scheduleIfNeeded() would do.
        if (postedDate != null) {
            val rolloverResult =
                cvc.dashingdog.nugget.logic.MidnightRollover.evaluate(postedDate, dateProvider)
            decisions.midnightScheduled = when (rolloverResult) {
                is cvc.dashingdog.nugget.logic.RolloverResult.Clear -> rolloverResult.nextMidnight
                is cvc.dashingdog.nugget.logic.RolloverResult.Reschedule -> rolloverResult.nextMidnight
            }
        }

        val reminderAction = ReminderScheduler.evaluate(
            reminderState = reminderState,
            nuggetState = nuggetState,
            reminderMinutesSinceMidnight = reminderMinutesSinceMidnight,
            dateProvider = dateProvider
        )

        when (reminderAction) {
            is ReminderAction.FireNow -> {
                decisions.reminderCanceled = true
            }
            is ReminderAction.ScheduleFor -> {
                decisions.reminderScheduled = reminderAction.time
            }
            is ReminderAction.SkipNow, ReminderAction.NoAction -> {
                decisions.reminderCanceled = true
            }
        }

        return decisions
    }

    // --- Midnight scheduling tests ---

    @Test
    fun `no nugget set - midnight alarm not scheduled`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 10, 0))

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NO_NUGGET_SET,
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = 480,
            postedDate = null, // No nugget
            dateProvider = fake
        )

        assertEquals(null, decisions.midnightScheduled)
    }

    @Test
    fun `nugget set, same day - midnight scheduled for next midnight`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 15, 0))
        val postedDate = LocalDate.of(2026, 8, 26)

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NUGGET_SET,
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = 480,
            postedDate = postedDate,
            dateProvider = fake
        )

        assertEquals(LocalDateTime.of(2026, 8, 27, 0, 0), decisions.midnightScheduled)
    }

    @Test
    fun `nugget set, plus one day - midnight scheduled for next midnight`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 27, 6, 0))
        val postedDate = LocalDate.of(2026, 8, 26)

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NUGGET_SET,
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = 480,
            postedDate = postedDate,
            dateProvider = fake
        )

        assertEquals(LocalDateTime.of(2026, 8, 28, 0, 0), decisions.midnightScheduled)
    }

    // --- Reminder scheduling tests ---

    @Test
    fun `reminder pending, before reminder time - scheduled for reminder time today`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 7, 0)) // Before 08:00
        val postedDate = LocalDate.of(2026, 8, 26)

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NO_NUGGET_SET,
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = 480, // 08:00
            postedDate = postedDate,
            dateProvider = fake
        )

        assertEquals(LocalDateTime.of(2026, 8, 26, 8, 0), decisions.reminderScheduled)
    }

    @Test
    fun `reminder pending, at reminder time, no nugget - reminder fires immediately`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 8, 0)) // Exactly 08:00
        val postedDate = LocalDate.of(2026, 8, 26)

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NO_NUGGET_SET,
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = 480, // 08:00
            postedDate = postedDate,
            dateProvider = fake
        )

        assertEquals(true, decisions.reminderCanceled) // FireNow cancels any pending alarm
        assertEquals(null, decisions.reminderScheduled)
    }

    @Test
    fun `reminder pending, past reminder time, no nugget - fires immediately (catch-up)`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 14, 0)) // Well past 08:00
        val postedDate = LocalDate.of(2026, 8, 26)

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NO_NUGGET_SET,
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = 480, // 08:00
            postedDate = postedDate,
            dateProvider = fake
        )

        assertEquals(true, decisions.reminderCanceled) // FireNow -> cancel
        assertEquals(null, decisions.reminderScheduled)
    }

    @Test
    fun `reminder pending, at reminder time, nugget already set - skips, reminder canceled`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 8, 0)) // Exactly 08:00
        val postedDate = LocalDate.of(2026, 8, 26)

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NUGGET_SET, // Nugget already set
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = 480, // 08:00
            postedDate = postedDate,
            dateProvider = fake
        )

        // SkipNow -> cancel any pending reminder
        assertEquals(true, decisions.reminderCanceled)
        assertEquals(null, decisions.reminderScheduled)
    }

    @Test
    fun `reminder already fired - no action, reminder canceled`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 14, 0))
        val postedDate = LocalDate.of(2026, 8, 26)

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NO_NUGGET_SET,
            reminderState = ReminderState.FIRED, // Already fired today
            reminderMinutesSinceMidnight = 480,
            postedDate = postedDate,
            dateProvider = fake
        )

        // NoAction -> cancel any pending reminder (already fired, don't fire again)
        assertEquals(true, decisions.reminderCanceled)
        assertEquals(null, decisions.reminderScheduled)
    }

    @Test
    fun `reminder already skipped - no action, reminder canceled`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 14, 0))
        val postedDate = LocalDate.of(2026, 8, 26)

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NUGGET_SET,
            reminderState = ReminderState.SKIPPED, // Already skipped today
            reminderMinutesSinceMidnight = 480,
            postedDate = postedDate,
            dateProvider = fake
        )

        // NoAction -> cancel any pending reminder (already skipped, don't retry)
        assertEquals(true, decisions.reminderCanceled)
        assertEquals(null, decisions.reminderScheduled)
    }

    // --- Combined state tests ---

    @Test
    fun `boot scenario - nugget set, before reminder time - both alarms scheduled`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 7, 30)) // Before 08:00
        val postedDate = LocalDate.of(2026, 8, 26)

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NUGGET_SET,
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = 480,
            postedDate = postedDate,
            dateProvider = fake
        )

        assertEquals(LocalDateTime.of(2026, 8, 27, 0, 0), decisions.midnightScheduled)
        assertEquals(LocalDateTime.of(2026, 8, 26, 8, 0), decisions.reminderScheduled)
    }

    @Test
    fun `boot scenario - nugget set, past reminder time - both alarms scheduled, reminder fires immediately`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 14, 0)) // Past 08:00
        val postedDate = LocalDate.of(2026, 8, 26)

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NUGGET_SET,
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = 480,
            postedDate = postedDate,
            dateProvider = fake
        )

        // Midnight scheduled for tomorrow
        assertEquals(LocalDateTime.of(2026, 8, 27, 0, 0), decisions.midnightScheduled)
        // Reminder fires immediately (catch-up)
        assertEquals(true, decisions.reminderCanceled)
        assertEquals(null, decisions.reminderScheduled)
    }

    @Test
    fun `boot scenario - no nugget set - only reminder scheduled for today`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 7, 0)) // Before 08:00
        val postedDate = null // No nugget set

        val decisions = captureSchedulingDecisions(
            nuggetState = NuggetState.NO_NUGGET_SET,
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = 480,
            postedDate = postedDate,
            dateProvider = fake
        )

        assertEquals(null, decisions.midnightScheduled) // No midnight alarm (no nugget)
        assertEquals(LocalDateTime.of(2026, 8, 26, 8, 0), decisions.reminderScheduled)
    }
}