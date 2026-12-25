package io.projectmagnest.saving.ui.sheet

import androidx.compose.runtime.Composable

/** Shows the phone's question whether the app may show notifications; where there is none, [onAnswered] is called at once. */
@Composable
internal expect fun rememberNotificationQuestion(onAnswered: () -> Unit): () -> Unit
