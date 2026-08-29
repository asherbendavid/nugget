package cvc.dashingdog.nugget.logic

/**
 * Represents the runtime state of POST_NOTIFICATIONS permission.
 *
 * - GRANTED: Permission is granted; notifications can be posted.
 * - DENIED: Permission is explicitly denied or revoked; notifications cannot be posted.
 * - UNKNOWN: Device is pre-Android 13 (permission not required), or state has not been checked yet.
 */
enum class PermissionState {
    GRANTED,
    DENIED,
    UNKNOWN
}
