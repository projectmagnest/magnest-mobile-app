package io.projectmagnest.libui.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember

/**
 * Which colour sets the app has. The one in use is chosen at install (`THEME_MODE`) and read from [current].
 *
 * Token names are the same in every mode. Dynamic (wallpaper) colour is not used in any of them.
 */
enum class MagnestThemeMode {
    /** One light set (`light-only`, the default); the app looks the same whatever the system setting is. */
    LightOnly,

    /** One dark set (`dark-only`); the system setting is ignored here too. */
    DarkOnly,

    /** Follows the system setting (`light-dark`). */
    LightDark,
    ;

    /** Whether the dark set is used while the system is ([systemInDark]) or is not in dark mode. */
    fun isDark(systemInDark: Boolean): Boolean = when (this) {
        LightOnly -> false
        DarkOnly -> true
        LightDark -> systemInDark
    }

    companion object {
        val current: MagnestThemeMode = parse("dark-only")

        /** From the spelling of the install answer. An unknown one fails loudly instead of picking a mode. */
        internal fun parse(answer: String): MagnestThemeMode = when (answer) {
            "light-only" -> LightOnly
            "dark-only" -> DarkOnly
            "light-dark" -> LightDark
            else -> error("Unknown THEME_MODE '$answer'")
        }
    }
}

/**
 * The application theme. Provides the three immutable token holders — [MagnestColors],
 * [MagnestTypography], [MagnestDimens] — through CompositionLocals and mirrors colours and
 * typography into a Material 3 [MaterialTheme], so stock components follow the same source of truth.
 *
 * The host wraps its root once; wrap every preview:
 * ```
 * MagnestTheme { OrdersContent(…) }
 * Text(text, color = MagnestTheme.colors.primary, style = MagnestTheme.typography.titleMedium)
 * ```
 */
@Composable
fun MagnestTheme(content: @Composable () -> Unit) {
    val dark = MagnestThemeMode.current.isDark(systemInDark = isSystemInDarkTheme())
    val colors = remember(dark) { if (dark) darkMagnestColors() else lightMagnestColors() }
    val fontFamily = magnestFontFamily()
    val typography = remember(fontFamily) { magnestTypography(fontFamily) }
    val dimens = remember { MagnestDimens() }

    CompositionLocalProvider(
        LocalMagnestColors provides colors,
        LocalMagnestTypography provides typography,
        LocalMagnestDimens provides dimens,
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterialColorScheme(),
            typography = typography.toMaterialTypography(),
            content = content,
        )
    }
}

/**
 * Token accessor. Shares the theme function's name on purpose (a function and an object may coexist), so
 * call sites read `MagnestTheme.colors.primary`.
 */
object MagnestTheme {
    val colors: MagnestColors
        @Composable @ReadOnlyComposable
        get() = LocalMagnestColors.current

    val typography: MagnestTypography
        @Composable @ReadOnlyComposable
        get() = LocalMagnestTypography.current

    val dimens: MagnestDimens
        @Composable @ReadOnlyComposable
        get() = LocalMagnestDimens.current
}
