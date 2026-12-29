package io.projectmagnest.item.ui.screen

import io.projectmagnest.itemui.resources.item_move_to_trash
import io.projectmagnest.itemui.resources.item_keep_original_failed
import io.projectmagnest.itemui.resources.item_before_compressing
import io.projectmagnest.itemui.resources.item_compress_short
import io.projectmagnest.itemui.resources.item_compress_suggestion
import io.projectmagnest.itemui.resources.item_keep_original
import io.projectmagnest.itemui.resources.item_compressed_to
import io.projectmagnest.itemui.resources.item_compressed_settings
import io.projectmagnest.content.CompressionDetails
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomMessageHost
import io.projectmagnest.libui.ui.compose.uikit.BottomMessageData
import io.projectmagnest.itemui.resources.item_collections_undo
import io.projectmagnest.itemui.resources.item_collections_removed
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.itemui.resources.item_save_to_phone
import io.projectmagnest.itemui.resources.item_share
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import io.projectmagnest.content.ScreenshotOf
import io.projectmagnest.itemui.resources.Res
import io.projectmagnest.itemui.resources.item_collections
import io.projectmagnest.itemui.resources.item_compressed
import io.projectmagnest.itemui.resources.item_description
import io.projectmagnest.itemui.resources.item_details_no_connection
import io.projectmagnest.itemui.resources.item_file_size
import io.projectmagnest.itemui.resources.item_format
import io.projectmagnest.itemui.resources.item_not_allowed
import io.projectmagnest.itemui.resources.item_original
import io.projectmagnest.itemui.resources.item_pixels
import io.projectmagnest.itemui.resources.item_saved_on
import io.projectmagnest.itemui.resources.item_screenshot
import io.projectmagnest.itemui.resources.item_screenshot_of
import io.projectmagnest.itemui.resources.item_size
import io.projectmagnest.itemui.resources.item_source
import io.projectmagnest.itemui.resources.item_title
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.text.day
import io.projectmagnest.libui.ui.text.fileSize
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** Everything about the image (MOB-LIB-8), its texts to be changed (MOB-LIB-9). What cannot be shown now is said above it. */
@Composable
internal fun ItemDetailsSheet(
    about: ItemAbout,
    texts: ItemTexts?,
    hint: ItemHint?,
    actions: TextActions,
    collections: ItemCollections?,
    collectionActions: ItemCollectionIntents,
    compressing: ItemCompressing,
    canChange: Boolean,
    compressActions: ItemCompressIntents,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onTrash: () -> Unit,
    onDismiss: () -> Unit,
) = MagnestBottomSheet(onDismissRequest = onDismiss) {
    val removed = collections?.removedFrom
    // The message of the host lies below this sheet.
    MagnestBottomMessageHost(
        data = removed?.let {
            BottomMessageData(
                it.number,
                stringResource(Res.string.item_collections_removed, it.name),
                stringResource(Res.string.item_collections_undo),
            )
        },
        onAction = collectionActions::onRemovalUndone,
        onTimeout = { removed?.let { collectionActions.onRemovalNoticeSeen(it.number) } },
        modifier = Modifier.weight(1f, fill = false),
    ) {
        Details(
            about,
            texts,
            hint,
            actions,
            collections,
            onRemoveFrom = collectionActions::onRemovedFrom,
            onSections = collectionActions::onSectionsOpened,
            onAddTo = collectionActions::onChooserOpened,
            compressing = compressing,
            canChange = canChange,
            onCompress = compressActions::onCompress,
            onKeepOriginal = compressActions::onKeepOriginal,
            onShare = onShare,
            onSave = onSave,
            onTrash = onTrash,
        )
    }
}

