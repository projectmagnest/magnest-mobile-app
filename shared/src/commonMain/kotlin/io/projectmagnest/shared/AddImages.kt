package io.projectmagnest.shared

import androidx.compose.runtime.Composable
import io.projectmagnest.saving.ui.SaveInto

/**
 * Opens the phone's photo picker, then the sheet that shared images get too (MOB-LIB-3). `null`: this platform cannot do it yet.
 *
 * @param into the place the user adds from; `null`: the one of the last save is chosen.
 */
@Composable
internal expect fun rememberAddImages(into: SaveInto?): (() -> Unit)?
