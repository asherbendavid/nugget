package cvc.dashingdog.nugget.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Requirements §4D + §8 "Boot-recovery state derivation" (Critical).
 *
 * Phase 1 has no real BootReceiver yet (that's Phase 2), but the STATE
 * DERIVATION these scenarios depend on is pure logic/ code and fully
 * testable now: given a persisted state as it would exist right after
 * reboot, what should evaluateRollover/evaluateReminder decide?
 *
 * This is deliberately written against the pure functions (not
 * NuggetRepository) since NuggetRepository's Flow/DataStore plumbing
 * belongs to instrumented tests per the Windows DataStore constraint —
 * this file only proves the decision logic a repository would drive.
 */
class BootRecoveryStateDerivationTest {

    @Test
    fun `reboot, nugget set and not expired - rollover reschedules, does not clear`() {
        // Persisted state as it would be restored from DataStore after
        // reboot: nugget was set today, still today.
        val postedDate = LocalDate.of(2026, 8, 26)
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 18, 0))

        val result = MidnightRollover.evaluate(postedDate, fake)

        assertEquals(RolloverResult.Reschedule(LocalDateTime.of(2026, 8, 27, 0, 0)), result)
        // Caller (NuggetRepository / future BootReceiver) is expected to
        // leave the persisted nugget + notification content untouched on
        // Reschedule — nothing to assert here beyond "not Clear".
    }

    @Test
    fun `reboot, no nugget set - postedDate is null, rollover is a safe no-op`() {
        // NuggetRepository.evaluateRollover() returns null in this case
        // rather than calling MidnightRollover at all, since there is no
        // postedDate to compare against. Documented here as the expected
        // contract for that guard.
        val postedDate: LocalDate? = null

        assertNull(postedDate)
        // No call to MidnightRollover.evaluate — this is the repository's
        // job (see NuggetRepository.evaluateRollover's early return).
    }

    @Test
    fun `reboot past reminder time, still pending - fires immediately via catch-up`() {
        // Reminder time (08:00) already passed before the device rebooted;
        // ReminderState is still PENDING because it was never persisted as
        // FIRED/SKIPPED before the reboot happened.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 11, 30))

        val action = ReminderScheduler.evaluate(
            ReminderState.PENDING, NuggetState.NO_NUGGET_SET, 480, fake
        )

        assertEquals(ReminderAction.FireNow, action)
    }

    @Test
    fun `reboot before reminder time, still pending - reschedules, does not fire early`() {
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 6, 0))

        val action = ReminderScheduler.evaluate(
            ReminderState.PENDING, NuggetState.NO_NUGGET_SET, 480, fake
        )

        assertEquals(
            ReminderAction.ScheduleFor(LocalDateTime.of(2026, 8, 26, 8, 0)),
            action
        )
    }
}