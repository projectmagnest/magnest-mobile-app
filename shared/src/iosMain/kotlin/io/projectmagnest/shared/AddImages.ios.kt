package io.projectmagnest.shared

import androidx.compose.runtime.Composable
import io.projectmagnest.saving.ui.SaveInto

@Composable
internal actual fun rememberAddImages(into: SaveInto?): (() -> Unit)? = null
