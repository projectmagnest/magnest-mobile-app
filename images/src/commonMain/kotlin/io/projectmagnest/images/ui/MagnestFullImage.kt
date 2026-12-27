package io.projectmagnest.images.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.ZoomableContentLocation
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import kotlin.math.max
import kotlin.math.min

enum class FullImageState {
    /** Nothing to see yet. */
    Loading,

    /** The small preview, until the large one is there. */
    Small,

    /** The small preview, and the large one could not be loaded. */
    OnlySmall,
    Large,

    /** Neither could be loaded. */
    Failed,
}

/** The file itself, on the phone. */
data class FullImageFile(val path: String, val isAnimated: Boolean)

/**
 * One image, whole and as large as the space allows, with pinching, a double tap and moving around in it (MOB-LIB-7). The small preview, which
 * the grid has already loaded, is there at once; the large one takes its place, and the file takes over when [file] is given.
 *
 * Everything is drawn in the image's own pixels, so nothing moves under the user's fingers when one takes the place of the other.
 * A still file is never unpacked as a whole: only the parts one can see, no finer than needed.
 *
 * @param size the image in pixels; `null` while it is not known.
 * @param contentDescription read out for the image.
 * @param onClickLabel read out: what a tap does.
 * @param isCurrent `false` next to the one the user is looking at: it is shown whole again, and a moving image stands still.
 * @param onDetailWanted the user zoomed in further than the preview is sharp.
 * @param onSwipedUp the finger went up over the whole image; one that is zoomed in is moved instead.
 * @param retryKey what could not be loaded is tried again when this changes.
 * @param overlay what to say about the state, above the image.
 */
@Composable
fun MagnestFullImage(
    smallUrl: String?,
    largeUrl: String?,
    size: IntSize?,
    contentDescription: String,
    onClick: () -> Unit,
    onClickLabel: String,
    modifier: Modifier = Modifier,
    file: FullImageFile? = null,
    isCurrent: Boolean = true,
    onDetailWanted: () -> Unit = {},
    onSwipedUp: () -> Unit = {},
    retryKey: Any? = null,
    overlay: @Composable BoxScope.(FullImageState) -> Unit = {},
) = BoxWithConstraints(modifier) {
    val space = IntSize(constraints.maxWidth, constraints.maxHeight)
    val small = rememberPicture(smallUrl, space, retryKey)
    val large = rememberPicture(largeUrl, space, retryKey)
    val moving = rememberPicture(file?.path?.takeIf { file.isAnimated && isCurrent }, space, retryKey, isAnimated = true)
    // For a file that cannot be read in parts.
    var isInOnePiece by remember(file) { mutableStateOf(false) }
    val reduced = rememberPicture(file?.path?.takeIf { isInOnePiece }, ReducedSize, retryKey)
    val shown = listOf(moving, reduced, large, small).firstOrNull { it?.isLoaded == true }?.painter

    val imageSize = size?.toSize() ?: shown?.intrinsicSize?.takeIf { it.isSpecified && !it.isEmpty() }
    val limits = zoomLimits(imageSize ?: Size(1f, 1f), space)
    val zoom = rememberZoomableState(ZoomSpec(maxZoomFactor = limits.max), autoApplyTransformations = false)
    SideEffect { zoom.setContentLocation(ZoomableContentLocation.unscaledAndTopLeftAligned(imageSize)) }

    LaunchedEffect(zoom, isCurrent) { if (!isCurrent) zoom.resetZoom(snap()) }
    val latestOnDetailWanted by rememberUpdatedState(onDetailWanted)
    val isSharp by rememberUpdatedState(large?.painter?.intrinsicSize.isAsSharpAs(imageSize))
    LaunchedEffect(zoom, isCurrent) {
        if (isCurrent) snapshotFlow { (zoom.zoomFraction ?: 0f) > ZOOMED && !isSharp }.collect { if (it) latestOnDetailWanted() }
    }

    val isWhole by remember(zoom) { derivedStateOf { (zoom.zoomFraction ?: 0f) <= ZOOMED } }
    val farEnough = with(LocalDensity.current) { SwipeDistance.toPx() }
    var pulled by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier
            .fillMaxSize()
            // Around the zooming, which takes what it needs first. A finger that moved is no tap any more.
            .draggable(
                state = rememberDraggableState { pulled += it },
                orientation = Orientation.Vertical,
                enabled = isWhole && isCurrent,
                onDragStarted = { pulled = 0f },
                onDragStopped = { if (pulled <= -farEnough) onSwipedUp() },
            )
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Image
                onClick(onClickLabel) {
                    onClick()
                    true
                }
            }
            .zoomable(zoom, onClick = { onClick() }, onDoubleClick = DoubleClickToZoomListener.cycle(limits.doubleTap))
            .drawImage(shown, imageSize, zoom),
    ) {
        if (file != null && !file.isAnimated && !isInOnePiece && imageSize != null) {
            ImageInParts(file.path, imageSize, zoom, onUnsupported = { isInOnePiece = true })
        }
    }
    overlay(fullImageState(small.isLoaded(smallUrl), if (moving?.isLoaded == true) true else large.isLoaded(largeUrl)))
}

