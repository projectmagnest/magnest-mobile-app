package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** A setting that is on or off, with a [note] that says what the current value means. The whole row reacts. */
@Composable
fun MagnestSwitchRow(
    text: String,
    note: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimens.touchTarget)
            .toggleable(isOn, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.spaceTiny)) {
            Text(text, style = MagnestTheme.typography.labelLarge, color = colors.onSurface)
            Text(note, style = MagnestTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Switch(
            checked = isOn,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onPrimary,
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = colors.onSurface,
                uncheckedTrackColor = colors.outlineStrong,
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@ReferenceWidthPreview
@Composable
private fun MagnestSwitchRowPreview() = MagnestTheme { MagnestSwitchRow("Upload on Wi-Fi only", "Off: any connection.", isOn = false, {}) }
