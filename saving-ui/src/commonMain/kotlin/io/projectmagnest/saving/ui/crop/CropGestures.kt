package io.projectmagnest.saving.ui.crop

import androidx.compose.ui.Modifier

/** Here a swipe from the side of the screen moves the frame and does not mean "back". */
internal expect fun Modifier.withoutBackGesture(): Modifier
