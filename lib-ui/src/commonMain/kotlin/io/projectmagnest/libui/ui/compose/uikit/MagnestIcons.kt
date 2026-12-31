// Path data reads as drawing commands, several per line (one stroke segment per line); splitting every
// statement onto its own line would make the icon shapes unreadable.
@file:Suppress("ktlint:standard:statement-wrapping")

package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * The glyphs the base kit and the host chrome need, as project-local stroke [ImageVector]s (24×24 grid,
 * 2-unit round strokes). Defined in code so the kit carries no icon-library dependency; tint them at the call
 * site (`Icon(imageVector, tint = …)`).
 *
 * Add the design's icon set here (or as vector drawables) as screens need it.
 */
object MagnestIcons {
    val ArrowBack: ImageVector = strokeIcon("ArrowBack") {
        moveTo(19f, 12f); lineTo(5f, 12f)
        moveTo(12f, 19f); lineTo(5f, 12f); lineTo(12f, 5f)
    }

    val Close: ImageVector = strokeIcon("Close") {
        moveTo(18f, 6f); lineTo(6f, 18f)
        moveTo(6f, 6f); lineTo(18f, 18f)
    }

    val Menu: ImageVector = strokeIcon("Menu") {
        moveTo(3f, 6f); lineTo(21f, 6f)
        moveTo(3f, 12f); lineTo(21f, 12f)
        moveTo(3f, 18f); lineTo(21f, 18f)
    }

    val Refresh: ImageVector = strokeIcon("Refresh") {
        moveTo(20f, 8f)
        curveTo(18.4f, 5.1f, 15.4f, 3.5f, 12f, 3.5f)
        curveTo(8.4f, 3.5f, 5.3f, 5.6f, 3.9f, 8.5f)
        moveTo(4f, 3.5f); lineTo(3.9f, 8.5f); lineTo(8.9f, 8.6f)
        moveTo(4f, 16f)
        curveTo(5.6f, 18.9f, 8.6f, 20.5f, 12f, 20.5f)
        curveTo(15.6f, 20.5f, 18.7f, 18.4f, 20.1f, 15.5f)
        moveTo(20f, 20.5f); lineTo(20.1f, 15.5f); lineTo(15.1f, 15.4f)
    }

    val AlertTriangle: ImageVector = strokeIcon("AlertTriangle") {
        moveTo(10.3f, 3.9f); lineTo(1.8f, 18f)
        curveTo(1.4f, 18.8f, 2f, 20f, 3f, 20f); lineTo(21f, 20f)
        curveTo(22f, 20f, 22.6f, 18.8f, 22.2f, 18f); lineTo(13.7f, 3.9f)
        curveTo(13f, 2.7f, 11f, 2.7f, 10.3f, 3.9f); close()
        moveTo(12f, 9f); lineTo(12f, 13f)
        moveTo(12f, 17f); lineTo(12.01f, 17f)
    }

    val CheckCircle: ImageVector = strokeIcon("CheckCircle") {
        circle(12f, 12f, 10f)
        moveTo(8f, 12f); lineTo(11f, 15f); lineTo(16f, 9f)
    }

    val Plus: ImageVector = strokeIcon("Plus") {
        moveTo(12f, 5f); lineTo(12f, 19f)
        moveTo(5f, 12f); lineTo(19f, 12f)
    }

    val Crop: ImageVector = strokeIcon("Crop") {
        moveTo(6f, 2f); lineTo(6f, 16f); arcToRelative(2f, 2f, 0f, false, false, 2f, 2f); lineTo(22f, 18f)
        moveTo(18f, 22f); lineTo(18f, 8f); arcToRelative(2f, 2f, 0f, false, false, -2f, -2f); lineTo(2f, 6f)
    }

    val Undo: ImageVector = strokeIcon("Undo") {
        moveTo(9f, 14f); lineTo(4f, 9f); lineTo(9f, 4f)
        moveTo(4f, 9f); lineTo(15f, 9f); arcToRelative(5f, 5f, 0f, false, true, 0f, 10f); lineTo(12f, 19f)
    }

