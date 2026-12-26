package io.projectmagnest.item.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.projectmagnest.item.domain.export.SaveFormat
import io.projectmagnest.itemui.resources.Res
import io.projectmagnest.itemui.resources.item_cancel
import io.projectmagnest.itemui.resources.item_save
import io.projectmagnest.itemui.resources.item_save_jpeg
import io.projectmagnest.itemui.resources.item_save_jpeg_about
import io.projectmagnest.itemui.resources.item_save_place
import io.projectmagnest.itemui.resources.item_save_png
import io.projectmagnest.itemui.resources.item_save_png_about
import io.projectmagnest.itemui.resources.item_save_stored
import io.projectmagnest.itemui.resources.item_save_to_phone
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestRadioRow
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.text.fileSize
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.stringResource

/** In which format the image goes to the phone, and where it will be (MOB-LIB-10). */
@Composable
internal fun ItemSaveSheet(
    choice: ItemSaveChoice,
    about: ItemAbout?,
    onChoose: (SaveFormat) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) = MagnestBottomSheet(onDismissRequest = onDismiss) { Content(choice, about, onChoose, onSave, onDismiss) }

@Composable
private fun Content(
    choice: ItemSaveChoice,
    about: ItemAbout?,
    onChoose: (SaveFormat) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = dimens.screenEdge, end = dimens.screenEdge, bottom = dimens.spaceLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
    ) {
        Text(
            text = stringResource(Res.string.item_save_to_phone),
            style = MagnestTheme.typography.headlineSmall,
            color = colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(Res.string.item_save_place, choice.name),
            color = colors.textSecondary,
            style = MagnestTheme.typography.bodyMedium,
        )
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(dimens.spaceTiny)) {
            choice.formats.forEach { format ->
                val (name, description) = texts(format, about)
                MagnestRadioRow(name, isSelected = format == choice.selected, onSelect = { onChoose(format) }, description = description)
            }
        }
        MagnestButtonRow {
            val button = Modifier.weight(1f).fillMaxHeight()
            MagnestButton(stringResource(Res.string.item_cancel), onDismiss, button, variant = MagnestButtonVariant.Quiet)
            MagnestButton(stringResource(Res.string.item_save), onSave, button)
        }
    }
}

@Composable
private fun texts(format: SaveFormat, about: ItemAbout?): Pair<String, String?> = when (format) {
    SaveFormat.STORED ->
        stringResource(Res.string.item_save_stored) to
            listOfNotNull(about?.format, about?.bytes?.let(::fileSize)).joinToString(" · ").ifEmpty { null }
    SaveFormat.JPEG -> stringResource(Res.string.item_save_jpeg) to stringResource(Res.string.item_save_jpeg_about)
    SaveFormat.PNG -> stringResource(Res.string.item_save_png) to stringResource(Res.string.item_save_png_about)
}

@ReferenceDevicePreview
@Composable
private fun ItemSaveSheetPreview() = MagnestTheme {
    Column(Modifier.background(MagnestTheme.colors.surface).padding(top = MagnestTheme.dimens.screenEdge)) {
        Content(ItemSaveChoice("First light over the ridge", SaveFormat.entries, SaveFormat.STORED), null, {}, {}, {})
    }
}
