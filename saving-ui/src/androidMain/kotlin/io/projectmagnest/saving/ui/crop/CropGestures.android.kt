package io.projectmagnest.saving.ui.crop

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Modifier

internal actual fun Modifier.withoutBackGesture(): Modifier = systemGestureExclusion()