    /** An image on its way to the server. */
    val ArrowUp: ImageVector = strokeIcon("ArrowUp") {
        moveTo(12f, 19f); lineTo(12f, 5f)
        moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f)
    }

    /** To another app. */
    val Share: ImageVector = strokeIcon("Share") {
        circle(18f, 5f, 3f)
        circle(6f, 12f, 3f)
        circle(18f, 19f, 3f)
        moveTo(8.6f, 13.5f); lineTo(15.4f, 17.5f)
        moveTo(15.4f, 6.5f); lineTo(8.6f, 10.5f)
    }

    /** From the server to the phone. */
    val Download: ImageVector = strokeIcon("Download") {
        moveTo(21f, 15f); lineTo(21f, 19f); arcToRelative(2f, 2f, 0f, false, true, -2f, 2f); lineTo(5f, 21f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f); lineTo(3f, 15f)
        moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f)
        moveTo(12f, 15f); lineTo(12f, 3f)
    }

    /** The menu of one entry in a list. */
    val More: ImageVector = strokeIcon("More") {
        circle(5f, 12f, 1f)
        circle(12f, 12f, 1f)
        circle(19f, 12f, 1f)
    }

    val Edit: ImageVector = strokeIcon("Edit") {
        moveTo(17f, 3f); lineTo(21f, 7f); lineTo(8f, 20f); lineTo(3f, 21f); lineTo(4f, 16f); close()
        moveTo(14f, 6f); lineTo(18f, 10f)
    }

    val Trash: ImageVector = strokeIcon("Trash") {
        moveTo(3f, 6f); lineTo(21f, 6f)
        moveTo(8f, 6f); lineTo(8f, 3f); lineTo(16f, 3f); lineTo(16f, 6f)
        moveTo(5.5f, 6f); lineTo(6.5f, 21f); lineTo(17.5f, 21f); lineTo(18.5f, 6f)
        moveTo(10f, 11f); lineTo(10f, 16.5f)
        moveTo(14f, 11f); lineTo(14f, 16.5f)
    }

    val FolderMinus: ImageVector = strokeIcon("FolderMinus") {
        moveTo(3f, 6.5f)
        curveTo(3f, 5.7f, 3.7f, 5f, 4.5f, 5f); lineTo(9f, 5f); lineTo(11f, 7.5f); lineTo(19.5f, 7.5f)
        curveTo(20.3f, 7.5f, 21f, 8.2f, 21f, 9f); lineTo(21f, 17.5f)
        curveTo(21f, 18.3f, 20.3f, 19f, 19.5f, 19f); lineTo(4.5f, 19f)
        curveTo(3.7f, 19f, 3f, 18.3f, 3f, 17.5f); close()
        moveTo(9f, 13.2f); lineTo(15f, 13.2f)
    }

    /** One part of a collection: two shelves, the lower one with things on it. */
    val Section: ImageVector = strokeIcon("Section") {
        roundedSquare(3.5f, 3.5f, size = 17f, r = 2.5f)
        moveTo(3.5f, 10f); lineTo(20.5f, 10f)
        moveTo(12f, 10f); lineTo(12f, 20.5f)
    }

    val Eye: ImageVector = strokeIcon("Eye") {
        moveTo(3f, 12f); curveTo(3f, 12f, 7f, 6f, 12f, 6f); curveTo(17f, 6f, 21f, 12f, 21f, 12f)
        curveTo(21f, 12f, 17f, 18f, 12f, 18f); curveTo(7f, 18f, 3f, 12f, 3f, 12f); close()
        moveTo(15f, 12f); curveTo(15f, 13.66f, 13.66f, 15f, 12f, 15f); curveTo(10.34f, 15f, 9f, 13.66f, 9f, 12f)
        curveTo(9f, 10.34f, 10.34f, 9f, 12f, 9f); curveTo(13.66f, 9f, 15f, 10.34f, 15f, 12f); close()
    }

    /** Hidden from the library. */
    val EyeOff: ImageVector = strokeIcon("EyeOff") {
        moveTo(3f, 3f); lineTo(21f, 21f)
        moveTo(10.6f, 6.1f); curveTo(11.06f, 6.03f, 11.53f, 6f, 12f, 6f); curveTo(17f, 6f, 21f, 12f, 21f, 12f)
        curveTo(20.13f, 13.26f, 19.12f, 14.4f, 18f, 15.4f)
        moveTo(6.6f, 6.6f); curveTo(4.3f, 8.1f, 3f, 12f, 3f, 12f); curveTo(3f, 12f, 7f, 18f, 12f, 18f)
        curveTo(13.55f, 18f, 15.07f, 17.62f, 16.4f, 16.9f)
        moveTo(9.9f, 9.9f); curveTo(8.74f, 11.06f, 8.74f, 12.94f, 9.9f, 14.1f); curveTo(11.06f, 15.26f, 12.94f, 15.26f, 14.1f, 14.1f)
    }

    /** Something opens below. */
    val ChevronDown: ImageVector = strokeIcon("ChevronDown") {
        moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
    }

    val Check: ImageVector = strokeIcon("Check") {
        moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f)
    }

    /** To tick several. */
    val CheckSquare: ImageVector = strokeIcon("CheckSquare") {
        roundedSquare(3.5f, 3.5f, size = 17f, r = 2.5f)
        moveTo(8f, 12f); lineTo(11f, 15f); lineTo(16f, 9f)
    }

    /** Four corners that point inwards. */
    val Compress: ImageVector = strokeIcon("Compress") {
        moveTo(9f, 3.5f); lineTo(9f, 9f); lineTo(3.5f, 9f)
        moveTo(15f, 3.5f); lineTo(15f, 9f); lineTo(20.5f, 9f)
        moveTo(9f, 20.5f); lineTo(9f, 15f); lineTo(3.5f, 15f)
        moveTo(15f, 20.5f); lineTo(15f, 15f); lineTo(20.5f, 15f)
    }

    val Info: ImageVector = strokeIcon("Info") {
        circle(12f, 12f, 10f)
        moveTo(12f, 16f); lineTo(12f, 12f)
        moveTo(12f, 8f); lineTo(12.01f, 8f)
    }

    val ErrorCircle: ImageVector = strokeIcon("ErrorCircle") {
        circle(12f, 12f, 10f)
        moveTo(15f, 9f); lineTo(9f, 15f)
        moveTo(9f, 9f); lineTo(15f, 15f)
    }

    val Home: ImageVector = strokeIcon("Home") {
        moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f)
        moveTo(6f, 9.5f); lineTo(6f, 20f); lineTo(18f, 20f); lineTo(18f, 9.5f)
        moveTo(10f, 20f); lineTo(10f, 15f); lineTo(14f, 15f); lineTo(14f, 20f)
    }

    val Grid: ImageVector = strokeIcon("Grid") {
        for (x in listOf(4f, 13f)) for (y in listOf(4f, 13f)) roundedSquare(x, y, size = 7f, r = 1.5f)
    }

    val Folder: ImageVector = strokeIcon("Folder") {
        moveTo(3f, 6.5f)
        curveTo(3f, 5.7f, 3.7f, 5f, 4.5f, 5f); lineTo(9f, 5f); lineTo(11f, 7.5f); lineTo(19.5f, 7.5f)
        curveTo(20.3f, 7.5f, 21f, 8.2f, 21f, 9f); lineTo(21f, 17.5f)
        curveTo(21f, 18.3f, 20.3f, 19f, 19.5f, 19f); lineTo(4.5f, 19f)
        curveTo(3.7f, 19f, 3f, 18.3f, 3f, 17.5f); close()
    }

    val Settings: ImageVector = strokeIcon("Settings") {
        circle(12f, 12f, 3f)
        moveTo(12f, 3f); lineTo(12f, 6f)
        moveTo(12f, 18f); lineTo(12f, 21f)
        moveTo(3f, 12f); lineTo(6f, 12f)
        moveTo(18f, 12f); lineTo(21f, 12f)
        moveTo(5.6f, 5.6f); lineTo(7.7f, 7.7f)
        moveTo(16.3f, 16.3f); lineTo(18.4f, 18.4f)
        moveTo(5.6f, 18.4f); lineTo(7.7f, 16.3f)
        moveTo(16.3f, 7.7f); lineTo(18.4f, 5.6f)
    }

    val Lock: ImageVector = strokeIcon("Lock") {
        moveTo(7f, 11f); lineTo(17f, 11f); lineTo(19f, 13f); lineTo(19f, 18f); lineTo(17f, 20f)
        lineTo(7f, 20f); lineTo(5f, 18f); lineTo(5f, 13f); close()
        moveTo(8f, 11f); lineTo(8f, 8f)
        arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 16f, y1 = 8f); lineTo(16f, 11f)
    }

    val Shield: ImageVector = strokeIcon("Shield") {
        moveTo(12f, 3f); lineTo(19f, 7f); lineTo(19f, 12f)
        curveTo(19f, 16f, 16f, 19f, 12f, 21f)
        curveTo(8f, 19f, 5f, 16f, 5f, 12f); lineTo(5f, 7f); close()
    }

    val Wifi: ImageVector = strokeIcon("Wifi") {
        moveTo(2f, 9f); arcTo(15f, 15f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 22f, y1 = 9f)
        moveTo(5f, 12.5f); arcTo(10f, 10f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 19f, y1 = 12.5f)
        moveTo(8.5f, 16f); arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 15.5f, y1 = 16f)
        moveTo(12f, 19.5f); lineTo(12.01f, 19.5f)
    }
}

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = cx + r, y1 = cy)
    arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = cx - r, y1 = cy)
    close()
}

private fun PathBuilder.roundedSquare(x: Float, y: Float, size: Float, r: Float) {
    fun corner(toX: Float, toY: Float) = arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = toX, y1 = toY)
    moveTo(x + r, y)
    lineTo(x + size - r, y); corner(x + size, y + r)
    lineTo(x + size, y + size - r); corner(x + size - r, y + size)
    lineTo(x + r, y + size); corner(x, y + size - r)
    lineTo(x, y + r); corner(x + r, y)
    close()
}

private fun strokeIcon(name: String, pathBuilder: PathBuilder.() -> Unit): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = pathBuilder,
    )
}.build()
