package io.projectmagnest.item.ui.screen

import androidx.compose.runtime.Composable

/** On iOS the view controller decides, which the shared framework does not have yet: the status bar stays. */
@Composable
internal actual fun HideStatusBar(isHidden: Boolean) = Unit
