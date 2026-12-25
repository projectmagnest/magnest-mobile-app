package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

private val MarkSize = 28.dp

/** The mark is drawn on a 28-unit grid, as in the mockups. */
private const val MARK_GRID = 28f

/** The provisional logo: a simple mark beside the name. There is no final logo yet. */
@Composable
fun MagnestLogo(modifier: Modifier = Modifier) {
    val frame = MagnestTheme.colors.primary
    val letter = MagnestTheme.colors.onSurface
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall),
    ) {
        Canvas(Modifier.size(MarkSize)) {
            val unit = size.width / MARK_GRID
            val stroke = Stroke(width = 2 * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawRoundRect(frame, Offset(unit, unit), Size(26 * unit, 26 * unit), CornerRadius(8 * unit), stroke)
            val path = Path().apply {
                moveTo(8 * unit, 19 * unit)
                lineTo(8 * unit, 9 * unit)
                lineTo(14 * unit, 15 * unit)
                lineTo(20 * unit, 9 * unit)
                lineTo(20 * unit, 19 * unit)
            }
            drawPath(path, letter, style = stroke)
        }
        // The product's name: the same in every language.
        Text("Magnest", style = MagnestTheme.typography.titleLarge, color = letter)
    }
}

@ReferenceWidthPreview
@Composable
private fun LogoPreview() = MagnestTheme { MagnestLogo() }
