package id.temankontrol.app.core.designsystem.component

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Displays a concise Material 3 snackbar that automatically dismisses after [durationMillis]
 * (default 2 seconds) instead of Material 3's 4-second SnackbarDuration.Short.
 */
suspend fun SnackbarHostState.showBriefSnackbar(
    message: String,
    actionLabel: String? = null,
    durationMillis: Long = 2_000L
): SnackbarResult = coroutineScope {
    currentSnackbarData?.dismiss()
    val dismissJob = launch {
        delay(durationMillis)
        currentSnackbarData?.dismiss()
    }
    try {
        showSnackbar(
            message = message,
            actionLabel = actionLabel,
            duration = SnackbarDuration.Indefinite
        )
    } finally {
        dismissJob.cancel()
    }
}
