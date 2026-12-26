package io.projectmagnest.saving.ui.crop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.images.ui.MagnestLocalImage
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_crop_corner_bottom_left
import io.projectmagnest.savingui.resources.saving_crop_corner_bottom_right
import io.projectmagnest.savingui.resources.saving_crop_corner_top_left
import io.projectmagnest.savingui.resources.saving_crop_corner_top_right
import io.projectmagnest.savingui.resources.saving_crop_done
import io.projectmagnest.savingui.resources.saving_crop_move_down
import io.projectmagnest.savingui.resources.saving_crop_move_left
import io.projectmagnest.savingui.resources.saving_crop_move_right
import io.projectmagnest.savingui.resources.saving_crop_move_up
import io.projectmagnest.savingui.resources.saving_crop_position
import io.projectmagnest.savingui.resources.saving_crop_title_found
import io.projectmagnest.savingui.resources.saving_crop_title_photo
import io.projectmagnest.savingui.resources.saving_crop_title_unsure
import io.projectmagnest.savingui.resources.saving_crop_undo
import io.projectmagnest.savingui.resources.saving_crop_unsure_note
import io.projectmagnest.savingui.resources.saving_crop_whole
import io.projectmagnest.savingui.resources.saving_image_pixels
import io.projectmagnest.saving.ui.imageTitle
import kotlin.math.roundToInt

/** What the user does on the crop screen. */
interface CropIntents {
    /** @param x where [handle] is now, in pixels of the image. It may lie outside. */
    fun onFrameMove(handle: CropHandle, x: Float, y: Float)

    /** Swiped to another image. */
    fun onCropPageShown(page: Int)

    /** "Use whole image" and "Undo crop": the image on the screen is not cropped. */
    fun onWholeImage()
    fun onCropDone()

    /** "Back": nothing changes. */
    fun onCropBack()
}

/** Sets the part of an image that is saved (MOB-IMG-5, 6), and with several images leads from one to the next (MOB-IMG-7). */
@Composable
internal fun CropScreen(pages: List<CropPage>, current: Int, intents: CropIntents) {
    val dimens = MagnestTheme.dimens
    val page = pages[current]
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = intents::onCropBack)
    Column(Modifier.fillMaxSize().background(MagnestTheme.colors.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Header(page, position = if (pages.size > 1) stringResource(Res.string.saving_crop_position, current + 1, pages.size) else null)
        val pager = rememberPagerState(current) { pages.size }
        LaunchedEffect(pager.settledPage) { intents.onCropPageShown(pager.settledPage) }
        HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = pages.size > 1, key = { pages[it].path }) { index ->
            CropArea(pages[index], intents::onFrameMove, Modifier.fillMaxSize())
        }
        Column(
            modifier = Modifier.padding(horizontal = dimens.spaceRegular).padding(bottom = dimens.spaceRegular),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        ) {
            if (page.kind == CropKind.UNSURE) {
                val note = stringResource(Res.string.saving_crop_unsure_note)
                MagnestInlineBanner(InlineBannerData(note, MagnestIcons.AlertTriangle, style = InlineBannerStyle.Warning), asCard = true)
            }
            MagnestButtonRow {
                MagnestButton(
                    text = stringResource(if (page.kind == CropKind.PHOTO) Res.string.saving_crop_undo else Res.string.saving_crop_whole),
                    onClick = intents::onWholeImage,
                    variant = MagnestButtonVariant.Secondary,
                    modifier = Modifier.weight(1f),
                )
                MagnestButton(stringResource(Res.string.saving_crop_done), intents::onCropDone, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Header(page: CropPage, position: String?) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val title = when (page.kind) {
        CropKind.FOUND -> Res.string.saving_crop_title_found
        CropKind.UNSURE -> Res.string.saving_crop_title_unsure
        CropKind.PHOTO -> Res.string.saving_crop_title_photo
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spaceRegular, vertical = dimens.spaceSmall),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(title),
                style = MagnestTheme.typography.titleLarge,
                color = colors.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            val size = stringResource(Res.string.saving_image_pixels, page.width, page.height)
            Text("${imageTitle(page.screenshot)} · $size", style = MagnestTheme.typography.bodySmall, color = colors.textSecondary)
        }
        if (position != null) Text(position, style = MagnestTheme.typography.bodySmall, color = colors.textSecondary)
    }
}

/** The whole image with the frame on it. Around the image there is room for a finger on its corners. */
@Composable
private fun CropArea(
    page: CropPage,
    onMove: (CropHandle, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) = BoxWithConstraints(modifier) {
    val density = LocalDensity.current
    val reach = with(density) { (MagnestTheme.dimens.touchTarget / 2).toPx() }
    val room = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
    val scale = minOf((room.width - 2 * reach) / page.width, (room.height - 2 * reach) / page.height)
    if (scale <= 0) return@BoxWithConstraints
    val image = Size(page.width * scale, page.height * scale)
    val origin = Offset((room.width - image.width) / 2, (room.height - image.height) / 2)
    val frame = page.frame.let { Rect(it.left * scale, it.top * scale, it.right * scale, it.bottom * scale) }.translate(origin)
    val currentFrame by rememberUpdatedState(frame)
    val currentOnMove by rememberUpdatedState(onMove)

    Box(
        Modifier.fillMaxSize().pointerInput(scale, origin) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val handle = CropHandle.at(down.position, currentFrame, reach) ?: return@awaitEachGesture
                down.consume()
                // The finger rarely hits the corner itself: the way between them stays the same.
                val grip = handle.on(currentFrame) - down.position
                drag(down.id) { change ->
                    val at = (change.position + grip - origin) / scale
                    currentOnMove(handle, at.x, at.y)
                    change.consume()
                }
            }
        },
    ) {
        MagnestLocalImage(
            path = page.path,
            contentDescription = null,
            modifier = Modifier.offset { origin.round() }.size(with(density) { image.width.toDp() }, with(density) { image.height.toDp() }),
            contentScale = ContentScale.FillBounds,
        )
        Frame(frame, Rect(origin, image))
        CropHandle.entries.filter { it.isCorner }.forEach { CornerForAccessibility(it, page, frame, onMove) }
    }
}

