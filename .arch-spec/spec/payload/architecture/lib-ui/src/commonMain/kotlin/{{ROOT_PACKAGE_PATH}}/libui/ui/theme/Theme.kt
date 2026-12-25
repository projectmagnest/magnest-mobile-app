package {{ROOT_PACKAGE}}.libui.ui.theme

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
enum class {{THEME_PREFIX}}ThemeMode {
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
        val current: {{THEME_PREFIX}}ThemeMode = parse("{{THEME_MODE}}")

        /** From the spelling of the install answer. An unknown one fails loudly instead of picking a mode. */
        internal fun parse(answer: String): {{THEME_PREFIX}}ThemeMode = when (answer) {
            "light-only" -> LightOnly
            "dark-only" -> DarkOnly
            "light-dark" -> LightDark
            else -> error("Unknown THEME_MODE '$answer'")
        }
    }
}

/**
 * The application theme. Provides the three immutable token holders — [{{THEME_PREFIX}}Colors],
 * [{{THEME_PREFIX}}Typography], [{{THEME_PREFIX}}Dimens] — through CompositionLocals and mirrors colours and
 * typography into a Material 3 [MaterialTheme], so stock components follow the same source of truth.
 *
 * The host wraps its root once; wrap every preview:
 * ```
 * {{THEME_PREFIX}}Theme { OrdersContent(…) }
 * Text(text, color = {{THEME_PREFIX}}Theme.colors.primary, style = {{THEME_PREFIX}}Theme.typography.titleMedium)
 * ```
 */
@Composable
fun {{THEME_PREFIX}}Theme(content: @Composable () -> Unit) {
    val dark = {{THEME_PREFIX}}ThemeMode.current.isDark(systemInDark = isSystemInDarkTheme())
    val colors = remember(dark) { if (dark) dark{{THEME_PREFIX}}Colors() else light{{THEME_PREFIX}}Colors() }
    val fontFamily = {{THEME_PREFIX_LOWER}}FontFamily()
    val typography = remember(fontFamily) { {{THEME_PREFIX_LOWER}}Typography(fontFamily) }
    val dimens = remember { {{THEME_PREFIX}}Dimens() }

    CompositionLocalProvider(
        Local{{THEME_PREFIX}}Colors provides colors,
        Local{{THEME_PREFIX}}Typography provides typography,
        Local{{THEME_PREFIX}}Dimens provides dimens,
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
 * call sites read `{{THEME_PREFIX}}Theme.colors.primary`.
 */
object {{THEME_PREFIX}}Theme {
    val colors: {{THEME_PREFIX}}Colors
        @Composable @ReadOnlyComposable
        get() = Local{{THEME_PREFIX}}Colors.current

    val typography: {{THEME_PREFIX}}Typography
        @Composable @ReadOnlyComposable
        get() = Local{{THEME_PREFIX}}Typography.current

    val dimens: {{THEME_PREFIX}}Dimens
        @Composable @ReadOnlyComposable
        get() = Local{{THEME_PREFIX}}Dimens.current
}
