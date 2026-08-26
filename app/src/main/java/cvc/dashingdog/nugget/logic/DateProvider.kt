package cvc.dashingdog.nugget.logic

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Abstraction over "what time is it right now" so that logic/ classes never
 * call LocalDateTime.now() directly. This is what makes MidnightRollover and
 * ReminderScheduler deterministically unit-testable via FakeDateProvider.
 */
interface DateProvider {
    fun now(): LocalDateTime
    fun today(): LocalDate
}

/** Production implementation — real system clock, real default timezone. */
class SystemDateProvider : DateProvider {
    override fun now(): LocalDateTime = LocalDateTime.now()
    override fun today(): LocalDate = LocalDate.now()
}

/**
 * Test double with a settable "current" time. Tests advance it explicitly
 * to simulate midnight rollovers, timezone jumps, reboots, etc. without
 * waiting on real time.
 */
class FakeDateProvider(private var current: LocalDateTime) : DateProvider {
    override fun now(): LocalDateTime = current
    override fun today(): LocalDate = current.toLocalDate()

    fun advanceTo(dateTime: LocalDateTime) {
        current = dateTime
    }
}