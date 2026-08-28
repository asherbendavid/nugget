package cvc.dashingdog.nugget.ui

import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import cvc.dashingdog.nugget.NuggetApplication
import cvc.dashingdog.nugget.R
import cvc.dashingdog.nugget.alarms.AlarmScheduler
import cvc.dashingdog.nugget.data.NuggetRepository
import cvc.dashingdog.nugget.databinding.ActivityMainBinding
import cvc.dashingdog.nugget.logic.NuggetState
import cvc.dashingdog.nugget.logic.SystemDateProvider
import cvc.dashingdog.nugget.notifications.NuggetNotificationManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Phase 1 scope: basic entry UI + real-time persistent notification.
 * No alarms/receivers/boot handling — see NuggetViewModel doc comment.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var notificationManager: NuggetNotificationManager

    private val viewModel: NuggetViewModel by viewModels {
        NuggetViewModelFactory((application as NuggetApplication).repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        notificationManager = NuggetNotificationManager(applicationContext)

        binding.saveButton.setOnClickListener { onSaveClicked() }

        observeState()

        // Catch a genuine midnight rollover if the app happens to be open
        // across it. Not a substitute for Phase 2's real alarm-based clear.
        viewModel.evaluateRolloverOnStart()
    }

    private fun onSaveClicked() {
        val text = binding.nuggetEditText.text?.toString().orEmpty()

        // UI-layer validation (first line of defense per requirements §7).
        // The repository's defensive guard is the second line — see
        // NuggetRepository.saveNugget doc comment.
        if (text.isBlank()) {
            binding.nuggetInputLayout.error = getString(R.string.error_blank)
            return
        }
        if (text.length > NuggetRepository.MAX_NUGGET_LENGTH) {
            binding.nuggetInputLayout.error = getString(R.string.error_too_long)
            return
        }
        binding.nuggetInputLayout.error = null

        viewModel.saveNugget(text) { result ->
            when (result) {
                is NuggetRepository.SaveResult.Success -> {
                    // State flow update (observeState) handles notification +
                    // status text; nothing else to do here.
                }
                is NuggetRepository.SaveResult.RejectedBlank ->
                    binding.nuggetInputLayout.error = getString(R.string.error_blank)
                is NuggetRepository.SaveResult.RejectedTooLong ->
                    binding.nuggetInputLayout.error = getString(R.string.error_too_long)
            }
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { uiState ->
                    when (uiState.nuggetState) {
                        NuggetState.NUGGET_SET -> {
                            notificationManager.show(uiState.nuggetText)
                            binding.statusText.text = getString(R.string.status_nugget_set)
                        }
                        NuggetState.NO_NUGGET_SET -> {
                            notificationManager.clear()
                            binding.statusText.text = getString(R.string.status_no_nugget)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        // Phase 2: verify alarms are scheduled correctly.
        // This catches cases where the app was killed by the OS and alarms were lost,
        // or on first launch after the app is installed.
        lifecycleScope.launch {
            viewModel.state.first().let { uiState ->
                val scheduler = AlarmScheduler(applicationContext)
                scheduler.scheduleIfNeeded(
                    nuggetState = uiState.nuggetState,
                    reminderState = uiState.reminderState,
                    reminderMinutesSinceMidnight = uiState.reminderMinutesSinceMidnight,
                    postedDate = uiState.postedDate,
                    dateProvider = SystemDateProvider()
                )
            }
        }

    }
}