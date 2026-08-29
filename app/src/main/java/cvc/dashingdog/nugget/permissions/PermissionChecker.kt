package cvc.dashingdog.nugget.permissions

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import cvc.dashingdog.nugget.logic.PermissionState
import cvc.dashingdog.nugget.logic.BatteryOptimizationState

/**
 * Queries the OS for the current state of notification permissions and
 * battery optimization. No DataStore involvement — this is pure OS state.
 *
 * Call this on resume (or when the app regains focus) to detect if the user
 * has changed permission or battery settings while the app was backgrounded.
 */
class PermissionChecker(private val context: Context) {

    /**
     * Check whether notifications are enabled for this app.
     *
     * Uses NotificationManagerCompat.areNotificationsEnabled() rather than
     * checking the POST_NOTIFICATIONS runtime permission directly: that
     * permission only exists from API 33 (TIRAMISU) onward, but the
     * user-facing "notifications on/off" toggle exists on every Android
     * version this app supports (minSdk 29). areNotificationsEnabled()
     * correctly reflects both — on 33+ it accounts for the runtime
     * permission grant, and on all versions it reflects the app-level
     * notification toggle in system Settings.
     *
     * (Original version of this method special-cased pre-33 devices to
     * always return GRANTED, which meant the check never reflected the
     * real toggle at all on Android 10/11 — caught via on-device testing.)
     */
    fun getNotificationPermissionState(): PermissionState {
        val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        return if (enabled) PermissionState.GRANTED else PermissionState.DENIED
    }

    /**
     * Check if the app is whitelisted from Doze battery optimization.
     *
     * isIgnoringBatteryOptimizations() has been available since API 23
     * (Android 6.0) — well below this project's minSdk of 29, so the
     * version gate here is a defensive floor, not a meaningful cutoff.
     *
     * (Original version of this method gated on API 30/R, which meant the
     * check silently returned UNKNOWN — never NOT_WHITELISTED — on Android
     * 10 devices, API 29. Caught via on-device testing on the Huawei P20 Pro.)
     *
     * Note: REQUEST_IGNORE_BATTERY_OPTIMIZATIONS must be declared in the
     * manifest for this query to behave correctly.
     */
    @SuppressLint("ObsoleteSdkInt")
    fun getBatteryOptimizationState(): BatteryOptimizationState {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val isWhitelisted = try {
                pm.isIgnoringBatteryOptimizations(context.packageName)
            } catch (e: Exception) {
                false
            }
            if (isWhitelisted) BatteryOptimizationState.WHITELISTED
            else BatteryOptimizationState.NOT_WHITELISTED
        } else {
            BatteryOptimizationState.UNKNOWN
        }
    }
}