/**
 * Shows a large file in the parts that are visible, above whatever is drawn already. [onUnsupported] for a format the phone reads only as a
 * whole, and always where this does not exist yet.
 */
@Composable
internal expect fun ImageInParts(path: String, size: Size, zoom: ZoomableState, onUnsupported: () -> Unit)

/** Lets a moving image move. */
internal expect fun ImageRequest.Builder.animated(): ImageRequest.Builder

private fun Modifier.drawImage(painter: Painter?, size: Size?, zoom: ZoomableState) = drawBehind {
    val transformation = zoom.contentTransformation
    if (painter == null || size == null || !transformation.isSpecified) return@drawBehind
    translate(transformation.offset.x, transformation.offset.y) {
        with(painter) { draw(Size(size.width * transformation.scale.scaleX, size.height * transformation.scale.scaleY)) }
    }
}

/** @param isLoaded `null` until that is known. */
private class Picture(val painter: Painter, val isLoaded: Boolean?)

private fun Picture?.isLoaded(url: String?): Boolean? = if (url == null) false else this?.isLoaded

/** @param space unpacked no larger than this: a very tall image would not fit into memory. */
@Composable
private fun rememberPicture(source: String?, space: IntSize, retryKey: Any?, isAnimated: Boolean = false): Picture? {
    if (source == null) return null
    val context = LocalPlatformContext.current
    val request = remember(context, source, space, isAnimated) {
        ImageRequest.Builder(context)
            .data(source)
            .size(space.width.coerceAtLeast(1), space.height.coerceAtLeast(1))
            .let { if (isAnimated) it.animated() else it }
            .build()
    }
    val painter = rememberAsyncImagePainter(request)
    val state by painter.state.collectAsState()
    LaunchedEffect(retryKey) { if (painter.state.value is AsyncImagePainter.State.Error) painter.restart() }
    return Picture(
        painter,
        when (state) {
            is AsyncImagePainter.State.Success -> true
            is AsyncImagePainter.State.Error -> false
            else -> null
        },
    )
}

/** @param small whether it could be loaded, `null` until that is known; the same for [large]. */
internal fun fullImageState(small: Boolean?, large: Boolean?): FullImageState = when {
    large == true -> FullImageState.Large
    small == true -> if (large == false) FullImageState.OnlySmall else FullImageState.Small
    small == false && large == false -> FullImageState.Failed
    else -> FullImageState.Loading
}

/** Both as "screen pixels per image pixel". */
internal data class ZoomLimits(val doubleTap: Float, val max: Float)

/**
 * As far as two screen pixels for one of the image, and at least three times what fits the screen, so a small image can be zoomed too. A double
 * tap goes to two and a half times, or further until the image fills the screen: a long screenshot gets readable at once.
 */
internal fun zoomLimits(image: Size, space: IntSize): ZoomLimits {
    val byWidth = space.width / image.width
    val byHeight = space.height / image.height
    val whole = min(byWidth, byHeight)
    val max = max(MAX_PER_PIXEL, whole * MIN_MAX_ZOOM)
    return ZoomLimits(doubleTap = min(max(whole * DOUBLE_TAP_ZOOM, max(byWidth, byHeight)), max), max = max)
}

/** A little more detail is not worth loading a file for. */
internal fun Size?.isAsSharpAs(image: Size?): Boolean =
    this != null && isSpecified && image != null && image.width <= width * SHARP_ENOUGH

private fun IntSize.toSize() = Size(width.toFloat(), height.toFloat())

private const val MAX_PER_PIXEL = 2f
private const val MIN_MAX_ZOOM = 3f
private const val DOUBLE_TAP_ZOOM = 2.5f
private const val SHARP_ENOUGH = 1.25f
private const val ZOOMED = 0.01f

private val SwipeDistance = 48.dp

/** At most 36 MB in memory. */
private val ReducedSize = IntSize(3000, 3000)
