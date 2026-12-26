package io.projectmagnest.settings.ui.screen

import org.jetbrains.compose.resources.StringResource
import io.projectmagnest.settingsui.resources.settings_sign_out_message
import io.projectmagnest.settingsui.resources.settings_sign_out_title
import io.projectmagnest.settingsui.resources.settings_sign_out
import io.projectmagnest.settingsui.resources.settings_change_uploads
import org.jetbrains.compose.resources.pluralStringResource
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

/** Only while images wait: they would be lost (MOB-CONN-10). */
@Composable
internal fun SignOutDialog(openUploads: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) = LeaveDialog(
    title = Res.string.settings_sign_out_title,
    message = pluralStringResource(Res.plurals.settings_sign_out_message, openUploads, openUploads),
    confirm = Res.string.settings_sign_out,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)

/** The addresses have to be typed again afterwards, so one tap is not enough (MOB-CONN-10). */
@Composable
internal fun ChangeServerDialog(openUploads: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) = LeaveDialog(
    title = Res.string.settings_change_title,
    message = listOfNotNull(
        stringResource(Res.string.settings_change_message),
        if (openUploads > 0) pluralStringResource(Res.plurals.settings_change_uploads, openUploads, openUploads) else null,
    ).joinToString(" "),
    confirm = Res.string.settings_change_server,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)

@Composable
private fun LeaveDialog(title: StringResource, message: String, confirm: StringResource, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    MagnestDialog(title = stringResource(title), message = message, onDismissRequest = onDismiss, showClose = false) {
        MagnestButton(
            text = stringResource(confirm),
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
private fun SignOutPreview() = MagnestTheme { SignOutDialog(3, {}, {}) }

@ReferenceDevicePreview
@Composable
private fun ChangeServerPreview() = MagnestTheme { ChangeServerDialog(3, {}, {}) }
