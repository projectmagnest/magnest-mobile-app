package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestDimens
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** Short and calm, and a little longer than the screens take to fade. */
private const val CHANGE_MILLIS = 200

/** One main part of the app. [label] is its name: seen on the selected part, and read out by screen readers on every one. */
@Immutable
data class BottomBarItem(val label: String, val icon: ImageVector, val isSelected: Boolean, val onClick: () -> Unit)

/**
 * The bar with the main parts of the app: the selected one is a pill with its name, the others are round buttons. It takes any number of
 * them; [BottomBarFit] says what gives way on a narrow screen or with large text.
 *
 * The host draws it once, below the `NavHost`, and lets it lie over the content by `dimens.radiusPanel`, so that content shows behind the
 * rounded corners (see [LocalBottomOverlap]). It keeps clear of the system's bar itself.
 */
@Composable
fun MagnestBottomBar(items: List<BottomBarItem>, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    val shape = RoundedCornerShape(topStart = dimens.radiusPanel, topEnd = dimens.radiusPanel)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MagnestTheme.colors.background)
            .topLine(MagnestTheme.colors.outline, dimens.borderWidth, dimens.radiusPanel)
            // A tap beside a part must not open what lies behind the bar.
            .pointerInput(Unit) {}
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))
            // Some phones have nothing at the bottom: the parts still keep a distance from the edge of the screen.
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).union(WindowInsets(bottom = dimens.screenEdge)))
            .padding(top = dimens.bottomBarTop),
    ) {
        val style = MagnestTheme.typography.labelNavigation
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val names = items.map { it.label }
        val labels = remember(names, style, density, measurer) {
            names.map { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
        }
        val sizes = remember(density, dimens) { density.bottomBarSizes(dimens) }
        val fit = remember(constraints.maxWidth, labels, sizes) { BottomBarFit.of(constraints.maxWidth, labels, sizes) }
        // Read only while measuring and in the part itself. A tap in between goes on from where the parts are.
        val progress = items.map { item ->
            key(item.label) { animateFloatAsState(if (item.isSelected) 1f else 0f, tween(CHANGE_MILLIS), label = "part") }
        }
        Layout(
            content = { items.forEachIndexed { index, item -> Part(item, progress[index]::value, fit, fit.labels[index]) } },
            modifier = Modifier.fillMaxWidth().selectableGroup(),
        ) { measurables, constraints ->
            val slots = fit.slots(progress.map { it.value })
            val parts = measurables.mapIndexed { index, part -> part.measure(Constraints.fixed(slots[index].width, sizes.circle)) }
            layout(constraints.maxWidth, sizes.circle) {
                parts.forEachIndexed { index, part -> part.placeRelative(slots[index].x, 0) }
            }
        }
    }
}

/** @param currentProgress from 0, a circle, to 1, the pill. */
@Composable
private fun Part(item: BottomBarItem, currentProgress: () -> Float, fit: BottomBarFit, labelWidth: Int) {
    val progress = currentProgress()
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val contentColor = lerp(colors.textSecondaryStrong, colors.onPrimary, progress)
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Layout(
            content = {
                Icon(item.icon, contentDescription = null, Modifier.size(dimens.iconSizeMedium))
                if (progress > 0f) {
                    Text(
                        text = item.label,
                        style = MagnestTheme.typography.labelNavigation,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // The part itself has the name, always in full.
                        modifier = Modifier.graphicsLayer { alpha = progress }.clearAndSetSemantics {},
                    )
                }
            },
            modifier = Modifier
                .clip(CircleShape)
                .background(lerp(colors.surfaceVariant, colors.primary, progress))
                .selectable(selected = item.isSelected, role = Role.Tab, onClick = item.onClick)
                .semantics { contentDescription = item.label },
        ) { measurables, constraints ->
            val icon = measurables.first().measure(Constraints())
            // At its final width from the start: the growing pill uncovers it.
            val label = measurables.getOrNull(1)?.measure(Constraints.fixedWidth(labelWidth))
            layout(constraints.maxWidth, constraints.maxHeight) {
                val start = fit.iconStart(progress)
                icon.placeRelative(start, (constraints.maxHeight - icon.height) / 2)
                label?.placeRelative(start + icon.width + dimens.spaceSmall.roundToPx(), (constraints.maxHeight - label.height) / 2)
            }
        }
    }
}

private fun Density.bottomBarSizes(dimens: MagnestDimens) = BottomBarSizes(
    circle = dimens.touchTarget.roundToPx(),
    icon = dimens.iconSizeMedium.roundToPx(),
    iconToLabel = dimens.spaceSmall.roundToPx(),
    edge = dimens.screenEdge.roundToPx(),
    minEdge = dimens.spaceSmall.roundToPx(),
    pillStart = dimens.spaceRegular.roundToPx(),
    pillEnd = dimens.screenEdge.roundToPx(),
    minPillSide = dimens.spaceMedium.roundToPx(),
    minGap = dimens.spaceTiny.roundToPx(),
    maxRow = dimens.bottomBarMaxWidth.roundToPx(),
)

/** A line along the top that follows the rounded corners. */
private fun Modifier.topLine(color: Color, width: Dp, radius: Dp): Modifier = drawWithContent {
    drawContent()
    val line = width.toPx()
    val half = line / 2
    val corner = radius.toPx()
    val turn = 2 * corner - line
    val path = Path().apply {
        moveTo(half, corner)
        arcTo(Rect(Offset(half, half), Size(turn, turn)), 180f, 90f, forceMoveTo = false)
        lineTo(size.width - corner, half)
        arcTo(Rect(Offset(size.width - half - turn, half), Size(turn, turn)), 270f, 90f, forceMoveTo = false)
    }
    drawPath(path, color, style = Stroke(line))
}

private val PreviewParts = listOf("Home" to MagnestIcons.Home, "Library" to MagnestIcons.Grid, "Collections" to MagnestIcons.Folder) +
    ("Settings" to MagnestIcons.Settings)

@Composable
private fun PreviewBar(selected: String) = MagnestTheme {
    MagnestBottomBar(PreviewParts.map { (label, icon) -> BottomBarItem(label, icon, isSelected = label == selected) {} })
}

@ReferenceWidthPreview
@Composable
private fun MagnestBottomBarHomePreview() = PreviewBar("Home")

@ReferenceWidthPreview
@Composable
private fun MagnestBottomBarLibraryPreview() = PreviewBar("Library")

@ReferenceWidthPreview
@Composable
private fun MagnestBottomBarCollectionsPreview() = PreviewBar("Collections")

@ReferenceWidthPreview
@Composable
private fun MagnestBottomBarSettingsPreview() = PreviewBar("Settings")

/** All parts on the narrowest screen: everything fits, and the name is not shortened. */
@Preview(name = "Four parts, 320 dp", showBackground = true, widthDp = 320)
@Composable
private fun MagnestBottomBarFourPartsPreview() = PreviewBar("Collections")

@Preview(name = "Largest text", showBackground = true, widthDp = 320, fontScale = 2f)
@Composable
private fun MagnestBottomBarLargeTextPreview() = PreviewBar("Collections")

@Preview(name = "Wide screen", showBackground = true, widthDp = 840)
@Composable
private fun MagnestBottomBarWidePreview() = PreviewBar("Collections")
