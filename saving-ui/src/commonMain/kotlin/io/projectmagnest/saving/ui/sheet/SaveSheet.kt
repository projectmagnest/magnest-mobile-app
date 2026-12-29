package io.projectmagnest.saving.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.editing.CollectionPicker
import io.projectmagnest.editing.CollectionRow
import io.projectmagnest.editing.NewCollectionField
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.compose.uikit.MagnestSegmentedControl
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.saving.ui.SaveInto
import io.projectmagnest.saving.domain.draft.Refusal
import io.projectmagnest.saving.ui.crop.CropIntents
import io.projectmagnest.saving.ui.crop.CropScreen
import io.projectmagnest.saving.ui.crop.NoCropIntents
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_cancel
import io.projectmagnest.savingui.resources.saving_close
import io.projectmagnest.savingui.resources.saving_connect
import io.projectmagnest.savingui.resources.saving_not_connected_message
import io.projectmagnest.savingui.resources.saving_not_connected_title
import io.projectmagnest.savingui.resources.saving_phone_full
import io.projectmagnest.savingui.resources.saving_quality_animated
import io.projectmagnest.savingui.resources.saving_quality_compressed
import io.projectmagnest.savingui.resources.saving_quality_compressed_note
import io.projectmagnest.savingui.resources.saving_quality_compressed_note_plain
import io.projectmagnest.savingui.resources.saving_quality_heic
import io.projectmagnest.savingui.resources.saving_quality_original
import io.projectmagnest.savingui.resources.saving_quality_original_note
import io.projectmagnest.savingui.resources.saving_quality_original_note_cropped
import io.projectmagnest.savingui.resources.saving_save
import io.projectmagnest.savingui.resources.saving_sheet_title
import io.projectmagnest.savingui.resources.saving_waiting_signed_out_many
import io.projectmagnest.savingui.resources.saving_waiting_signed_out_one
import io.projectmagnest.savingui.resources.saving_waiting_unreachable_many
import io.projectmagnest.savingui.resources.saving_waiting_unreachable_one
import io.projectmagnest.uploadqueue.SaveQuality

/** The sheet over the app that shares images (MOB-IMG-1), and the short message after "Save" (MOB-IMG-8). */
@Composable
internal fun SaveSheet(
    images: List<String>,
    into: SaveInto?,
    onSaved: () -> Unit,
    onClose: () -> Unit,
    onConnect: () -> Unit,
    onSeeUploads: () -> Unit,
    viewModel: SaveSheetViewModel = metroViewModel(),
) {
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnConnect by rememberUpdatedState(onConnect)
    val currentOnSeeUploads by rememberUpdatedState(onSeeUploads)
    val askForNotifications by rememberUpdatedState(rememberNotificationQuestion(viewModel::onNotificationsAnswered))
    DisposableEffect(viewModel) {
        viewModel.uiCallbacks = object : SaveSheetViewModelContract.UiCallbacks {
            override fun close() = currentOnClose()
            override fun connect() = currentOnConnect()
            override fun seeUploads() = currentOnSeeUploads()
            override fun askForNotifications() = askForNotifications.invoke()
        }
        onDispose { viewModel.uiCallbacks = null }
    }
    LaunchedEffect(viewModel) { viewModel.onImagesShared(images, into) }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    when (val state = uiState) {
        SaveSheetUxState.Opening -> Unit
        is SaveSheetUxState.Cropping -> CropScreen(state.pages, state.current, viewModel)
        is SaveSheetUxState.Saved -> {
            val currentOnSaved by rememberUpdatedState(onSaved)
            LaunchedEffect(Unit) { currentOnSaved() }
            SavedMessage(state, viewModel::onSeeUploads)
        }
        else -> MagnestBottomSheet(onDismissRequest = viewModel::onCancel) { SaveSheetContent(state, viewModel) }
    }
}

