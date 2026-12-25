package io.projectmagnest.settings.ui.screen

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestDialog
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.settingsui.resources.Res
import io.projectmagnest.settingsui.resources.settings_change_cancel
import io.projectmagnest.settingsui.resources.settings_change_message
import io.projectmagnest.settingsui.resources.settings_change_server
import io.projectmagnest.settingsui.resources.settings_change_title

/** The addresses have to be typed again afterwards, so one tap is not enough (MOB-CONN-10). */
@Composable
internal fun ChangeServerDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    MagnestDialog(
        title = stringResource(Res.string.settings_change_title),
        message = stringResource(Res.string.settings_change_message),
        onDismissRequest = onDismiss,
        showClose = false,
    ) {
        MagnestButton(
            text = stringResource(Res.string.settings_change_server),
            onClick = onConfirm,
            variant = MagnestButtonVariant.Negative,
            modifier = Modifier.fillMaxWidth(),
        )
        MagnestButton(
            text = stringResource(Res.string.settings_change_cancel),
            onClick = onDismiss,
            variant = MagnestButtonVariant.Quiet,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@ReferenceDevicePreview
@Composable
private fun ChangeServerPreview() = MagnestTheme { ChangeServerDialog({}, {}) }