@Composable
private fun Frame(frame: Rect, image: Rect) {
    val dimens = MagnestTheme.dimens
    val line = MagnestTheme.colors.onBackground
    val outside = MagnestTheme.colors.scrim
    Canvas(Modifier.fillMaxSize()) {
        clipRect(frame.left, frame.top, frame.right, frame.bottom, ClipOp.Difference) { drawRect(outside, image.topLeft, image.size) }
        drawRect(line, frame.topLeft, frame.size, style = Stroke(dimens.borderWidthEmphasis.toPx()))
        CropHandle.entries.filter {
            it.isCorner
        }.forEach { drawCorner(it, frame, line, dimens.spaceRegular.toPx(), dimens.spaceTiny.toPx()) }
    }
}

/** Two short, thick lines along the frame. */
private fun DrawScope.drawCorner(handle: CropHandle, frame: Rect, color: Color, length: Float, thickness: Float) {
    val at = handle.on(frame)
    val flat = Size(minOf(length, frame.width / 2), thickness)
    val tall = Size(thickness, minOf(length, frame.height / 2))
    fun place(size: Size) = Offset(
        if (handle.horizontal < 0) at.x - thickness / 2 else at.x + thickness / 2 - size.width,
        if (handle.vertical < 0) at.y - thickness / 2 else at.y + thickness / 2 - size.height,
    )
    drawRect(color, place(flat), flat)
    drawRect(color, place(tall), tall)
}

/** Fingers are followed by the whole area. This one names a corner, moves it for those who cannot drag, and keeps "back" away from it. */
@Composable
private fun CornerForAccessibility(handle: CropHandle, page: CropPage, frame: Rect, onMove: (CropHandle, Float, Float) -> Unit) {
    val touch = MagnestTheme.dimens.touchTarget
    val name = stringResource(
        when (handle) {
            CropHandle.TOP_LEFT -> Res.string.saving_crop_corner_top_left
            CropHandle.TOP_RIGHT -> Res.string.saving_crop_corner_top_right
            CropHandle.BOTTOM_LEFT -> Res.string.saving_crop_corner_bottom_left
            else -> Res.string.saving_crop_corner_bottom_right
        },
    )
    val step = maxOf(page.width, page.height) / STEPS
    val corner = page.frame.let { Rect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }.let(handle::on)
    val moves = listOf(
        stringResource(Res.string.saving_crop_move_up) to Offset(0f, -step),
        stringResource(Res.string.saving_crop_move_down) to Offset(0f, step),
        stringResource(Res.string.saving_crop_move_left) to Offset(-step, 0f),
        stringResource(Res.string.saving_crop_move_right) to Offset(step, 0f),
    )
    Box(
        Modifier
            .offset { (handle.on(frame) - Offset(touch.toPx() / 2, touch.toPx() / 2)).round() }
            .size(touch)
            .withoutBackGesture()
            .semantics {
                contentDescription = name
                customActions = moves.map { (label, way) ->
                    CustomAccessibilityAction(label) {
                        onMove(handle, corner.x + way.x, corner.y + way.y)
                        true
                    }
                }
            },
    )
}

private fun Offset.round() = IntOffset(x.roundToInt(), y.roundToInt())

private const val STEPS = 50f

/** For previews. */
internal object NoCropIntents : CropIntents {
    override fun onFrameMove(handle: CropHandle, x: Float, y: Float) = Unit
    override fun onCropPageShown(page: Int) = Unit
    override fun onWholeImage() = Unit
    override fun onCropDone() = Unit
    override fun onCropBack() = Unit
}

private val PreviewPage = CropPage("", 1080, 2340, Screenshot("Instagram"), CropRect(0, 351, 1080, 1076), CropKind.FOUND)

@ReferenceDevicePreview
@Composable
private fun CropFoundPreview() = MagnestTheme { CropScreen(listOf(PreviewPage), 0, NoCropIntents) }

@ReferenceDevicePreview
@Composable
private fun CropUnsurePreview() = MagnestTheme {
    val page = PreviewPage.copy(screenshot = Screenshot(null), frame = CropRect(0, 70, 1080, 2150), kind = CropKind.UNSURE)
    CropScreen(listOf(PreviewPage.copy(path = "1"), page), 1, NoCropIntents)
}

@ReferenceDevicePreview
@Composable
private fun CropPhotoPreview() = MagnestTheme {
    CropScreen(listOf(CropPage("", 3024, 4032, null, CropRect.whole(3024, 4032), CropKind.PHOTO)), 0, NoCropIntents)
}
