package cvc.dashingdog.nugget.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class MidnightRolloverTest {

    private val postedDate = LocalDate.of(2026, 8, 26)

    @Test
    fun `same day - not yet midnight - reschedules for next midnight`() {
        // Still Aug 26, mid-afternoon. Nothing should clear.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 15, 0))

        val result = MidnightRollover.evaluate(postedDate, fake)

        assertTrue(result is RolloverResult.Reschedule)
        assertEquals(
            LocalDateTime.of(2026, 8, 27, 0, 0),
            (result as RolloverResult.Reschedule).nextMidnight
        )
    }

    @Test
    fun `plus one day - genuinely past midnight - clears`() {
        // Now Aug 27, early morning. postedDate (Aug 26) is in the past.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 27, 6, 0))

        val result = MidnightRollover.evaluate(postedDate, fake)

        assertTrue(result is RolloverResult.Clear)
        assertEquals(
            LocalDateTime.of(2026, 8, 28, 0, 0),
            (result as RolloverResult.Clear).nextMidnight
        )
    }

    @Test
    fun `plus three days - long sleep or reboot gap - clears`() {
        // Simulates device asleep/off for several days, e.g. long battery
        // optimization doze or extended reboot gap.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 29, 10, 30))

        val result = MidnightRollover.evaluate(postedDate, fake)

        assertTrue(result is RolloverResult.Clear)
        assertEquals(
            LocalDateTime.of(2026, 8, 30, 0, 0),
            (result as RolloverResult.Clear).nextMidnight
        )
    }

    @Test
    fun `minus one day - date-line crossed eastbound - reschedules to day after postedDate`() {
        // Device's local date jumped BACKWARD relative to postedDate (e.g.
        // traveled east across the date line, or timezone changed).
        // postedDate must still be treated as "today" until local time
        // genuinely advances past it again.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 25, 12, 0))

        val result = MidnightRollover.evaluate(postedDate, fake)

        assertTrue(result is RolloverResult.Reschedule)
        // Reschedule for midnight of the day AFTER postedDate (Aug 27), NOT
        // relative to the device's regressed current date.
        assertEquals(
            LocalDateTime.of(2026, 8, 27, 0, 0),
            (result as RolloverResult.Reschedule).nextMidnight
        )
    }

    @Test
    fun `exact midnight boundary - currentDate equals postedDate plus one at 00_00_00_000 - clears`() {
        // The exact instant local time ticks over to the next day counts as
        // genuinely past expiry, not "still today".
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 27, 0, 0, 0, 0))

        val result = MidnightRollover.evaluate(postedDate, fake)

        assertTrue(result is RolloverResult.Clear)
    }

    @Test
    fun `one millisecond before midnight boundary - still same day - reschedules`() {
        // One nanosecond short of midnight should NOT clear yet — guards
        // against an off-by-one in the currentDate comparison.
        val fake = FakeDateProvider(LocalDateTime.of(2026, 8, 26, 23, 59, 59, 999_000_000))

        val result = MidnightRollover.evaluate(postedDate, fake)

        assertTrue(result is RolloverResult.Reschedule)
    }
}