package io.projectmagnest.saving.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonSize
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenu
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenuItem
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.saving.domain.draft.Refusal
import io.projectmagnest.saving.ui.SharedPicture
import io.projectmagnest.saving.ui.imageArea
import io.projectmagnest.saving.ui.imageTitle
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_crop_undo
import io.projectmagnest.savingui.resources.saving_image_cannot_save
import io.projectmagnest.savingui.resources.saving_image_crop
import io.projectmagnest.savingui.resources.saving_image_crop_adjust
import io.projectmagnest.savingui.resources.saving_image_cropped_to
import io.projectmagnest.savingui.resources.saving_image_mark_check
import io.projectmagnest.savingui.resources.saving_image_mark_cropped
import io.projectmagnest.savingui.resources.saving_image_number
import io.projectmagnest.savingui.resources.saving_image_pixels
import io.projectmagnest.savingui.resources.saving_image_preparing
import io.projectmagnest.savingui.resources.saving_image_remove
import io.projectmagnest.savingui.resources.saving_images_cropped
import io.projectmagnest.savingui.resources.saving_images_hint
import io.projectmagnest.savingui.resources.saving_images_hint_check
import io.projectmagnest.savingui.resources.saving_images_photos
import io.projectmagnest.savingui.resources.saving_images_preparing
import io.projectmagnest.savingui.resources.saving_images_screenshots
import io.projectmagnest.savingui.resources.saving_images_screenshots_cropped
import io.projectmagnest.savingui.resources.saving_images_to_check
import io.projectmagnest.savingui.resources.saving_refused_count
import io.projectmagnest.savingui.resources.saving_refused_file_size
import io.projectmagnest.savingui.resources.saving_refused_not_supported
import io.projectmagnest.savingui.resources.saving_refused_only
import io.projectmagnest.savingui.resources.saving_refused_phone_full
import io.projectmagnest.savingui.resources.saving_refused_pixels
import io.projectmagnest.savingui.resources.saving_refused_rest
import io.projectmagnest.savingui.resources.saving_refused_some
import io.projectmagnest.savingui.resources.saving_refused_too_large_anywhere
import io.projectmagnest.savingui.resources.saving_refused_unreadable
import io.projectmagnest.savingui.resources.saving_sheet_title

/** The upper part of the sheet: what was shared, and what of it cannot be saved. */
@Composable
internal fun SharedImages(state: SaveSheetUxState.Images, intents: SaveSheetViewModelContract) {
    val dimens = MagnestTheme.dimens
    val images = state.images
    // Without anything to save, all of them are meant.
    val count = if (state.isNothingToSave) images.size else state.savable
    val title = pluralStringResource(Res.plurals.saving_sheet_title, count, count)
    val only = images.singleOrNull()
    if (only != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceRegular), verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(only, description = null)
            Column(Modifier.weight(1f)) {
                SheetTitle(title)
                SheetNote(only.describe())
            }
        }
        if (only is SheetImage.Ready && only.canCrop) {
            MagnestButton(
                text = stringResource(if (only.crop == null) Res.string.saving_image_crop else Res.string.saving_image_crop_adjust),
                onClick = { intents.onCrop(state.places.single()) },
                variant = MagnestButtonVariant.Secondary,
                size = MagnestButtonSize.Small,
                icon = MagnestIcons.Crop,
            )
        }
    } else {
        Column {
            SheetTitle(title)
            if (SheetImage.Preparing in images) {
                SheetNote(stringResource(Res.string.saving_images_preparing))
            } else if (state.refused.isNotEmpty()) {
                SheetNote(stringResource(Res.string.saving_refused_some, state.refused.size, images.size))
            } else {
                SheetNote(state.summary())
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
            itemsIndexed(images, key = { index, _ -> state.places[index] }) { index, image ->
                ImageInRow(image, stringResource(Res.string.saving_image_number, index + 1, images.size), state.places[index], intents)
            }
        }
        if (!state.isNothingToSave) {
            val check = if (images.any {
                    it is SheetImage.Ready && it.needsCheck
                }
            ) {
                stringResource(Res.string.saving_images_hint_check)
            } else {
                null
            }
            SheetNote(listOfNotNull(stringResource(Res.string.saving_images_hint), check).joinToString(" "))
        }
    }
    if (state.refused.isNotEmpty()) RefusedBanner(state)
}

