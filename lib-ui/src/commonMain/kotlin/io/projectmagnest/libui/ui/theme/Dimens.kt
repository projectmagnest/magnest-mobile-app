package io.projectmagnest.libui.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spacing, sizing and radius tokens. Read as `MagnestTheme.dimens.<token>`; never write a magic `.dp`
 * in a screen.
 *
 * Two tokens with the same value today stay two tokens when they mean different things ([screenEdge] is the
 * gutter, [spaceRegular] a gap) so either can move without dragging the other along. Add the design's
 * off-scale steps here as named tokens when it uses them.
 */
@Immutable
data class MagnestDimens(
    // Spacing scale (4dp base)
    val spaceTiny: Dp = 4.dp,
    val spaceSmall: Dp = 8.dp,
    val spaceMedium: Dp = 12.dp,
    val spaceRegular: Dp = 16.dp,
    val spaceLarge: Dp = 24.dp,
    val spaceXLarge: Dp = 32.dp,
    val spaceXXLarge: Dp = 48.dp,
    // Semantic layout aliases
    val screenEdge: Dp = 20.dp,
    val itemSpacing: Dp = 12.dp,
    val contentSpacing: Dp = 8.dp,
    // Radius scale — build every RoundedCornerShape from these
    val radiusSmall: Dp = 6.dp,
    val radiusMedium: Dp = 10.dp,
    /** Images in a grid. */
    val radiusImage: Dp = 12.dp,
    val radiusLarge: Dp = 16.dp,
    val radiusXLarge: Dp = 16.dp,
    /** The top corners of the bottom bar. Content lies behind them, see `LocalBottomOverlap`. */
    val radiusPanel: Dp = 28.dp,
    // Component metrics
    val borderWidth: Dp = 1.dp,
    val borderWidthEmphasis: Dp = 2.dp,
    val buttonHeightSmall: Dp = 36.dp,
    val buttonHeight: Dp = 44.dp,
    val buttonHeightLarge: Dp = 56.dp,
    val inputHeight: Dp = 48.dp,
    val appBarHeight: Dp = 56.dp,
    val iconSize: Dp = 24.dp,
    val iconSizeMedium: Dp = 22.dp,
    val iconSizeSmall: Dp = 18.dp,
    val iconSizeTiny: Dp = 14.dp,
    val touchTarget: Dp = 48.dp,
    /** Above the parts in the bottom bar. */
    val bottomBarTop: Dp = 14.dp,
    /** The parts in the bottom bar never lie further apart than this, however wide the screen is. */
    val bottomBarMaxWidth: Dp = 480.dp,
    /** The round-cornered button that floats above a list. */
    val floatingButton: Dp = 56.dp,
    /** A small picture that stands for an image in a sheet or a list. */
    val thumbnail: Dp = 64.dp,
    /** One picture in a row of several, with room for a word on it. */
    val thumbnailInRow: Dp = 76.dp,
    /** The round picture of an empty screen. */
    val stateIcon: Dp = 72.dp,
    /** The most a list inside a sheet takes; it scrolls by itself. Half a row shows that there is more. */
    val listInSheet: Dp = 216.dp,
)

/** No default — a missing provider is a programming error and fails loudly. */
val LocalMagnestDimens = staticCompositionLocalOf<MagnestDimens> {
    error("No MagnestDimens provided. Wrap content in MagnestTheme { }.")
}
