package io.projectmagnest.item.ui.screen

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

@Composable
internal actual fun HideStatusBar(isHidden: Boolean) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, isHidden) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (isHidden) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose { controller.show(WindowInsetsCompat.Type.statusBars()) }
    }
}
