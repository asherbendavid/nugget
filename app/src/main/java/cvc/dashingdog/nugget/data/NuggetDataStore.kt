package cvc.dashingdog.nugget.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import cvc.dashingdog.nugget.logic.NuggetState
import cvc.dashingdog.nugget.logic.NuggetUiState
import cvc.dashingdog.nugget.logic.PermissionState
import cvc.dashingdog.nugget.logic.BatteryOptimizationState
import cvc.dashingdog.nugget.logic.ReminderState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * Raw Preferences keys. Enums are stored as .name strings rather than
 * ordinal ints — robust to future reordering/insertion of enum values,
 * worth the handful of extra bytes for a single small preferences file.
 */
private object NuggetKeys {
    val NUGGET_TEXT = stringPreferencesKey("nugget_text")
    val NUGGET_STATE = stringPreferencesKey("nugget_state")
    val REMINDER_STATE = stringPreferencesKey("reminder_state")
    val REMINDER_MINUTES = intPreferencesKey("reminder_minutes")
    // Absence of this key means "no posted date" (NO_NUGGET_SET). Stored as
    // ISO-8601 (e.g. "2026-08-26") when present.
    val POSTED_DATE = stringPreferencesKey("posted_date")

    // Phase 3: permission and battery optimization state caching.
    // Queried on every resume; written when state changes.
    val PERMISSION_STATE = stringPreferencesKey("permission_state")
    val BATTERY_OPT_STATE = stringPreferencesKey("battery_opt_state")
}

/**
 * Thin wrapper around DataStore<Preferences>. Always reads/writes the full
 * NuggetUiState as one unit (see NuggetRepository design notes for why:
 * every write is a complete, valid snapshot — no partial-update bugs
 * possible, which matters more for a solo hobbyist codebase than the small
 * write-efficiency cost).
 *
 * KNOWN CONSTRAINT (Windows dev machine): JVM unit tests that perform
 * multiple sequential writes to a real DataStore<Preferences> object
 * reliably fail due to a Windows-vs-Linux file-handling difference. Any
 * test exercising multiple sequential DataStore writes MUST be an
 * instrumented test (androidTest), not a JVM unit test. This class itself
 * has no logic to unit test in isolation — it's a pure mapping layer.
 */
class NuggetDataStore(private val dataStore: DataStore<Preferences>) {

    val state: Flow<NuggetUiState> = dataStore.data.map { prefs ->
        NuggetUiState(
            nuggetText = prefs[NuggetKeys.NUGGET_TEXT] ?: "",
            nuggetState = prefs[NuggetKeys.NUGGET_STATE]
                ?.let { NuggetState.valueOf(it) }
                ?: NuggetState.NO_NUGGET_SET,
            reminderState = prefs[NuggetKeys.REMINDER_STATE]
                ?.let { ReminderState.valueOf(it) }
                ?: ReminderState.PENDING,
            reminderMinutesSinceMidnight = prefs[NuggetKeys.REMINDER_MINUTES] ?: 480,
            postedDate = prefs[NuggetKeys.POSTED_DATE]?.let { LocalDate.parse(it) },
            permissionState = prefs[NuggetKeys.PERMISSION_STATE]
                ?.let { PermissionState.valueOf(it) }
                ?: PermissionState.UNKNOWN,
            batteryOptimizationState = prefs[NuggetKeys.BATTERY_OPT_STATE]
                ?.let { BatteryOptimizationState.valueOf(it) }
                ?: BatteryOptimizationState.UNKNOWN
        )
    }

    suspend fun save(state: NuggetUiState) {
        dataStore.edit { prefs ->
            prefs[NuggetKeys.NUGGET_TEXT] = state.nuggetText
            prefs[NuggetKeys.NUGGET_STATE] = state.nuggetState.name
            prefs[NuggetKeys.REMINDER_STATE] = state.reminderState.name
            prefs[NuggetKeys.REMINDER_MINUTES] = state.reminderMinutesSinceMidnight
            if (state.postedDate != null) {
                prefs[NuggetKeys.POSTED_DATE] = state.postedDate.toString()
            } else {
                prefs.remove(NuggetKeys.POSTED_DATE)
            }
            prefs[NuggetKeys.PERMISSION_STATE] = state.permissionState.name
            prefs[NuggetKeys.BATTERY_OPT_STATE] = state.batteryOptimizationState.name
        }
    }
}