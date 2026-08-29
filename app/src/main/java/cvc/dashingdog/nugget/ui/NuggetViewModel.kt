package cvc.dashingdog.nugget.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cvc.dashingdog.nugget.data.NuggetRepository
import cvc.dashingdog.nugget.logic.NuggetUiState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch

/**
 * Phase 1 scope: exposes NuggetRepository's state to the UI and handles
 * save requests. No alarm/reminder scheduling triggered from here yet —
 * evaluateRollover()/evaluateReminder() calls are wired in from Phase 2
 * onward once real scheduling exists. For Phase 1, the Activity calls
 * evaluateRollover() once on start (see MainActivity) purely so the
 * in-app state reflects a genuine midnight rollover if the app happens to
 * be open across it — not as a substitute for real alarm-based clearing.
 */
class NuggetViewModel(private val repository: NuggetRepository) : ViewModel() {

    val state: StateFlow<NuggetUiState> = repository.state.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NuggetUiState.initial()
    )

    /**
     * Result of the most recent save attempt, exposed as a one-shot event
     * via a simple nullable var + callback rather than a second StateFlow,
     * since Phase 1 has no other consumer for it. Revisit if Phase 3's
     * yellow-bar UI needs a more robust event stream.
     */
    fun saveNugget(text: String, onResult: (NuggetRepository.SaveResult) -> Unit) {
        viewModelScope.launch {
            val result = repository.saveNugget(text)
            onResult(result)
        }
    }

    /** Called once on Activity start to catch a genuine midnight rollover while the app was open. */
    fun evaluateRolloverOnStart() {
        viewModelScope.launch {
            repository.evaluateRollover()
        }
    }

    /** Called on Activity resume to detect permission/battery-optimization changes made outside the app. */
    fun syncPermissionStates(context: android.content.Context) {
        viewModelScope.launch {
            repository.syncPermissionStates(context)
        }
    }

    /** Called when the user confirms a new reminder time in the settings bottom sheet. */
    fun setReminderTime(context: android.content.Context, minutesSinceMidnight: Int) {
        viewModelScope.launch {
            repository.setReminderTime(context, minutesSinceMidnight)
        }
    }
}