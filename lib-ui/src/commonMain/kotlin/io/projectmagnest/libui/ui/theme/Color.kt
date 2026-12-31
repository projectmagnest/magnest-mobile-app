package io.projectmagnest.libui.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Raw physical palette. Never referenced from UI — screens read the semantic roles on [MagnestColors].
 *
 * The dark values are the design's tokens (`design/tokens.json` in the product documentation; the token name is in the
 * comment). The app is dark only; the light neutrals below belong to the template's light set and have no design yet.
 */
private object Palette {
    val Brand = hexColor("#2BC4D4") // primary
    val OnBrand = hexColor("#04232A") // on-primary
    val BrandOnLight = hexColor("#0E7C88") // primary on a light surface
    val Error = hexColor("#FF7A7A") // danger
    val Success = hexColor("#3DD68C") // success
    val Warning = hexColor("#F5B544") // warning

    val White = Color(0xFFFFFFFF)
    val Black = Color(0xFF000000)
    val Ink = Color(0xFF1C1C1E)
    val InkSecondary = Color(0xFF3C3C43)
    val Grey = Color(0xFF8E8E93)
    val GreyLight = Color(0xFFE5E5EA)
    val GreyLighter = Color(0xFFF2F2F7)
    val Hairline = Color(0xFFD8D8DC)
    val HairlineStrong = Color(0xFFA0A0A6)

    val Night = hexColor("#0B0F1A") // bg
    val NightSurface = hexColor("#121827") // surface
    val NightSurfaceVariant = hexColor("#1A2236") // surface-2
    val NightInk = hexColor("#E9EDF5") // text
    val NightInkSecondary = hexColor("#97A3BD") // text-muted
    val NightInkSecondaryStrong = hexColor("#B4BED3") // text-secondary, so far only in the mockups
    val NightHairline = hexColor("#2A3550") // border
    val NightHairlineStrong = hexColor("#56658A") // border-control
}

/** The design's `-soft` tokens: the full colour at 15%, used as a background with the full colour or text on it. */
private const val SOFT_ALPHA = 0x26 / 255f

/**
 * Parses a `#RRGGBB` string into an opaque [Color]. The palette is rendered from install answers as strings
 * so that any valid answer produces compiling code; a malformed value fails loudly at first use.
 */
internal fun hexColor(hex: String): Color {
    require(hex.length == 7 && hex[0] == '#') { "Expected #RRGGBB, was '$hex'" }
    return Color(0xFF000000 or hex.substring(1).toLong(16))
}

/** Readable content colour on [background]: dark ink on light colours, white on dark ones. */
internal fun contentColorOn(background: Color): Color =
    if (background.luminance() > 0.5f) Palette.Ink else Palette.White

/** The soft tint of a status colour used behind it ("container"). On dark it is translucent, as the design's `-soft` tokens. */
internal fun containerOf(color: Color, dark: Boolean): Color =
    if (dark) color.copy(alpha = SOFT_ALPHA) else lerp(color, Palette.White, 0.88f)

/** Text/icon colour placed on [containerOf]: the full colour on dark, pushed toward the ink on light. */
internal fun onContainerOf(color: Color, dark: Boolean): Color = if (dark) color else lerp(color, Palette.Ink, 0.45f)

/**
 * Semantic colour roles of the design system. Mirrors the Material 3 slots the app uses and adds the roles
 * Material has no slot for (success / warning / info / neutral with their containers, secondary and tertiary
 * text, input roles). Read anywhere below the theme as `MagnestTheme.colors.<role>`.
 *
 * Add a role here before using a new colour in UI; never hardcode `Color(0x…)` in a screen.
 */
@Immutable
data class MagnestColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val neutral: Color,
    val onNeutral: Color,
    val neutralContainer: Color,
    val onNeutralContainer: Color,
    val background: Color,
    val onBackground: Color,
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    val textSecondary: Color,
    /** Between [textSecondary] and the text itself, for icons that stand alone, such as the parts in the bottom bar. */
    val textSecondaryStrong: Color,
    val textTertiary: Color,
    val outline: Color,
    val outlineStrong: Color,
    val inputFill: Color,
    val inputBorder: Color,
    val inputBorderFocus: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val errorBorder: Color,
    val errorText: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val scrim: Color,
    /** Behind an image that fills the screen, and the bars over it. The same in both colour sets: nothing competes with the image. */
    val imageBackdrop: Color,
    val onImageBackdrop: Color,
    val inverseSurface: Color,
    val onInverseSurface: Color,
    val inversePrimary: Color,
    /** The mark of the logo. The name beside it has the colour of text. */
    val brandMark: Color,
    val isLight: Boolean,
)