@Composable
private fun SaveSheetContent(uiState: SaveSheetUxState, intents: SaveSheetViewModelContract) {
    val dimens = MagnestTheme.dimens
    Column(Modifier.fillMaxWidth().padding(horizontal = dimens.screenEdge).padding(bottom = dimens.spaceRegular)) {
        Column(
            // The buttons stay visible below it, on a small screen and above the keyboard too.
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = dimens.spaceRegular),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
        ) {
            when (uiState) {
                SaveSheetUxState.NotConnected -> {
                    SheetTitle(stringResource(Res.string.saving_not_connected_title))
                    SheetNote(stringResource(Res.string.saving_not_connected_message))
                }
                is SaveSheetUxState.Images -> {
                    SharedImages(uiState, intents)
                    if (!uiState.isNothingToSave) SaveOptions(uiState, intents)
                }
                else -> SheetTitle(pluralStringResource(Res.plurals.saving_sheet_title, 1, 1))
            }
        }
        SheetButtons(uiState, intents)
    }
}

@Composable
private fun SaveOptions(state: SaveSheetUxState.Images, intents: SaveSheetViewModelContract) {
    val dimens = MagnestTheme.dimens
    state.waiting?.let { WaitingBanner(it, state.savable) }
    CollectionPickerSection(state.collections, state.savable, intents)
    state.section?.let { SectionPickerSection(it, intents) }
    Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
        if (state.quality.canChoose) {
            MagnestSegmentedControl(
                options = listOf(stringResource(Res.string.saving_quality_original), stringResource(Res.string.saving_quality_compressed)),
                selected = state.quality.quality.ordinal,
                onSelect = { intents.onQualityPicked(SaveQuality.entries[it]) },
            )
        }
        SheetNote(state.quality.describe(hasCrop = state.images.any { it is SheetImage.Ready && it.crop != null }))
        if (state.hasAnimated &&
            state.quality.quality == SaveQuality.COMPRESSED
        ) {
            SheetNote(stringResource(Res.string.saving_quality_animated))
        }
        if (state.hasHeic) SheetNote(stringResource(Res.string.saving_quality_heic))
    }
    if (state.isPhoneFull) {
        val message = stringResource(Res.string.saving_phone_full)
        MagnestInlineBanner(InlineBannerData(message, MagnestIcons.ErrorCircle, style = InlineBannerStyle.Error), asCard = true)
    }
}

@Composable
private fun WaitingBanner(note: WaitingNote, count: Int) {
    val text = when (note) {
        WaitingNote.SERVER_UNREACHABLE ->
            if (count == 1) Res.string.saving_waiting_unreachable_one else Res.string.saving_waiting_unreachable_many
        WaitingNote.SIGNED_OUT ->
            if (count == 1) Res.string.saving_waiting_signed_out_one else Res.string.saving_waiting_signed_out_many
    }
    MagnestInlineBanner(InlineBannerData(stringResource(text), MagnestIcons.AlertTriangle), asCard = true)
}

@Composable
private fun QualityChoice.describe(hasCrop: Boolean): String = when {
    quality == SaveQuality.ORIGINAL && hasCrop -> stringResource(Res.string.saving_quality_original_note_cropped)
    quality == SaveQuality.ORIGINAL -> stringResource(Res.string.saving_quality_original_note)
    maxSide != null && compression != null -> stringResource(Res.string.saving_quality_compressed_note, maxSide, compression)
    else -> stringResource(Res.string.saving_quality_compressed_note_plain)
}

