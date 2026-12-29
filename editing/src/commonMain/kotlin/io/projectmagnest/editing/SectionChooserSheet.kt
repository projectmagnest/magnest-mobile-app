package io.projectmagnest.editing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
import io.projectmagnest.editing.resources.Res
import io.projectmagnest.editing.resources.editing_retry
import io.projectmagnest.editing.resources.editing_sections_cancel
import io.projectmagnest.editing.resources.editing_sections_images
import io.projectmagnest.editing.resources.editing_sections_leaving
import io.projectmagnest.editing.resources.editing_sections_move
import io.projectmagnest.editing.resources.editing_sections_not_loaded
import io.projectmagnest.editing.resources.editing_sections_title
import io.projectmagnest.editing.resources.editing_selected_offline
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenuItem
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The words "Move to section", for a menu, a button or a chip. */
@Composable
fun moveToSectionLabel(): String = stringResource(Res.string.editing_sections_title)

@Composable
fun moveToSectionMenuItem(isEnabled: Boolean, onClick: () -> Unit) =
    MagnestMenuItem(moveToSectionLabel(), MagnestIcons.Section, isEnabled = isEnabled, onClick = onClick)

/** It opens once the sections are loaded: a sheet that grows afterwards stays half off the screen. */
@Composable
fun SectionChooserSheet(chooser: SectionChooser, intents: SectionChooserIntents) {
    if (chooser.names != null || chooser.hasFailed) {
        MagnestBottomSheet(onDismissRequest = intents::onSectionChooserDismissed) { Chooser(chooser, intents) }
    }
    if (chooser.isLeaving) {
        DiscardDialog(
            stringResource(Res.string.editing_sections_leaving),
            intents::onSectionChooserKept,
            intents::onSectionChooserDiscarded,
        )
    }
}

@Composable
private fun ColumnScope.Chooser(chooser: SectionChooser, intents: SectionChooserIntents) {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(start = dimens.screenEdge, end = dimens.screenEdge, bottom = dimens.spaceLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
    ) {
        Text(
            text = stringResource(Res.string.editing_sections_title),
            style = MagnestTheme.typography.titleLarge,
            color = MagnestTheme.colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            pluralStringResource(Res.plurals.editing_sections_images, chooser.images, chooser.images, chooser.collection.name),
            style = MagnestTheme.typography.bodyMedium,
            color = MagnestTheme.colors.textSecondary,
        )
        val picker = chooser.toPicker()
        if (picker != null) {
            CollectionPickerList(picker, intents.pickerActions(), words = PickerWords.Sections)
        } else {
            MagnestInlineBanner(
                InlineBannerData(
                    stringResource(Res.string.editing_sections_not_loaded),
                    MagnestIcons.AlertTriangle,
                    primary = InlineBannerAction(stringResource(Res.string.editing_retry), intents::onSectionsRetry),
                ),
                asCard = true,
            )
        }
        if (!chooser.canEdit) {
            Text(
                stringResource(Res.string.editing_selected_offline),
                style = MagnestTheme.typography.bodyMedium,
                color = MagnestTheme.colors.textSecondary,
            )
        }
        val isCreating = chooser.newSection?.isCreating == true
        MagnestButtonRow {
            val button = Modifier.weight(1f).fillMaxHeight()
            MagnestButton(
                stringResource(Res.string.editing_sections_cancel),
                intents::onSectionChooserDismissed,
                button,
                MagnestButtonVariant.Quiet,
                enabled = !isCreating,
            )
            MagnestButton(
                stringResource(Res.string.editing_sections_move),
                intents::onSectionChosen,
                button,
                enabled = chooser.canMove,
                loading = isCreating,
            )
        }
    }
}

private fun SectionChooserIntents.pickerActions() = CollectionPickerActions(
    onSearchChange = ::onSectionSearch,
    onPicked = ::onSectionPicked,
    onNew = ::onNewSectionName,
    onNameChange = ::onNewSectionNameChange,
    onNameDone = ::onNewSectionNameDone,
    onNameDismissed = ::onNewSectionNameDismissed,
)

private object NoIntents : SectionChooserIntents {
    override fun onSectionSearch(text: String) = Unit
    override fun onSectionPicked(id: String?) = Unit
    override fun onSectionsRetry() = Unit
    override fun onNewSectionName() = Unit
    override fun onNewSectionNameChange(name: String) = Unit
    override fun onNewSectionNameDone() = Unit
    override fun onNewSectionNameDismissed() = Unit
    override fun onSectionChosen() = Unit
    override fun onSectionChooserDismissed() = Unit
    override fun onSectionChooserKept() = Unit
    override fun onSectionChooserDiscarded() = Unit
}

@ReferenceDevicePreview
@Composable
private fun SectionChooserPreview() = MagnestTheme {
    Column(Modifier.background(MagnestTheme.colors.surface).padding(top = MagnestTheme.dimens.screenEdge)) {
        val names = listOf("Peaks", "Lakes", "Forests", "Snow").map { NamedSection(it, it) }
        Chooser(SectionChooser(NamedCollection("m", "Mountains"), 3, now = null, names = names, picked = "Lakes"), NoIntents)
    }
}
