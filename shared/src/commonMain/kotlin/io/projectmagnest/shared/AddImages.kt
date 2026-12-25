package io.projectmagnest.shared

import androidx.compose.runtime.Composable

/** Opens the phone's photo picker, then the sheet that shared images get too (MOB-LIB-3). `null`: this platform cannot do it yet. */
@Composable
internal expect fun rememberAddImages(): (() -> Unit)?