@Composable
private fun SheetButtons(uiState: SaveSheetUxState, intents: SaveSheetViewModelContract) = MagnestButtonRow {
    val canOnlyClose = uiState is SaveSheetUxState.Images && uiState.isNothingToSave
    MagnestButton(
        text = stringResource(if (canOnlyClose) Res.string.saving_close else Res.string.saving_cancel),
        onClick = intents::onCancel,
        variant = if (canOnlyClose) MagnestButtonVariant.Outline else MagnestButtonVariant.Quiet,
        modifier = Modifier.weight(1f),
    )
    when {
        uiState == SaveSheetUxState.NotConnected ->
            MagnestButton(stringResource(Res.string.saving_connect), intents::onConnect, Modifier.weight(1f))
        uiState is SaveSheetUxState.Images && !canOnlyClose -> MagnestButton(
            text = pluralStringResource(Res.plurals.saving_save, uiState.savable, uiState.savable),
            onClick = intents::onSave,
            loading = uiState.isSaving,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun SheetTitle(text: String) = Text(
    text = text,
    style = MagnestTheme.typography.titleLarge,
    color = MagnestTheme.colors.onSurface,
    modifier = Modifier.semantics { heading() },
)

@Composable
internal fun SheetNote(text: String) =
    Text(text = text, style = MagnestTheme.typography.bodySmall, color = MagnestTheme.colors.textSecondary)

internal object NoIntents :
    SaveSheetViewModelContract,
    CropIntents by NoCropIntents {
    override val uiState get() = error("previews pass the state")
    override var uiCallbacks: SaveSheetViewModelContract.UiCallbacks? = null
    override fun onImagesShared(addresses: List<String>, into: SaveInto?) = Unit
    override fun onSearchChange(text: String) = Unit
    override fun onCollectionPicked(id: String?) = Unit
    override fun onSectionsToggled() = Unit
    override fun onSectionPicked(id: String?) = Unit
    override fun onSectionSearch(text: String) = Unit
    override fun onNewCollection() = Unit
    override fun onNewCollectionNameChange(name: String) = Unit
    override fun onNewCollectionDismissed() = Unit
    override fun onQualityPicked(quality: SaveQuality) = Unit
    override fun onCrop(place: Int) = Unit
    override fun onUndoCrop(place: Int) = Unit
    override fun onRemove(place: Int) = Unit
    override fun onSave() = Unit
    override fun onCancel() = Unit
    override fun onConnect() = Unit
    override fun onSeeUploads() = Unit
    override fun onNotificationsAnswered() = Unit
}

@Composable
private fun SheetPreview(uiState: SaveSheetUxState) = MagnestTheme {
    Box(Modifier.fillMaxSize().background(MagnestTheme.colors.surface), contentAlignment = Alignment.BottomCenter) {
        SaveSheetContent(uiState, NoIntents)
    }
}

private val PreviewImage = SheetImage.Ready("", 3024, 4032, "3.1 MB", canCrop = true)

private val PreviewPicker = CollectionPicker(
    listOf(CollectionRow(null, null, false), CollectionRow("1", "Mountains", true), CollectionRow("2", "Autumn palette", false)),
)

@ReferenceDevicePreview
@Composable
private fun SaveSheetPreview() = SheetPreview(
    SaveSheetUxState.Images(
        listOf(PreviewImage),
        collections = PreviewPicker,
        quality = QualityChoice(SaveQuality.COMPRESSED, true, 1024, 95),
    ),
)

@ReferenceDevicePreview
@Composable
private fun SaveSheetSeveralPreview() {
    val screenshot = PreviewImage.copy(screenshot = Screenshot("Instagram"))
    val images = listOf(screenshot.copy(crop = CropRect(0, 351, 1080, 1076)), screenshot.copy(needsCheck = true), PreviewImage)
    SheetPreview(SaveSheetUxState.Images(images, collections = PreviewPicker))
}

@ReferenceDevicePreview
@Composable
private fun SaveSheetOfflinePreview() = SheetPreview(
    SaveSheetUxState.Images(
        listOf(PreviewImage),
        collections = PreviewPicker.copy(canCreate = false),
        waiting = WaitingNote.SERVER_UNREACHABLE,
    ),
)

@ReferenceDevicePreview
@Composable
private fun SaveSheetRefusedPreview() = SheetPreview(
    SaveSheetUxState.Images(
        listOf(PreviewImage, SheetImage.Refused(ImageProblem.FileTooLarge("74 MB", "35 MB")), SheetImage.Preparing),
        collections = PreviewPicker.copy(newCollection = NewCollectionField("Mountains", null)),
    ),
)

@ReferenceDevicePreview
@Composable
private fun SaveSheetNothingPreview() =
    SheetPreview(SaveSheetUxState.Images(listOf(SheetImage.Refused(ImageProblem.Local(Refusal.NOT_SUPPORTED)))))

@ReferenceDevicePreview
@Composable
private fun SaveSheetNotConnectedPreview() = SheetPreview(SaveSheetUxState.NotConnected)
