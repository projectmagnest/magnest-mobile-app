package io.projectmagnest.saving.ui.sheet

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable

/** If they are allowed already, Android answers without showing anything. */
@Composable
internal actual fun rememberNotificationQuestion(onAnswered: () -> Unit): () -> Unit {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return onAnswered
    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswered() }
    return { question.launch(Manifest.permission.POST_NOTIFICATIONS) }
}