@Composable
private fun Details(
    about: ItemAbout,
    texts: ItemTexts?,
    hint: ItemHint?,
    actions: TextActions = TextActions(),
    collections: ItemCollections? = null,
    onRemoveFrom: (id: String) -> Unit = {},
    onSections: (id: String) -> Unit = {},
    onAddTo: () -> Unit = {},
    compressing: ItemCompressing = ItemCompressing(),
    canChange: Boolean = true,
    onCompress: () -> Unit = {},
    onKeepOriginal: () -> Unit = {},
    onShare: () -> Unit = {},
    onSave: () -> Unit = {},
    onTrash: () -> Unit = {},
) {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = dimens.screenEdge, end = dimens.screenEdge, bottom = dimens.spaceLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
    ) {
        when (hint) {
            ItemHint.NoConnection -> Hint(stringResource(Res.string.item_details_no_connection), InlineBannerStyle.Warning)
            ItemHint.NotAllowed -> Hint(stringResource(Res.string.item_not_allowed), InlineBannerStyle.Error)
            ItemHint.Loading, null -> Unit
        }
        if (texts != null) {
            ItemTextFields(texts, actions)
        } else {
            if (about.title != null) Section(stringResource(Res.string.item_title)) { Body(about.title) }
            if (about.description != null) Section(stringResource(Res.string.item_description)) { Body(about.description) }
        }
        if (collections != null) {
            Section(stringResource(Res.string.item_collections)) { ItemCollectionChips(collections, onRemoveFrom, onSections, onAddTo) }
        }
        if (texts != null || about.title != null || about.collections != null) {
            HorizontalDivider(thickness = dimens.borderWidth, color = MagnestTheme.colors.outline)
        }
        Facts(about)
        if (compressing.isSuggested && about.bytes != null) Suggestion(about.bytes, compressing, canChange, onCompress, onKeepOriginal)
        if (hint == ItemHint.Loading) MagnestLoader(MagnestTheme.colors.primary, Modifier.align(Alignment.CenterHorizontally))
        MagnestButtonRow {
            val button = Modifier.weight(1f).fillMaxHeight()
            MagnestButton(stringResource(Res.string.item_share), onShare, button, MagnestButtonVariant.Secondary, icon = MagnestIcons.Share)
            MagnestButton(
                stringResource(Res.string.item_save_to_phone),
                onSave,
                button,
                MagnestButtonVariant.Secondary,
                icon = MagnestIcons.Download,
            )
        }
        MagnestButton(
            stringResource(Res.string.item_move_to_trash),
            onTrash,
            Modifier.fillMaxWidth(),
            MagnestButtonVariant.QuietNegative,
            icon = MagnestIcons.Trash,
            enabled = canChange,
        )
    }
}

@Composable
private fun Hint(message: String, style: InlineBannerStyle) =
    MagnestInlineBanner(InlineBannerData(message, MagnestIcons.Info, style = style), asCard = true)

@Composable
private fun Section(
    title: String,
    content: @Composable () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceTiny)) {
    Text(title, Modifier.semantics { heading() }, MagnestTheme.colors.textSecondary, style = MagnestTheme.typography.labelMedium)
    content()
}

@Composable
private fun Body(text: String) = SelectionContainer {
    Text(text, color = MagnestTheme.colors.onSurface, style = MagnestTheme.typography.bodyLarge)
}

@Composable
private fun Facts(about: ItemAbout) = Column(verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall)) {
    Fact(stringResource(Res.string.item_size), stringResource(Res.string.item_pixels, about.width, about.height))
    if (about.format != null) {
        val stored = if (about.isCompressed) Res.string.item_compressed else Res.string.item_original
        Fact(stringResource(Res.string.item_format), stringResource(stored, about.format))
    }
    if (about.bytes != null) Fact(stringResource(Res.string.item_file_size), fileSize(about.bytes))
    about.compression?.let { Compression(it) }
    Fact(stringResource(Res.string.item_saved_on), day(about.savedAt))
    if (about.screenshot != null) {
        val app = about.screenshot.app
        Text(
            text = if (app == null) stringResource(Res.string.item_screenshot) else stringResource(Res.string.item_screenshot_of, app),
            style = MagnestTheme.typography.bodyMedium,
            color = MagnestTheme.colors.textSecondary,
        )
    }
    if (about.sourceUrl != null) Source(about.sourceUrl)
}

/** The settings it was compressed with, and what it was before (CORE-COMP-1). */
@Composable
private fun Compression(compression: CompressionDetails) {
    compression.settings?.let {
        Fact(stringResource(Res.string.item_compressed_to), stringResource(Res.string.item_compressed_settings, it.maxSide, it.quality))
    }
    val width = compression.originalWidth
    val height = compression.originalHeight
    val pixels = if (width != null && height != null) stringResource(Res.string.item_pixels, width, height) else null
    val before = listOfNotNull(pixels, compression.originalSize?.let { fileSize(it) })
    if (before.isNotEmpty()) Fact(stringResource(Res.string.item_before_compressing), before.joinToString(", "))
}

