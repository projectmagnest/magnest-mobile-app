package io.projectmagnest.saving.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.images.ui.MagnestLocalImage
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.saving.domain.draft.Refusal
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_cancel
import io.projectmagnest.savingui.resources.saving_close
import io.projectmagnest.savingui.resources.saving_connect
import io.projectmagnest.savingui.resources.saving_image_cannot_save
import io.projectmagnest.savingui.resources.saving_image_number
import io.projectmagnest.savingui.resources.saving_image_photo
import io.projectmagnest.savingui.resources.saving_image_pixels
import io.projectmagnest.savingui.resources.saving_image_preparing
import io.projectmagnest.savingui.resources.saving_images_preparing
import io.projectmagnest.savingui.resources.saving_not_connected_message
import io.projectmagnest.savingui.resources.saving_not_connected_title
import io.projectmagnest.savingui.resources.saving_refused_not_supported
import io.projectmagnest.savingui.resources.saving_refused_phone_full
import io.projectmagnest.savingui.resources.saving_refused_title_all
import io.projectmagnest.savingui.resources.saving_refused_title_only
import io.projectmagnest.savingui.resources.saving_refused_title_some
import io.projectmagnest.savingui.resources.saving_refused_too_large
import io.projectmagnest.savingui.resources.saving_refused_unreadable
import io.projectmagnest.savingui.resources.saving_sheet_title

/** The sheet over the app that shares images (MOB-IMG-1). */
@Composable
internal fun SaveSheet(
    images: List<String>,
    onClose: () -> Unit,
    onConnect: () -> Unit,
    viewModel: SaveSheetViewModel = metroViewModel(),
) {
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnConnect by rememberUpdatedState(onConnect)
    DisposableEffect(viewModel) {
        viewModel.uiCallbacks = object : SaveSheetViewModelContract.UiCallbacks {
            override fun close() = currentOnClose()
            override fun connect() = currentOnConnect()
        }
        onDispose { viewModel.uiCallbacks = null }
    }
    LaunchedEffect(viewModel) { viewModel.onImagesShared(images) }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MagnestBottomSheet(onDismissRequest = viewModel::onCancel) {
        SaveSheetContent(uiState, onCancel = viewModel::onCancel, onConnect = viewModel::onConnect)
    }
}

@Composable
private fun SaveSheetContent(uiState: SaveSheetUxState, onCancel: () -> Unit, onConnect: () -> Unit) {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenEdge)
            .padding(bottom = dimens.spaceRegular),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
    ) {
        when (uiState) {
            SaveSheetUxState.Loading -> SheetTitle(pluralStringResource(Res.plurals.saving_sheet_title, 1, 1))
            SaveSheetUxState.NotConnected -> {
                SheetTitle(stringResource(Res.string.saving_not_connected_title))
                SheetNote(stringResource(Res.string.saving_not_connected_message))
            }
            is SaveSheetUxState.Images -> SharedImages(uiState)
        }
        MagnestButtonRow {
            val canOnlyClose = uiState is SaveSheetUxState.Images && uiState.isNothingToSave
            MagnestButton(
                text = stringResource(if (canOnlyClose) Res.string.saving_close else Res.string.saving_cancel),
                onClick = onCancel,
                variant = if (canOnlyClose) MagnestButtonVariant.Outline else MagnestButtonVariant.Quiet,
                modifier = Modifier.weight(1f),
            )
            if (uiState == SaveSheetUxState.NotConnected) {
                MagnestButton(stringResource(Res.string.saving_connect), onConnect, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SharedImages(state: SaveSheetUxState.Images) {
    val dimens = MagnestTheme.dimens
    val images = state.images
    val title = pluralStringResource(Res.plurals.saving_sheet_title, images.size, images.size)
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
        SheetTitle(title)
        if (SheetImage.Preparing in images) SheetNote(stringResource(Res.string.saving_images_preparing))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
            itemsIndexed(images) { index, image ->
                Thumbnail(image, stringResource(Res.string.saving_image_number, index + 1, images.size))
            }
        }
    }
    RefusedNote(state)
}

@Composable
private fun RefusedNote(state: SaveSheetUxState.Images) {
    val refused = state.refused
    if (refused.isEmpty()) return
    val title = when {
        state.images.size == 1 -> stringResource(Res.string.saving_refused_title_only)
        state.isNothingToSave -> stringResource(Res.string.saving_refused_title_all)
        else -> stringResource(Res.string.saving_refused_title_some, refused.size, state.images.size)
    }
    val reasons = refused.map { it.reason }.distinct().map { stringResource(it.text) }
    MagnestInlineBanner(
        InlineBannerData(reasons.joinToString("\n"), MagnestIcons.ErrorCircle, title, InlineBannerStyle.Error),
        asCard = true,
    )
}

private val Refusal.text: StringResource
    get() = when (this) {
        Refusal.NOT_SUPPORTED -> Res.string.saving_refused_not_supported
        Refusal.UNREADABLE -> Res.string.saving_refused_unreadable
        Refusal.TOO_LARGE -> Res.string.saving_refused_too_large
        Refusal.PHONE_FULL -> Res.string.saving_refused_phone_full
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
    val modifier = Modifier.size(dimens.thumbnail).clip(RoundedCornerShape(dimens.radiusMedium))
    if (image is SheetImage.Ready) {
        MagnestLocalImage(image.path, description, modifier)
        return
    }
    Box(modifier.background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
        if (image is SheetImage.Refused) {
            Icon(
                imageVector = MagnestIcons.ErrorCircle,
                contentDescription = stringResource(Res.string.saving_image_cannot_save),
                tint = colors.errorText,
                modifier = Modifier.size(dimens.iconSize),
            )
        }
    }
}

@Composable
private fun SheetTitle(text: String) = Text(
    text = text,
    style = MagnestTheme.typography.titleLarge,
    color = MagnestTheme.colors.onSurface,
    modifier = Modifier.semantics { heading() },
)

@Composable
private fun SheetNote(text: String) =
    Text(text = text, style = MagnestTheme.typography.bodySmall, color = MagnestTheme.colors.textSecondary)

@Composable
private fun SheetPreview(uiState: SaveSheetUxState) = MagnestTheme {
    Box(Modifier.fillMaxSize().background(MagnestTheme.colors.surface), contentAlignment = Alignment.BottomCenter) {
        SaveSheetContent(uiState, {}, {})
    }
}

private val PreviewImage = SheetImage.Ready("", 3024, 4032, "3.1 MB")

@ReferenceDevicePreview
@Composable
private fun SaveSheetPreview() = SheetPreview(SaveSheetUxState.Images(listOf(PreviewImage)))

@ReferenceDevicePreview
@Composable
private fun SaveSheetRefusedPreview() =
    SheetPreview(SaveSheetUxState.Images(listOf(PreviewImage, SheetImage.Refused(Refusal.NOT_SUPPORTED), SheetImage.Preparing)))

@ReferenceDevicePreview
@Composable
private fun SaveSheetNotConnectedPreview() = SheetPreview(SaveSheetUxState.NotConnected)