/** The light colour set — used unless the theme mode is `dark-only`. */
fun lightMagnestColors(): MagnestColors = statusColors(dark = false).copy(
    primary = Palette.Brand,
    onPrimary = Palette.OnBrand,
    neutral = Palette.Grey,
    onNeutral = Palette.White,
    neutralContainer = Palette.GreyLight,
    onNeutralContainer = Palette.Ink,
    background = Palette.GreyLighter,
    onBackground = Palette.Ink,
    surface = Palette.White,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.GreyLight,
    onSurfaceVariant = Palette.InkSecondary,
    textSecondary = Palette.InkSecondary,
    textSecondaryStrong = Palette.InkSecondary,
    textTertiary = Palette.Grey,
    outline = Palette.Hairline,
    outlineStrong = Palette.HairlineStrong,
    inputFill = Palette.GreyLighter,
    inputBorder = Palette.HairlineStrong,
    inputBorderFocus = Palette.Brand,
    scrim = Palette.Ink.copy(alpha = 0.4f),
    brandMark = Palette.Ink,
    isLight = true,
)

/** The dark colour set. Same role names; used when the theme mode is `dark-only` or `light-dark`. */
fun darkMagnestColors(): MagnestColors = statusColors(dark = true).copy(
    primary = Palette.Brand,
    onPrimary = Palette.OnBrand,
    neutral = Palette.NightInkSecondary,
    onNeutral = Palette.Night,
    neutralContainer = Palette.NightSurfaceVariant,
    onNeutralContainer = Palette.NightInk,
    background = Palette.Night,
    onBackground = Palette.NightInk,
    surface = Palette.NightSurface,
    onSurface = Palette.NightInk,
    surfaceVariant = Palette.NightSurfaceVariant,
    onSurfaceVariant = Palette.NightInkSecondary,
    textSecondary = Palette.NightInkSecondary,
    textSecondaryStrong = Palette.NightInkSecondaryStrong,
    textTertiary = Palette.NightInkSecondary,
    outline = Palette.NightHairline,
    outlineStrong = Palette.NightHairlineStrong,
    inputFill = Palette.Night,
    inputBorder = Palette.NightHairlineStrong,
    inputBorderFocus = Palette.Brand,
    scrim = Color.Black.copy(alpha = 0.6f),
    brandMark = Palette.White,
    isLight = false,
)

/** Status roles and the brand containers, derived from the four answered colours. */
private fun statusColors(dark: Boolean): MagnestColors {
    val placeholder = Color.Unspecified
    return MagnestColors(
        primary = placeholder, onPrimary = placeholder,
        primaryContainer = containerOf(Palette.Brand, dark),
        onPrimaryContainer = onContainerOf(Palette.Brand, dark),
        neutral = placeholder, onNeutral = placeholder, neutralContainer = placeholder,
        onNeutralContainer = placeholder,
        background = placeholder, onBackground = placeholder, surface = placeholder, onSurface = placeholder,
        surfaceVariant = placeholder, onSurfaceVariant = placeholder,
        textSecondary = placeholder, textSecondaryStrong = placeholder,
        textTertiary = placeholder, outline = placeholder, outlineStrong = placeholder,
        inputFill = placeholder, inputBorder = placeholder, inputBorderFocus = placeholder,
        error = Palette.Error,
        onError = contentColorOn(Palette.Error),
        errorContainer = containerOf(Palette.Error, dark),
        onErrorContainer = onContainerOf(Palette.Error, dark),
        errorBorder = Palette.Error,
        errorText = Palette.Error,
        success = Palette.Success,
        onSuccess = contentColorOn(Palette.Success),
        successContainer = containerOf(Palette.Success, dark),
        onSuccessContainer = onContainerOf(Palette.Success, dark),
        warning = Palette.Warning,
        onWarning = contentColorOn(Palette.Warning),
        warningContainer = containerOf(Palette.Warning, dark),
        onWarningContainer = onContainerOf(Palette.Warning, dark),
        info = Palette.Brand,
        onInfo = Palette.OnBrand,
        infoContainer = containerOf(Palette.Brand, dark),
        onInfoContainer = onContainerOf(Palette.Brand, dark),
        scrim = placeholder,
        imageBackdrop = Palette.Black,
        onImageBackdrop = Palette.NightInk,
        // Something that must stand out from everything else, such as the message with "Undo".
        inverseSurface = Palette.NightInk,
        onInverseSurface = Palette.NightSurface,
        inversePrimary = Palette.BrandOnLight,
        brandMark = placeholder,
        isLight = !dark,
    )
}

/**
 * Projects the roles onto a Material 3 [ColorScheme], so stock Material components used anywhere are styled
 * from the same source of truth. Extended roles have no slot and are read from [MagnestColors] directly.
 */
fun MagnestColors.toMaterialColorScheme(): ColorScheme {
    val base = if (isLight) lightColorScheme() else darkColorScheme()
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = neutral,
        onSecondary = onNeutral,
        secondaryContainer = neutralContainer,
        onSecondaryContainer = onNeutralContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        outline = outline,
        outlineVariant = outline,
        scrim = scrim,
    )
}

/** No default — a missing provider is a programming error and fails loudly. */
val LocalMagnestColors = staticCompositionLocalOf<MagnestColors> {
    error("No MagnestColors provided. Wrap content in MagnestTheme { }.")
}
