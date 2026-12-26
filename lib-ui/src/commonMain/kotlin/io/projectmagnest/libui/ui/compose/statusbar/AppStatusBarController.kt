package io.projectmagnest.libui.ui.compose.statusbar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.LocalLifecycleOwner

/** A trailing icon action in the app bar. With a [label], such as a number, it is a mark that stands out. @param isEnabled `false` greys it out. @param isDestructive the [label] alone, in the colour of errors. */
@Immutable
data class StatusBarAction(
    val icon: ImageVector,
    val contentDescription: String?,
    val label: String? = null,
    val isEnabled: Boolean = true,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * What the current screen wants the host's app bar to show. `null` (see [SetAppStatusBar]) hides the bar; a screen that
 * also draws behind the system bars, such as a launch screen, uses [SetFullBleed] instead.
 *
 * @param close ends what the screen is doing at the moment, such as selecting; it takes the place of the way back.
 *
 * Build it inside `remember(...)` keyed on its inputs, so the bar is not re-applied on every recomposition.
 */
@Immutable
data class AppStatusBarConfig(
    val title: String,
    val subtitle: String? = null,
    val onBack: (() -> Unit)? = null,
    val actions: List<StatusBarAction> = emptyList(),
    val close: StatusBarAction? = null,
)

/**
 * Holds the [AppStatusBarConfig] the host renders above the `NavHost`. Each destination declares its own bar
 * with [SetAppStatusBar] (titles and actions stay screen-owned); the host draws exactly one bar.
 */
@Stable
class AppStatusBarController {
    var config: AppStatusBarConfig? by mutableStateOf(null)
        private set

    /** The current screen draws behind the system bars and takes care of their insets itself. */
    var isFullBleed: Boolean by mutableStateOf(false)
        private set

    fun show(config: AppStatusBarConfig) {
        this.config = config
        isFullBleed = false
    }

    fun hide(fullBleed: Boolean = false) {
        config = null
        isFullBleed = fullBleed
    }
}

/** No default — the host provides it around the `NavHost`. */
val LocalAppStatusBarController = staticCompositionLocalOf<AppStatusBarController> {
    error("AppStatusBarController not provided. Wrap the NavHost with a CompositionLocalProvider.")
}

/**
 * Declares the app bar for the calling destination; `null` hides it on this screen.
 *
 * Applied **only while this destination is RESUMED** (now, if it already is, and on every `ON_RESUME`).
 * navigation-compose keeps at most one entry RESUMED, so during an overlapping transition the screen being
 * left can never be the last writer and strand its bar on the next screen. Nothing is hidden on dispose: the
 * outgoing bar stays through the animation and the incoming screen replaces it — no flicker.
 */
@Composable
fun SetAppStatusBar(config: AppStatusBarConfig?) = ApplyWhileResumed(config) {
    if (config == null) hide() else show(config)
}

/**
 * Declares that the calling destination has no app bar and fills the whole window, system bars included: a launch screen
 * or a branded one. It pads its own content with the inset modifiers where needed. Applied like [SetAppStatusBar], and
 * the next destination's [SetAppStatusBar] ends it, so every destination declares one of the two.
 */
@Composable
fun SetFullBleed() = ApplyWhileResumed(key = Unit) { hide(fullBleed = true) }

@Composable
private fun ApplyWhileResumed(key: Any?, change: AppStatusBarController.() -> Unit) {
    val controller = LocalAppStatusBarController.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, key) {
        fun apply() = controller.change()
        val unregister = lifecycleOwner.lifecycle.onResumed(::apply)
        onDispose { unregister() }
    }
}
