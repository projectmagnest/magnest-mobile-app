package io.projectmagnest.saving.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.images.ui.MagnestLocalImage
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.saving.domain.draft.Refusal
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_image_cannot_save
import io.projectmagnest.savingui.resources.saving_image_number
import io.projectmagnest.savingui.resources.saving_image_photo
import io.projectmagnest.savingui.resources.saving_image_pixels
import io.projectmagnest.savingui.resources.saving_image_preparing
import io.projectmagnest.savingui.resources.saving_images_preparing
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
internal fun SharedImages(state: SaveSheetUxState.Images) {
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
    } else {
        Column {
            SheetTitle(title)
            if (SheetImage.Preparing in images) {
                SheetNote(stringResource(Res.string.saving_images_preparing))
            } else if (state.refused.isNotEmpty()) {
                SheetNote(stringResource(Res.string.saving_refused_some, state.refused.size, images.size))
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
            itemsIndexed(images) { index, image ->
                Thumbnail(image, stringResource(Res.string.saving_image_number, index + 1, images.size))
            }
        }
    }
    if (state.refused.isNotEmpty()) RefusedBanner(state)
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
        stringResource(Res.string.saving_image_photo),
        if (width != null && height != null) stringResource(Res.string.saving_image_pixels, width, height) else null,
        size,
    ).joinToString(" · ")
}

@Composable
private fun Thumbnail(image: SheetImage, description: String?) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val path = when (image) {
        SheetImage.Preparing -> null
        is SheetImage.Ready -> image.path
        is SheetImage.Refused -> image.path
    }
    Box(
        modifier = Modifier.size(dimens.thumbnail).clip(RoundedCornerShape(dimens.radiusMedium)).background(colors.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (path != null) MagnestLocalImage(path, description, Modifier.fillMaxSize())
        if (image is SheetImage.Refused) {
            if (path != null) Box(Modifier.fillMaxSize().background(colors.scrim))
            Icon(
                imageVector = MagnestIcons.ErrorCircle,
                contentDescription = stringResource(Res.string.saving_image_cannot_save),
                tint = colors.errorText,
                modifier = Modifier.size(dimens.iconSize),
            )
        }
    }
}
