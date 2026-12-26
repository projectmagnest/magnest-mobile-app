package io.projectmagnest.saving.ui.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.projectmagnest.editing.CollectionPicker
import io.projectmagnest.editing.CollectionPickerActions
import io.projectmagnest.editing.CollectionPickerList
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_collection_choose
import io.projectmagnest.savingui.resources.saving_collection_choose_all
import io.projectmagnest.savingui.resources.saving_collection_new_later
import org.jetbrains.compose.resources.stringResource

/** Where the images go (MOB-IMG-2). */
@Composable
internal fun CollectionPickerSection(picker: CollectionPicker, imageCount: Int, intents: SaveSheetViewModelContract) {
    val label = if (imageCount == 1) {
        stringResource(Res.string.saving_collection_choose)
    } else {
        stringResource(Res.string.saving_collection_choose_all, imageCount)
    }
    Column(verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall)) {
        Text(label, style = MagnestTheme.typography.bodyMedium, color = MagnestTheme.colors.textSecondary)
        CollectionPickerList(
            picker,
            remember(intents) {
                CollectionPickerActions(
                    onSearchChange = intents::onSearchChange,
                    onPicked = intents::onCollectionPicked,
                    onNew = intents::onNewCollection,
                    onNameChange = intents::onNewCollectionNameChange,
                    onNameDone = intents::onSave,
                    onNameDismissed = intents::onNewCollectionDismissed,
                )
            },
        )
        if (!picker.canCreate) SheetNote(stringResource(Res.string.saving_collection_new_later))
    }
}
