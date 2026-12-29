package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

private const val DISABLED_ALPHA = 0.5f

/**
 * One entry of a list in which any number can be ticked. The whole row reacts.
 *
 * @param description what the tick means, below [text].
 * @param maxLines more than one when [text] is a sentence and not a name.
 * @param isBusy the tick is being saved: it shows what was asked for, and cannot be changed until that is done.
 */
@Composable
fun MagnestCheckRow(
    text: String,
    isChecked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    isBusy: Boolean = false,
    tag: MagnestTagData? = null,
    description: String? = null,
    maxLines: Int = 1,
) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimens.touchTarget)
            .clip(RoundedCornerShape(dimens.radiusMedium))
            .toggleable(isChecked, enabled = isEnabled && !isBusy, role = Role.Checkbox, onValueChange = onChange)
            .alpha(if (isEnabled) 1f else DISABLED_ALPHA)
            .padding(horizontal = dimens.spaceRegular, vertical = dimens.spaceSmall),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = isChecked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = colors.primary,
                uncheckedColor = colors.outlineStrong,
                checkmarkColor = colors.onPrimary,
            ),
        )
        Column(Modifier.weight(1f)) {
            NameWithTag(text, tag, maxLines = maxLines)
            if (description != null) Text(description, style = MagnestTheme.typography.bodySmall, color = colors.textSecondary)
        }
        if (isBusy) MagnestLoader(colors.primary, diameter = dimens.iconSizeSmall)
    }
}

@ReferenceWidthPreview
@Composable
private fun MagnestCheckRowPreview() = MagnestTheme { MagnestCheckRow("Mountains", isChecked = true, onChange = {}, isBusy = true) }
