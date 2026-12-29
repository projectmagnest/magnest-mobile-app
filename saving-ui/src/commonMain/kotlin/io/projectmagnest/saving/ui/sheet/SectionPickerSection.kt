package io.projectmagnest.saving.ui.sheet

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import io.projectmagnest.editing.CollectionPicker
import io.projectmagnest.editing.CollectionPickerActions
import io.projectmagnest.editing.CollectionPickerList
import io.projectmagnest.editing.CollectionRow
import io.projectmagnest.editing.PickerWords
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_section_gone
import io.projectmagnest.savingui.resources.saving_section_in
import io.projectmagnest.savingui.resources.saving_section_list_closed
import io.projectmagnest.savingui.resources.saving_section_list_open
import io.projectmagnest.savingui.resources.saving_section_none
import org.jetbrains.compose.resources.stringResource

/** The section of the chosen collection (CORE-SEC-9): one line, and the list only when the user wants it. */
@Composable
internal fun SectionPickerSection(section: SectionChoice, intents: SaveSheetViewModelContract) {
    val label = stringResource(Res.string.saving_section_in, section.collection)
    val view = remember { BringIntoViewRequester() }
    val isOpen = section.picker != null
    var isSearching by remember { mutableStateOf(false) }
    val keyboard = if (isSearching) WindowInsets.ime.getBottom(LocalDensity.current) else 0
    // The sheet scrolls, and the list opens at its lower end. The keyboard would leave only the search visible, without what it finds.
    LaunchedEffect(isOpen, keyboard) {
        if (!isOpen) return@LaunchedEffect
        // The sheet has its new height after the next frame.
        withFrameNanos { }
        view.bringIntoView()
    }
    Column(
        Modifier.onFocusChanged {
            isSearching = it.hasFocus
        },
        verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall),
    ) {
        Text(label, style = MagnestTheme.typography.bodyMedium, color = MagnestTheme.colors.textSecondary)
        if (section.canChoose) PickedSection(section.picked ?: stringResource(Res.string.saving_section_none), label, isOpen, intents)
        section.picker?.let { picker ->
            CollectionPickerList(
                picker,
                remember(intents) {
                    CollectionPickerActions(onSearchChange = intents::onSectionSearch, onPicked = intents::onSectionPicked)
                },
                modifier = Modifier.bringIntoViewRequester(view),
                words = PickerWords.Sections,
            )
        }
        section.gone?.let { SheetNote(stringResource(Res.string.saving_section_gone, it)) }
    }
}

@Composable
private fun PickedSection(name: String, label: String, isOpen: Boolean, intents: SaveSheetViewModelContract) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val shape = RoundedCornerShape(dimens.radiusMedium)
    val state = stringResource(if (isOpen) Res.string.saving_section_list_open else Res.string.saving_section_list_closed)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.inputHeight)
            .clip(shape)
            .background(colors.inputFill)
            .border(dimens.borderWidth, if (isOpen) colors.inputBorderFocus else colors.inputBorder, shape)
            .clickable(role = Role.DropdownList, onClick = intents::onSectionsToggled)
            .semantics {
                contentDescription = "$label, $name"
                stateDescription = state
            }
            .padding(horizontal = dimens.spaceRegular),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MagnestTheme.typography.bodyLarge,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            MagnestIcons.ChevronDown,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(dimens.iconSizeSmall).rotate(if (isOpen) HALF_TURN else 0f),
        )
    }
}

private const val HALF_TURN = 180f

@ReferenceWidthPreview
@Composable
private fun SectionPickerSectionPreview() = MagnestTheme {
    Column(Modifier.background(MagnestTheme.colors.surface), verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceRegular)) {
        SectionPickerSection(SectionChoice("Mountains"), NoIntents)
        val rows = listOf(null, "Peaks", "Lakes").map { CollectionRow(it, it, isSelected = it == "Peaks") }
        SectionPickerSection(SectionChoice("Mountains", "Peaks", picker = CollectionPicker(rows, canCreate = false)), NoIntents)
    }
}