/** A quiet line that blocks nothing (CORE-COMP-2). */
@Composable
private fun Suggestion(
    bytes: Long,
    compressing: ItemCompressing,
    canChange: Boolean,
    onCompress: () -> Unit,
    onKeepOriginal: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall)) {
    val style = MagnestTheme.typography.bodyMedium
    Text(stringResource(Res.string.item_compress_suggestion, fileSize(bytes)), color = MagnestTheme.colors.textSecondary, style = style)
    if (compressing.hasKeepFailed) {
        Text(stringResource(Res.string.item_keep_original_failed), color = MagnestTheme.colors.errorText, style = style)
    }
    MagnestButtonRow {
        val button = Modifier.weight(1f).fillMaxHeight()
        val isEnabled = canChange && !compressing.isRunning && !compressing.isKeeping
        MagnestButton(
            stringResource(Res.string.item_compress_short),
            onCompress,
            button,
            MagnestButtonVariant.Secondary,
            enabled = isEnabled,
        )
        MagnestButton(
            stringResource(Res.string.item_keep_original),
            onKeepOriginal,
            button,
            MagnestButtonVariant.Secondary,
            enabled = isEnabled,
            loading = compressing.isKeeping,
        )
    }
}

/** Read out as one: "Size, 2400 × 3000 px". */
@Composable
private fun Fact(name: String, value: String) = Row(
    modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceRegular),
) {
    Text(name, color = MagnestTheme.colors.textSecondary, style = MagnestTheme.typography.bodyMedium)
    Text(
        text = value,
        modifier = Modifier.weight(1f),
        color = MagnestTheme.colors.onSurface,
        textAlign = TextAlign.End,
        style = MagnestTheme.typography.bodyMedium,
    )
}

/** Only a web address is a link: another app could have saved the image with anything. */
@Composable
private fun Source(url: String) {
    val link = TextLinkStyles(SpanStyle(color = MagnestTheme.colors.primary))
    val text = buildAnnotatedString {
        if (isWebAddress(url)) withLink(LinkAnnotation.Url(url, link)) { append(url) } else append(url)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceRegular)) {
        Text(stringResource(Res.string.item_source), color = MagnestTheme.colors.textSecondary, style = MagnestTheme.typography.bodyMedium)
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            color = MagnestTheme.colors.onSurface,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MagnestTheme.typography.bodyMedium,
        )
    }
}

internal fun isWebAddress(url: String) = url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

@Composable
private fun PreviewOf(
    about: ItemAbout,
    texts: ItemTexts? = null,
    hint: ItemHint? = null,
    collections: ItemCollections? = null,
) = MagnestTheme {
    Column(Modifier.background(MagnestTheme.colors.surface).padding(top = MagnestTheme.dimens.screenEdge)) {
        Details(about, texts, hint, collections = collections)
    }
}

private val PreviewAbout = ItemAbout(Instant.fromEpochSeconds(1_796_300_000), 2400, 3000)

@ReferenceDevicePreview
@Composable
private fun ItemDetailsPreview() = PreviewOf(
    PreviewAbout.copy(
        title = "First light over the ridge",
        description = "Taken from the hut at six, before the clouds came up the valley.",
        collections = listOf("Mountains", "Autumn palette"),
        format = "WebP",
        isCompressed = true,
        bytes = 421_888,
        sourceUrl = "https://example.org/alps/morning",
        screenshot = ScreenshotOf("Instagram"),
    ),
    ItemTexts(
        ItemText("First light over the ridge", isSaved = true),
        ItemText("Taken from the hut at six, before the clouds came up the valley."),
        isEnabled = true,
    ),
    collections = ItemCollections(listOf(CollectionChip("a", "Mountains"), CollectionChip("b", "Autumn palette")), isEnabled = true),
)

@ReferenceDevicePreview
@Composable
private fun ItemDetailsSuggestionPreview() = MagnestTheme {
    Column(Modifier.background(MagnestTheme.colors.surface).padding(top = MagnestTheme.dimens.screenEdge)) {
        val about = PreviewAbout.copy(format = "JPEG", bytes = 3_355_443)
        Details(about, null, null, compressing = ItemCompressing(canCompress = true, isSuggested = true))
    }
}

@ReferenceDevicePreview
@Composable
private fun ItemDetailsOfflinePreview() = PreviewOf(PreviewAbout, hint = ItemHint.NoConnection)
