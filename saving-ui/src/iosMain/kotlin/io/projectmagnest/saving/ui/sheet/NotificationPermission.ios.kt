package io.projectmagnest.saving.ui.sheet

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberNotificationQuestion(onAnswered: () -> Unit): () -> Unit = onAnswered
