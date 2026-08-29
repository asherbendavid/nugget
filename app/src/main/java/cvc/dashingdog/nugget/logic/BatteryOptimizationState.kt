package cvc.dashingdog.nugget.logic

/**
 * Represents the app's current battery optimization status (Doze whitelist).
 *
 * - WHITELISTED: App is whitelisted from Doze and will not be doze-killed.
 * - NOT_WHITELISTED: App is NOT whitelisted; system may kill alarms during doze.
 * - UNKNOWN: Device is pre-Android 11 (battery optimization query not available),
 *   or state has not been checked yet.
 *
 * Note: Even on devices with this feature, checking whitelist status requires
 * the REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission in the manifest.
 */
enum class BatteryOptimizationState {
    WHITELISTED,
    NOT_WHITELISTED,
    UNKNOWN
}
