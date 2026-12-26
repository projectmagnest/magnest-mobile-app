package io.projectmagnest.item.ui.screen

import androidx.compose.runtime.Composable
import io.projectmagnest.item.domain.export.SharedImage

/** Not on iOS yet. */
@Composable
internal actual fun rememberShareMenu(): (SharedImage) -> Unit = {}