/** Such as "2 screenshots cropped, 1 to check, 1 photo". */
@Composable
private fun SaveSheetUxState.Images.summary(): String {
    val ready = images.filterIsInstance<SheetImage.Ready>()
    val (cropped, others) = ready.partition { it.crop != null }
    val (toCheck, whole) = others.partition { it.needsCheck }
    val (screenshots, photos) = whole.partition { it.screenshot != null }
    val croppedText = if (cropped.all {
            it.screenshot != null
        }
    ) {
        Res.plurals.saving_images_screenshots_cropped
    } else {
        Res.plurals.saving_images_cropped
    }
    return listOfNotNull(
        cropped.size.takeIf { it > 0 }?.let { pluralStringResource(croppedText, it, it) },
        toCheck.size.takeIf { it > 0 }?.let { stringResource(Res.string.saving_images_to_check, it) },
        screenshots.size.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.saving_images_screenshots, it, it) },
        photos.size.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.saving_images_photos, it, it) },
    ).joinToString(", ")
}

/** One of several: a tap offers what can be done with it (MOB-IMG-7). */
@Composable
private fun ImageInRow(image: SheetImage, name: String, place: Int, intents: SaveSheetViewModelContract) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val mark = when {
        image is SheetImage.Refused -> stringResource(Res.string.saving_image_cannot_save)
        image is SheetImage.Ready && image.crop != null -> stringResource(Res.string.saving_image_mark_cropped)
        image is SheetImage.Ready && image.needsCheck -> stringResource(Res.string.saving_image_mark_check)
        else -> null
    }
    // The menu opens at the innermost box around it.
    Box {
        Box(
            Modifier
                .clip(RoundedCornerShape(MagnestTheme.dimens.radiusMedium))
                .clickable(enabled = image != SheetImage.Preparing, role = Role.Button) { isMenuOpen = true }
                .clearAndSetSemantics {
                    contentDescription = listOfNotNull(name, mark).joinToString(", ")
                    role = Role.Button
                    onClick {
                        isMenuOpen = image != SheetImage.Preparing
                        true
                    }
                },
        ) {
            Thumbnail(image, description = null, side = MagnestTheme.dimens.thumbnailInRow, mark = mark)
        }
        MagnestMenu(isMenuOpen, image.menu(place, intents), onDismiss = { isMenuOpen = false })
    }
}

@Composable
private fun SheetImage.menu(place: Int, intents: SaveSheetViewModelContract): List<MagnestMenuItem> {
    val ready = this as? SheetImage.Ready
    val isFramed = ready?.crop != null || ready?.needsCheck == true
    val crop = stringResource(if (isFramed) Res.string.saving_image_crop_adjust else Res.string.saving_image_crop)
    val undo = stringResource(Res.string.saving_crop_undo)
    val remove = stringResource(Res.string.saving_image_remove)
    return listOfNotNull(
        if (ready?.canCrop == true) MagnestMenuItem(crop, MagnestIcons.Crop) { intents.onCrop(place) } else null,
        if (ready?.crop != null) MagnestMenuItem(undo, MagnestIcons.Undo) { intents.onUndoCrop(place) } else null,
        MagnestMenuItem(remove, MagnestIcons.Close, isDestructive = true) { intents.onRemove(place) },
    )
}

@Composable
private fun RefusedBanner(state: SaveSheetUxState.Images) {
    val sentences = state.refused.groupingBy { it.problem }.eachCount().map { (problem, count) ->
        if (state.images.size == 1) {
            stringResource(Res.string.saving_refused_only, problem.describe())
        } else {
            pluralStringResource(Res.plurals.saving_refused_count, count, count, problem.describe())
        }
    }
    val rest = if (state.isNothingToSave) null else pluralStringResource(Res.plurals.saving_refused_rest, state.savable, state.savable)
    MagnestInlineBanner(
        InlineBannerData((sentences + listOfNotNull(rest)).joinToString(" "), MagnestIcons.ErrorCircle, style = InlineBannerStyle.Error),
        asCard = true,
    )
}

