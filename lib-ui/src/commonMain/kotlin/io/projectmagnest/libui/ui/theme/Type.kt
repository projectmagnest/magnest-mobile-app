package io.projectmagnest.libui.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import io.projectmagnest.libui.resources.Res
import io.projectmagnest.libui.resources.inter_medium
import io.projectmagnest.libui.resources.inter_regular
import io.projectmagnest.libui.resources.inter_semibold
import io.projectmagnest.libui.resources.jetbrains_mono_regular
import io.projectmagnest.libui.resources.space_grotesk_semibold

/** The design's three families: headings, everything else, and addresses or other technical text. */
@Immutable
data class MagnestFontFamilies(val display: FontFamily, val sans: FontFamily, val mono: FontFamily)

/**
 * Space Grotesk, Inter and JetBrains Mono, bundled (their licences are in `composeResources/files/`), so nothing is ever
 * loaded from Google. A composable function and not a value, because shared fonts can only be loaded in composition.
 */
@Composable
internal fun magnestFontFamilies(): MagnestFontFamilies {
    val display = FontFamily(Font(Res.font.space_grotesk_semibold, FontWeight.SemiBold))
    val sans = FontFamily(
        Font(Res.font.inter_regular, FontWeight.Normal),
        Font(Res.font.inter_medium, FontWeight.Medium),
        Font(Res.font.inter_semibold, FontWeight.SemiBold),
    )
    val mono = FontFamily(Font(Res.font.jetbrains_mono_regular, FontWeight.Normal))
    return remember(display, sans, mono) { MagnestFontFamilies(display, sans, mono) }
}

/**
 * Named text styles of the design system. Read as `MagnestTheme.typography.<style>`.
 *
 * The design's styles map to these slots: `display` → [displaySmall], `h1` → [headlineLarge], `h2` → [headlineSmall],
 * `h3` → [titleMedium], `body` → [bodyLarge], `body-sm` → [bodySmall], `label` → [labelMedium], `caption` → [labelSmall],
 * `mono` → [mono]. The mobile mockups add a screen heading ([headlineMedium]), the app bar title ([titleLarge]), button text
 * ([labelLarge], small buttons [titleSmall]), the bottom bar ([labelNavigation]) and message text ([bodyMedium]).
 * Styles carry no colour — text inherits the ambient content colour.
 */
@Immutable
data class MagnestTypography(
    val displayLarge: TextStyle,
    val displayMedium: TextStyle,
    val displaySmall: TextStyle,
    val headlineLarge: TextStyle,
    val headlineMedium: TextStyle,
    val headlineSmall: TextStyle,
    val titleLarge: TextStyle,
    val titleMedium: TextStyle,
    val titleSmall: TextStyle,
    val bodyLarge: TextStyle,
    val bodyMedium: TextStyle,
    val bodySmall: TextStyle,
    val labelLarge: TextStyle,
    val labelMedium: TextStyle,
    val labelSmall: TextStyle,
    /** The name of the selected part in the bottom bar. */
    val labelNavigation: TextStyle,
    /** Addresses and other technical text. */
    val mono: TextStyle,
)

fun magnestTypography(fonts: MagnestFontFamilies): MagnestTypography {
    fun style(size: Int, lineHeight: Int, weight: FontWeight, family: FontFamily = fonts.sans) =
        TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.sp)
    val display = style(40, 48, FontWeight.SemiBold, fonts.display).copy(letterSpacing = (-0.01).em)
    return MagnestTypography(
        displayLarge = display,
        displayMedium = display,
        displaySmall = display,
        headlineLarge = style(32, 40, FontWeight.SemiBold, fonts.display),
        headlineMedium = style(26, 34, FontWeight.SemiBold, fonts.display),
        headlineSmall = style(24, 32, FontWeight.SemiBold, fonts.display),
        titleLarge = style(20, 28, FontWeight.SemiBold, fonts.display),
        titleMedium = style(18, 26, FontWeight.SemiBold),
        titleSmall = style(14, 20, FontWeight.SemiBold),
        bodyLarge = style(15, 22, FontWeight.Normal),
        bodyMedium = style(14, 20, FontWeight.Normal),
        bodySmall = style(13, 18, FontWeight.Normal),
        labelLarge = style(15, 22, FontWeight.SemiBold),
        labelMedium = style(13, 18, FontWeight.SemiBold),
        labelSmall = style(12, 16, FontWeight.Normal),
        labelNavigation = style(15, 20, FontWeight.SemiBold),
        mono = style(13, 20, FontWeight.Normal, fonts.mono),
    )
}

/** Projects the scale onto Material 3 [Typography] so stock components use the same styles. */
fun MagnestTypography.toMaterialTypography(): Typography = Typography(
    displayLarge = displayLarge,
    displayMedium = displayMedium,
    displaySmall = displaySmall,
    headlineLarge = headlineLarge,
    headlineMedium = headlineMedium,
    headlineSmall = headlineSmall,
    titleLarge = titleLarge,
    titleMedium = titleMedium,
    titleSmall = titleSmall,
    bodyLarge = bodyLarge,
    bodyMedium = bodyMedium,
    bodySmall = bodySmall,
    labelLarge = labelLarge,
    labelMedium = labelMedium,
    labelSmall = labelSmall,
)

/** No default — a missing provider is a programming error and fails loudly. */
val LocalMagnestTypography = staticCompositionLocalOf<MagnestTypography> {
    error("No MagnestTypography provided. Wrap content in MagnestTheme { }.")
}
