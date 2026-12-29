package io.projectmagnest.editing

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
import io.projectmagnest.content.NameProblem
import io.projectmagnest.editing.resources.Res
import io.projectmagnest.editing.resources.editing_name_empty
import io.projectmagnest.editing.resources.editing_name_reserved
import io.projectmagnest.editing.resources.editing_name_taken
import io.projectmagnest.editing.resources.editing_name_too_long
import io.projectmagnest.editing.resources.editing_new
import io.projectmagnest.editing.resources.editing_new_dismiss
import io.projectmagnest.editing.resources.editing_new_name
import io.projectmagnest.editing.resources.editing_new_no_answer
import io.projectmagnest.editing.resources.editing_new_not_allowed
import io.projectmagnest.editing.resources.editing_new_unknown
import io.projectmagnest.editing.resources.editing_none
import io.projectmagnest.editing.resources.editing_none_found
import io.projectmagnest.editing.resources.editing_search
import io.projectmagnest.editing.resources.editing_sections_name_taken
import io.projectmagnest.editing.resources.editing_sections_new
import io.projectmagnest.editing.resources.editing_sections_new_dismiss
import io.projectmagnest.editing.resources.editing_sections_new_name
import io.projectmagnest.editing.resources.editing_sections_new_no_answer
import io.projectmagnest.editing.resources.editing_sections_new_unknown
import io.projectmagnest.editing.resources.editing_sections_no_section
import io.projectmagnest.editing.resources.editing_sections_none_found
import io.projectmagnest.editing.resources.editing_sections_now
import io.projectmagnest.editing.resources.editing_sections_search
import io.projectmagnest.editing.resources.editing_unsorted
import io.projectmagnest.libui.ui.compose.uikit.MagnestCheckRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestRadioRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestTextField
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** @param onNameDone the keyboard's own button in the field for the new name. */
class CollectionPickerActions(
    val onSearchChange: (String) -> Unit = {},
    val onPicked: (id: String?) -> Unit = {},
    val onNew: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onNameDone: () -> Unit = {},
    val onNameDismissed: () -> Unit = {},
)

/** What the list is about. @param nullRow the name of the row without an id. */
enum class PickerWords(
    internal val search: StringResource,
    internal val nullRow: StringResource,
    internal val none: StringResource,
    internal val noneFound: StringResource,
    internal val new: StringResource,
    internal val newName: StringResource,
    internal val newDismiss: StringResource,
) {
    Collections(
        Res.string.editing_search,
        Res.string.editing_unsorted,
        Res.string.editing_none,
        Res.string.editing_none_found,
        Res.string.editing_new,
        Res.string.editing_new_name,
        Res.string.editing_new_dismiss,
    ),
    Sections(
        Res.string.editing_sections_search,
        Res.string.editing_sections_no_section,
        Res.string.editing_sections_none_found,
        Res.string.editing_sections_none_found,
        Res.string.editing_sections_new,
        Res.string.editing_sections_new_name,
        Res.string.editing_sections_new_dismiss,
    ),
}

/**
 * The user's collections, or the sections of one, to choose from, and a new one. The one list for this in the app. **Stateless.**
 *
 * @param isMultiple ticks instead of a single choice.
 * @param isEnabled only for ticks: they are saved at once, so they need the server.
 */
@Composable
fun CollectionPickerList(
    picker: CollectionPicker,
    actions: CollectionPickerActions,
    modifier: Modifier = Modifier,
    isMultiple: Boolean = false,
    isEnabled: Boolean = true,
    words: PickerWords = PickerWords.Collections,
) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
        if (picker.search != null) {
            MagnestTextField(
                value = picker.search,
                onValueChange = actions.onSearchChange,
                placeholder = stringResource(words.search),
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
            LazyColumn(Modifier.heightIn(max = dimens.listInSheet).then(if (isMultiple) Modifier else Modifier.selectableGroup())) {
                items(picker.rows, key = { it.id.orEmpty() }) { row ->
                    val name = row.name ?: stringResource(words.nullRow)
                    val tag = if (row.isHidden) hiddenTag() else null
                    if (isMultiple) {
                        MagnestCheckRow(name, row.isSelected, {
                            actions.onPicked(row.id)
                        }, isEnabled = isEnabled, isBusy = row.isBusy, tag = tag)
                    } else {
                        val now = if (row.isNow) stringResource(Res.string.editing_sections_now) else null
                        MagnestRadioRow(name, row.isSelected, { actions.onPicked(row.id) }, note = now, tag = tag)
                    }
                }
            }
            if (picker.rows.isEmpty()) {
                Text(
                    text = stringResource(if (picker.search == null) words.none else words.noneFound),
                    style = MagnestTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = dimens.spaceRegular, vertical = dimens.spaceMedium),
                )
            }
            val field = picker.newCollection
            when {
                field != null -> NewCollectionName(field, actions, words)
                picker.canCreate -> NewCollectionRow(words, actions.onNew)
            }
        }
    }
}

@Composable
private fun NewCollectionRow(words: PickerWords, onClick: () -> Unit) {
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
        Text(stringResource(words.new), style = MagnestTheme.typography.labelLarge, color = colors.primary)
    }
}

@Composable
private fun NewCollectionName(field: NewCollectionField, actions: CollectionPickerActions, words: PickerWords) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    MagnestTextField(
        value = field.name,
        onValueChange = actions.onNameChange,
        placeholder = stringResource(words.newName),
        isError = field.problem != null,
        errorText = field.problem?.let { stringResource(it.text(words)) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { actions.onNameDone() }),
        trailingIcon = MagnestIcons.Close,
        onTrailingIconClick = actions.onNameDismissed,
        trailingIconContentDescription = stringResource(words.newDismiss),
        modifier = Modifier.focusRequester(focus).padding(MagnestTheme.dimens.spaceTiny),
    )
}

private fun NewCollectionProblem.text(words: PickerWords): StringResource {
    if (words == PickerWords.Collections) return text
    return when (this) {
        NewCollectionProblem.NoAnswer -> Res.string.editing_sections_new_no_answer
        NewCollectionProblem.Unknown -> Res.string.editing_sections_new_unknown
        NewCollectionProblem.NotAllowed -> text
        is NewCollectionProblem.Name -> if (problem == NameProblem.TAKEN) Res.string.editing_sections_name_taken else text
    }
}

private val NewCollectionProblem.text: StringResource
    get() = when (this) {
        NewCollectionProblem.NoAnswer -> Res.string.editing_new_no_answer
        NewCollectionProblem.Unknown -> Res.string.editing_new_unknown
        NewCollectionProblem.NotAllowed -> Res.string.editing_new_not_allowed
        is NewCollectionProblem.Name -> problem.text
    }

/** What is wrong with a collection's name, the same words everywhere (CORE-COL-3). */
val NameProblem.text: StringResource
    get() = when (this) {
        NameProblem.EMPTY -> Res.string.editing_name_empty
        NameProblem.TOO_LONG -> Res.string.editing_name_too_long
        NameProblem.TAKEN -> Res.string.editing_name_taken
        NameProblem.RESERVED -> Res.string.editing_name_reserved
    }

@ReferenceWidthPreview
@Composable
private fun CollectionPickerListPreview() = MagnestTheme {
    CollectionPickerList(
        CollectionPicker(
            rows = listOf(CollectionRow("a", "Mountains", true), CollectionRow("b", "Night skies", false, isBusy = true, isHidden = true)),
            newCollection = NewCollectionField("Mountains", NewCollectionProblem.Name(NameProblem.TAKEN)),
        ),
        CollectionPickerActions(),
        isMultiple = true,
    )
}
