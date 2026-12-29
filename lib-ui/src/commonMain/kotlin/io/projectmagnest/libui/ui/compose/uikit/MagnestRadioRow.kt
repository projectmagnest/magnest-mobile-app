package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/**
 * One choice of a list in which exactly one is taken. The whole row reacts. Put the rows into a `selectableGroup()`.
 *
 * @param description what the choice means, below [text].
 * @param note one word at the end, such as "now".
 */
@Composable
fun MagnestRadioRow(
    text: String,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    note: String? = null,
) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimens.touchTarget)
            .clip(RoundedCornerShape(dimens.radiusMedium))
            .then(if (isSelected) Modifier.background(colors.primaryContainer) else Modifier)
            .selectable(isSelected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = dimens.spaceRegular, vertical = dimens.spaceSmall),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = isSelected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = colors.primary, unselectedColor = colors.outlineStrong),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = text,
                style = MagnestTheme.typography.bodyLarge,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (description != null) Text(description, style = MagnestTheme.typography.bodySmall, color = colors.textSecondary)
        }
        if (note != null) Text(note, style = MagnestTheme.typography.bodySmall, color = colors.textSecondary)
    }
}

@ReferenceWidthPreview
@Composable
private fun MagnestRadioRowPreview() = MagnestTheme { MagnestRadioRow("Mountains", isSelected = true, onSelect = {}) }
