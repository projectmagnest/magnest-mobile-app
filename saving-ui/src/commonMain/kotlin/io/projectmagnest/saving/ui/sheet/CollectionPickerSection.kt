package io.projectmagnest.saving.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestRadioRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestTextField
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.saving.domain.choices.NameProblem
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_collection_choose
import io.projectmagnest.savingui.resources.saving_collection_choose_all
import io.projectmagnest.savingui.resources.saving_collection_name_empty
import io.projectmagnest.savingui.resources.saving_collection_name_reserved
import io.projectmagnest.savingui.resources.saving_collection_name_taken
import io.projectmagnest.savingui.resources.saving_collection_name_too_long
import io.projectmagnest.savingui.resources.saving_collection_new
import io.projectmagnest.savingui.resources.saving_collection_new_dismiss
import io.projectmagnest.savingui.resources.saving_collection_new_later
import io.projectmagnest.savingui.resources.saving_collection_new_name
import io.projectmagnest.savingui.resources.saving_collection_no_answer
import io.projectmagnest.savingui.resources.saving_collection_none_found
import io.projectmagnest.savingui.resources.saving_collection_search
import io.projectmagnest.savingui.resources.saving_collection_unsorted

/** Where the images go (MOB-IMG-2). */
@Composable
internal fun CollectionPickerSection(picker: CollectionPicker, imageCount: Int, intents: SaveSheetViewModelContract) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val label = if (imageCount == 1) {
        stringResource(Res.string.saving_collection_choose)
    } else {
        stringResource(Res.string.saving_collection_choose_all, imageCount)
    }
    Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
        Text(label, style = MagnestTheme.typography.bodyMedium, color = colors.textSecondary)
        if (picker.search != null) {
            MagnestTextField(
                value = picker.search,
                onValueChange = intents::onSearchChange,
                placeholder = stringResource(Res.string.saving_collection_search),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.inputFill, RoundedCornerShape(dimens.radiusMedium))
                .border(dimens.borderWidth, colors.outline, RoundedCornerShape(dimens.radiusMedium))
                .padding(dimens.spaceTiny),
        ) {
            LazyColumn(Modifier.heightIn(max = dimens.listInSheet).selectableGroup()) {
                items(picker.rows, key = { it.id.orEmpty() }) { row ->
                    MagnestRadioRow(
                        text = row.name ?: stringResource(Res.string.saving_collection_unsorted),
                        isSelected = row.isSelected,
                        onSelect = { intents.onCollectionPicked(row.id) },
                    )
                }
            }
            if (picker.rows.isEmpty()) {
                Text(
                    text = stringResource(Res.string.saving_collection_none_found),
                    style = MagnestTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = dimens.spaceRegular, vertical = dimens.spaceMedium),
                )
            }
            val field = picker.newCollection
            when {
                field != null -> NewCollectionName(field, intents)
                picker.canCreate -> NewCollectionRow(intents::onNewCollection)
            }
        }
        if (!picker.canCreate) SheetNote(stringResource(Res.string.saving_collection_new_later))
    }
}

@Composable
private fun NewCollectionRow(onClick: () -> Unit) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.touchTarget)
            .clip(RoundedCornerShape(dimens.radiusMedium))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = dimens.spaceRegular, vertical = dimens.spaceSmall),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MagnestIcons.Plus, contentDescription = null, tint = colors.primary, modifier = Modifier.size(dimens.iconSizeSmall))
        Text(stringResource(Res.string.saving_collection_new), style = MagnestTheme.typography.labelLarge, color = colors.primary)
    }
}

@Composable
private fun NewCollectionName(field: NewCollectionField, intents: SaveSheetViewModelContract) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    MagnestTextField(
        value = field.name,
        onValueChange = intents::onNewCollectionNameChange,
        placeholder = stringResource(Res.string.saving_collection_new_name),
        isError = field.problem != null,
        errorText = field.problem?.let { stringResource(it.text) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { intents.onSave() }),
        trailingIcon = MagnestIcons.Close,
        onTrailingIconClick = intents::onNewCollectionDismissed,
        trailingIconContentDescription = stringResource(Res.string.saving_collection_new_dismiss),
        modifier = Modifier.focusRequester(focus).padding(MagnestTheme.dimens.spaceTiny),
    )
}

private val NewCollectionProblem.text: StringResource
    get() = when (this) {
        NewCollectionProblem.NoAnswer -> Res.string.saving_collection_no_answer
        is NewCollectionProblem.Name -> when (problem) {
            NameProblem.EMPTY -> Res.string.saving_collection_name_empty
            NameProblem.TOO_LONG -> Res.string.saving_collection_name_too_long
            NameProblem.TAKEN -> Res.string.saving_collection_name_taken
            NameProblem.RESERVED -> Res.string.saving_collection_name_reserved
        }
    }
