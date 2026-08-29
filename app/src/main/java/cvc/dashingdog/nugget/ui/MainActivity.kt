package cvc.dashingdog.nugget.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.net.Uri
import android.provider.Settings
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
import cvc.dashingdog.nugget.logic.BatteryOptimizationState
import cvc.dashingdog.nugget.logic.NuggetState
import cvc.dashingdog.nugget.logic.NuggetUiState
import cvc.dashingdog.nugget.logic.PermissionState
import cvc.dashingdog.nugget.logic.SystemDateProvider
import cvc.dashingdog.nugget.notifications.NuggetNotificationManager
import cvc.dashingdog.nugget.permissions.PermissionRequester
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.core.net.toUri

/**
 * Phase 3 adds: permission + battery-optimization request/recheck flow,
 * a persistent non-dismissible yellow warning bar, and the reminder-time
 * settings bottom sheet. See NuggetViewModel doc comment for Phase 1
 * scope notes; alarm scheduling was added in Phase 2.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var notificationManager: NuggetNotificationManager
    private lateinit var permissionRequester: PermissionRequester

    private val viewModel: NuggetViewModel by viewModels {
        NuggetViewModelFactory((application as NuggetApplication).repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        notificationManager = NuggetNotificationManager(applicationContext)

        // Must be constructed here (before STARTED) — see PermissionRequester doc comment.
        permissionRequester = PermissionRequester(this)

        binding.saveButton.setOnClickListener { onSaveClicked() }
        binding.settingsButton.setOnClickListener { onSettingsClicked() }
        binding.warningBarInclude.warningSettingsButton.setOnClickListener { onWarningSettingsClicked() }

        observeState()

        // Catch a genuine midnight rollover if the app happens to be open
        // across it. Not a substitute for Phase 2's real alarm-based clear.
        viewModel.evaluateRolloverOnStart()

        permissionRequester.requestIfNeeded {
            lifecycleScope.launch { viewModel.syncPermissionStates(applicationContext) }
        }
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

    private fun onSettingsClicked() {
        lifecycleScope.launch {
            val currentMinutes = viewModel.state.first().reminderMinutesSinceMidnight
            val sheet = SettingsBottomSheetFragment.newInstance(currentMinutes)
            sheet.onTimeSelected = { minutes ->
                viewModel.setReminderTime(applicationContext, minutes)
            }
            sheet.show(supportFragmentManager, "settings")
        }
    }

    /**
     * Tapping the warning bar's action button. If battery optimization is
     * the (or one of the) active issue(s), prefer the direct system dialog
     * (ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) since it's a single tap
     * for the user rather than navigating Settings manually. Otherwise,
     * open the app's notification settings screen.
     */
    @SuppressLint("BatteryLife")
    private fun onWarningSettingsClicked() {
        lifecycleScope.launch {
            val uiState = viewModel.state.first()
            if (uiState.batteryOptimizationState == BatteryOptimizationState.NOT_WHITELISTED
            ) {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = "package:$packageName".toUri()
                }
                startActivity(intent)
            } else {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                }
                startActivity(intent)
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
                    updateWarningBar(uiState)
                }
            }
        }
    }

    /**
     * Warning bar is intentionally non-dismissible and reflects OS-verified
     * state only (permissionState / batteryOptimizationState), not any
     * in-app "first run" tracking — see Phase 3 requirements discussion.
     */
    private fun updateWarningBar(uiState: NuggetUiState) {
        val notificationsDenied = uiState.permissionState == PermissionState.DENIED
        val batteryNotWhitelisted =
            uiState.batteryOptimizationState == BatteryOptimizationState.NOT_WHITELISTED

        binding.warningBarInclude.warningBar.visibility = if (notificationsDenied || batteryNotWhitelisted) {
            binding.warningBarInclude.warningText.text = when {
                notificationsDenied && batteryNotWhitelisted ->
                    getString(R.string.warning_both_issues)
                notificationsDenied ->
                    getString(R.string.warning_notifications_disabled)
                else ->
                    getString(R.string.warning_battery_optimization_enabled)
            }
            android.view.View.VISIBLE
        } else {
            android.view.View.GONE
        }
    }

    override fun onResume() {
        super.onResume()

        lifecycleScope.launch {
            viewModel.state.first().let { uiState ->
                // Phase 2: verify alarms are scheduled correctly. Catches cases
                // where the app was killed by the OS and alarms were lost, or
                // on first launch after install.
                val scheduler = AlarmScheduler(applicationContext)
                scheduler.scheduleIfNeeded(
                    nuggetState = uiState.nuggetState,
                    reminderState = uiState.reminderState,
                    reminderMinutesSinceMidnight = uiState.reminderMinutesSinceMidnight,
                    postedDate = uiState.postedDate,
                    dateProvider = SystemDateProvider()
                )
            }

            // Phase 3: re-request (harmless no-op if already granted/permanently
            // denied) and always re-sync cached state, so the warning bar
            // reflects changes made via system Settings while backgrounded.
            permissionRequester.requestIfNeeded {
                lifecycleScope.launch { viewModel.syncPermissionStates(applicationContext) }
            }
        }
    }
}