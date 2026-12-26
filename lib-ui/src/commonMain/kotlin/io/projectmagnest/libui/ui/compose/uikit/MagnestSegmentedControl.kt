package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** One of two or three short options that exclude each other, all visible at once. Stateless. */
@Composable
fun MagnestSegmentedControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(colors.inputFill, RoundedCornerShape(dimens.radiusMedium))
            .border(dimens.borderWidth, colors.outline, RoundedCornerShape(dimens.radiusMedium))
            .padding(dimens.spaceTiny)
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = index == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = dimens.buttonHeight)
                    .clip(RoundedCornerShape(dimens.radiusSmall))
                    .then(if (isSelected) Modifier.background(colors.primaryContainer) else Modifier)
                    .selectable(isSelected, role = Role.RadioButton, onClick = { onSelect(index) })
                    .padding(horizontal = dimens.spaceSmall),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option,
                    style = MagnestTheme.typography.titleSmall,
                    color = if (isSelected) colors.onSurface else colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@ReferenceWidthPreview
@Composable
private fun MagnestSegmentedControlPreview() = MagnestTheme { MagnestSegmentedControl(listOf("Original", "Compressed"), 1, {}) }
