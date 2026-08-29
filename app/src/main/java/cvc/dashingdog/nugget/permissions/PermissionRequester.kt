package cvc.dashingdog.nugget.permissions

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * Manages the runtime permission request flow for POST_NOTIFICATIONS (Android 13+).
 *
 * IMPORTANT: must be constructed in the host Activity's onCreate() (before
 * the Activity reaches STARTED) — ActivityResultLauncher registration is
 * only valid before that point, and this class registers its launcher
 * exactly once at construction time. Once constructed, [requestIfNeeded]
 * is safe to call any number of times (e.g. from onCreate and every
 * onResume) without re-registering.
 *
 * Pre-Android 13 devices: notifications are always allowed, so the result
 * callback fires immediately with true and no system dialog is shown.
 */
class PermissionRequester(private val activity: AppCompatActivity) {

    private var pendingResult: ((granted: Boolean) -> Unit)? = null

    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        pendingResult?.invoke(granted)
        pendingResult = null
    }

    /**
     * Request POST_NOTIFICATIONS permission if needed.
     *
     * - Already granted, or pre-Android 13: calls [onResult] immediately with true.
     * - Not yet granted, Android 13+: shows the system permission dialog.
     * - Permanently denied ("don't ask again"): the system will decline to
     *   show the dialog and silently return false — this is expected and
     *   harmless to call repeatedly (e.g. every onResume).
     */
    fun requestIfNeeded(onResult: (granted: Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult(true)
            return
        }

        if (ContextCompat.checkSelfPermission(
                activity,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            onResult(true)
            return
        }

        pendingResult = onResult
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}