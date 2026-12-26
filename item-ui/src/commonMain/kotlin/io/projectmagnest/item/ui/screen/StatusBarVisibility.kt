package io.projectmagnest.item.ui.screen

import androidx.compose.runtime.Composable

/** Hides the phone's own status bar while this is composed and [isHidden]. */
@Composable
internal expect fun HideStatusBar(isHidden: Boolean)