@Composable
internal fun ImageProblem.describe(): String = when (this) {
    is ImageProblem.FileTooLarge -> stringResource(Res.string.saving_refused_file_size, size, limit)
    is ImageProblem.TooManyPixels -> stringResource(Res.string.saving_refused_pixels, megapixels, limit)
    is ImageProblem.Local -> stringResource(
        when (refusal) {
            Refusal.NOT_SUPPORTED -> Res.string.saving_refused_not_supported
            Refusal.UNREADABLE -> Res.string.saving_refused_unreadable
            Refusal.TOO_LARGE -> Res.string.saving_refused_too_large_anywhere
            Refusal.PHONE_FULL -> Res.string.saving_refused_phone_full
        },
    )
}

@Composable
private fun SheetImage.describe(): String = when (this) {
    SheetImage.Preparing -> stringResource(Res.string.saving_image_preparing)
    is SheetImage.Refused -> stringResource(Res.string.saving_image_cannot_save)
    is SheetImage.Ready -> listOfNotNull(
        imageTitle(screenshot),
        when {
            crop != null -> stringResource(
                Res.string.saving_image_cropped_to,
                stringResource(Res.string.saving_image_pixels, crop.width, crop.height),
            )
            width != null && height != null -> stringResource(Res.string.saving_image_pixels, width, height)
            else -> null
        },
        // Nobody knows the size of the cropped file yet.
        size.takeIf { crop == null },
    ).joinToString(" · ")
}

@Composable
private fun Thumbnail(image: SheetImage, description: String?, side: Dp = MagnestTheme.dimens.thumbnail, mark: String? = null) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val path = when (image) {
        SheetImage.Preparing -> null
        is SheetImage.Ready -> image.path
        is SheetImage.Refused -> image.path
    }
    Box(
        modifier = Modifier.size(side).clip(RoundedCornerShape(dimens.radiusMedium)).background(colors.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val area = (image as? SheetImage.Ready)?.let { imageArea(it.width, it.height, it.crop) }
        if (path != null) SharedPicture(path, area, description, Modifier.fillMaxSize())
        if (image is SheetImage.Refused) {
            if (path != null) Box(Modifier.fillMaxSize().background(colors.scrim))
            Icon(
                imageVector = MagnestIcons.ErrorCircle,
                contentDescription = stringResource(Res.string.saving_image_cannot_save),
                tint = colors.errorText,
                modifier = Modifier.size(dimens.iconSize),
            )
        }
        if (area != null || mark != null) {
            ImageMark(
                mark,
                hasCrop = area != null,
                needsCheck = image is SheetImage.Ready && area == null,
                Modifier.align(Alignment.BottomStart),
            )
        }
    }
}

/** A word on the picture. @param text `null`: the crop sign alone, where the words are beside the picture. */
@Composable
private fun ImageMark(text: String?, hasCrop: Boolean, needsCheck: Boolean, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Row(
        modifier = modifier
            .padding(dimens.spaceTiny)
            .clip(RoundedCornerShape(dimens.radiusSmall))
            .background(if (needsCheck) colors.warning else colors.background.copy(alpha = MARK_ALPHA))
            .padding(horizontal = dimens.spaceTiny, vertical = dimens.spaceTiny / 2),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceTiny),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasCrop) Icon(MagnestIcons.Crop, contentDescription = null, tint = colors.primary, modifier = Modifier.size(dimens.spaceMedium))
        if (text != null) {
            Text(
                text = text,
                style = MagnestTheme.typography.labelSmall,
                color = if (needsCheck) colors.onWarning else colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // The picture is narrow, and the word matters more than its size.
                autoSize = TextAutoSize.StepBased(LeastMarkText, MagnestTheme.typography.labelSmall.fontSize, 0.5.sp),
            )
        }
    }
}

private const val MARK_ALPHA = 0.8f
private val LeastMarkText = 8.sp
