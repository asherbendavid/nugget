package cvc.dashingdog.nugget.logic

import java.time.LocalDate

/**
 * Per-calendar-day nugget state (requirements §4A).
 *
 * Note: "NuggetOverwritten" from the requirements doc's state table is
 * deliberately NOT represented here as a distinct state. An overwrite is
 * just a second save() call while already NUGGET_SET — same state, new
 * text. Tracking it separately would add a state with no distinct behavior
 * attached to it (MVP keeps no history per §4A notes).
 */
enum class NuggetState {
    NO_NUGGET_SET,
    NUGGET_SET
}

/** Reminder notification state (requirements §4B). */
enum class ReminderState {
    PENDING,
    FIRED,
    SKIPPED
}

/**
 * The full persisted state for "today". This is what NuggetDataStore reads
 * and writes as a single unit (full-state overwrite, not per-field writes —
 * see NuggetRepository design notes).
 *
 * @param postedDate the local date the current nugget was saved on; null
 *   when NO_NUGGET_SET. This is what MidnightRollover compares against
 *   "today" to decide whether to clear — it must be persisted (not derived)
 *   so it survives process death / reboot per §4D.
 */
data class NuggetUiState(
    val nuggetText: String,
    val nuggetState: NuggetState,
    val reminderState: ReminderState,
    val reminderMinutesSinceMidnight: Int,
    val postedDate: LocalDate?
) {
    companion object {
        /** Default state for a fresh install / first-ever launch. */
        fun initial(defaultReminderMinutes: Int = 480 /* 08:00 */) = NuggetUiState(
            nuggetText = "",
            nuggetState = NuggetState.NO_NUGGET_SET,
            reminderState = ReminderState.PENDING,
            reminderMinutesSinceMidnight = defaultReminderMinutes,
            postedDate = null
        )
    }
}