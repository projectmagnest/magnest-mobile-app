package io.projectmagnest.item.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.projectmagnest.editing.CollectionPicker
import io.projectmagnest.editing.CollectionPickerActions
import io.projectmagnest.editing.CollectionPickerList
import io.projectmagnest.editing.CollectionRow
import io.projectmagnest.editing.DiscardDialog
import io.projectmagnest.itemui.resources.Res
import io.projectmagnest.itemui.resources.item_collections
import io.projectmagnest.itemui.resources.item_collections_add
import io.projectmagnest.itemui.resources.item_collections_at_once
import io.projectmagnest.itemui.resources.item_collections_done
import io.projectmagnest.itemui.resources.item_collections_failed
import io.projectmagnest.itemui.resources.item_collections_gone
import io.projectmagnest.itemui.resources.item_collections_leaving
import io.projectmagnest.itemui.resources.item_collections_no_connection
import io.projectmagnest.itemui.resources.item_collections_not_allowed
import io.projectmagnest.itemui.resources.item_collections_not_loaded
import io.projectmagnest.itemui.resources.item_collections_remove
import io.projectmagnest.itemui.resources.item_collections_signed_out
import io.projectmagnest.itemui.resources.item_collections_unknown
import io.projectmagnest.itemui.resources.item_retry
import io.projectmagnest.itemui.resources.item_unsorted
import io.projectmagnest.editing.moveToSectionLabel
import io.projectmagnest.libui.ui.compose.uikit.ChipAction
import io.projectmagnest.libui.ui.compose.uikit.ChipRemoval
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonSize
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestChip
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The collections of the image, each with a way out, and "Add". */
@Composable
internal fun ItemCollectionChips(
    collections: ItemCollections,
    onRemove: (id: String) -> Unit,
    onSections: (id: String) -> Unit,
    onAdd: () -> Unit,
) {
    val dimens = MagnestTheme.dimens
    Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (collections.chips.isEmpty()) {
                Text(
                    stringResource(Res.string.item_unsorted),
                    color = MagnestTheme.colors.onSurface,
                    style = MagnestTheme.typography.bodyLarge,
                )
            }
            collections.chips.forEach { chip ->
                val remove = stringResource(Res.string.item_collections_remove, chip.name)
                val move = ChipAction(moveToSectionLabel(), collections.isEnabled && !chip.isBusy) { onSections(chip.id) }
                MagnestChip(
                    listOfNotNull(chip.name, chip.section).joinToString(SECTION_SEPARATOR),
                    action = move.takeIf { collections.canMoveToSection },
                    removal = ChipRemoval(remove, chip.isBusy, collections.isEnabled) { onRemove(chip.id) },
                )
            }
            MagnestButton(
                stringResource(Res.string.item_collections_add),
                onAdd,
                variant = MagnestButtonVariant.Quiet,
                size = MagnestButtonSize.Small,
                icon = MagnestIcons.Plus,
                enabled = collections.isEnabled,
                loading = collections.isOpening,
            )
        }
        collections.problem?.let { Problem(it) }
    }
}

@Composable
private fun Problem(problem: CollectionProblem) =
    MagnestInlineBanner(InlineBannerData(stringResource(problem.text), MagnestIcons.AlertTriangle), asCard = true)

private val CollectionProblem.text: StringResource
    get() = when (this) {
        CollectionProblem.NoConnection -> Res.string.item_collections_no_connection
        CollectionProblem.Unknown -> Res.string.item_collections_unknown
        CollectionProblem.NotAllowed -> Res.string.item_collections_not_allowed
        CollectionProblem.SignedOut -> Res.string.item_collections_signed_out
        CollectionProblem.Gone -> Res.string.item_collections_gone
        CollectionProblem.Failed -> Res.string.item_collections_failed
    }

internal class ChooserActions(
    val picker: CollectionPickerActions = CollectionPickerActions(),
    val onRetry: () -> Unit = {},
    val onDone: () -> Unit = {},
    val onDismiss: () -> Unit = {},
    val onKeepEditing: () -> Unit = {},
    val onDiscard: () -> Unit = {},
)

/** Every collection to tick, and a new one. It takes the place of the details. */
@Composable
internal fun ItemChooserSheet(chooser: ItemChooser, actions: ChooserActions) {
    MagnestBottomSheet(onDismissRequest = actions.onDismiss) { Chooser(chooser, actions) }
    if (chooser.isLeaving) {
        DiscardDialog(stringResource(Res.string.item_collections_leaving), actions.onKeepEditing, actions.onDiscard)
    }
}

@Composable
private fun ColumnScope.Chooser(chooser: ItemChooser, actions: ChooserActions) {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(start = dimens.screenEdge, end = dimens.screenEdge, bottom = dimens.spaceLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
    ) {
        Text(
            text = stringResource(Res.string.item_collections),
            style = MagnestTheme.typography.titleLarge,
            color = MagnestTheme.colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.item_collections_at_once),
            style = MagnestTheme.typography.bodyMedium,
            color = MagnestTheme.colors.textSecondary,
        )
        chooser.problem?.let { Problem(it) }
        when {
            chooser.hasFailed -> MagnestInlineBanner(
                InlineBannerData(
                    stringResource(Res.string.item_collections_not_loaded),
                    MagnestIcons.AlertTriangle,
                    primary = InlineBannerAction(stringResource(Res.string.item_retry), actions.onRetry),
                ),
                asCard = true,
            )
            chooser.picker != null -> CollectionPickerList(chooser.picker, actions.picker, isMultiple = true, isEnabled = chooser.isEnabled)
        }
        MagnestButton(
            stringResource(Res.string.item_collections_done),
            actions.onDone,
            Modifier.fillMaxWidth(),
            loading = chooser.picker?.newCollection?.isCreating == true,
        )
    }
}

@ReferenceDevicePreview
@Composable
private fun ItemChooserPreview() = MagnestTheme {
    Column(Modifier.background(MagnestTheme.colors.surface).padding(top = MagnestTheme.dimens.screenEdge)) {
        val rows = listOf("Mountains" to true, "Autumn palette" to true, "Night skies" to false, "Patterns" to false)
        Chooser(ItemChooser(CollectionPicker(rows.map { (name, isIn) -> CollectionRow(name, name, isIn) })), ChooserActions())
    }
}
