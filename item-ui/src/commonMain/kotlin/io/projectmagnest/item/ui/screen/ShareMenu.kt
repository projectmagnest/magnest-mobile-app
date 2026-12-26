package io.projectmagnest.item.ui.screen

import androidx.compose.runtime.Composable
import io.projectmagnest.item.domain.export.SharedImage

/** Opens the phone's share menu. The app the user chooses may read this one file, and nothing else. */
@Composable
internal expect fun rememberShareMenu(): (SharedImage) -> Unit
