package io.projectmagnest.settings.ui.screen

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestDialog
import io.projectmagnest.libui.ui.compose.uikit.MagnestTextField
import io.projectmagnest.settings.domain.AddProblem
import io.projectmagnest.settingsui.resources.Res
import io.projectmagnest.settingsui.resources.settings_add
import io.projectmagnest.settingsui.resources.settings_add_address
import io.projectmagnest.settingsui.resources.settings_add_cancel
import io.projectmagnest.settingsui.resources.settings_add_field
import io.projectmagnest.settingsui.resources.settings_add_note
import io.projectmagnest.settingsui.resources.settings_add_placeholder
import io.projectmagnest.settingsui.resources.settings_problem_already_there
import io.projectmagnest.settingsui.resources.settings_problem_certificate_expired
import io.projectmagnest.settingsui.resources.settings_problem_certificate_name
import io.projectmagnest.settingsui.resources.settings_problem_certificate_untrusted
import io.projectmagnest.settingsui.resources.settings_problem_home_network
import io.projectmagnest.settingsui.resources.settings_problem_invalid
import io.projectmagnest.settingsui.resources.settings_problem_needs_https
import io.projectmagnest.settingsui.resources.settings_problem_no_answer
import io.projectmagnest.settingsui.resources.settings_problem_not_magnest
import io.projectmagnest.settingsui.resources.settings_problem_other_server
import io.projectmagnest.settingsui.resources.settings_problem_use_https

/** Another address of the same server (MOB-CONN-5). */
@Composable
internal fun AddAddressDialog(uiState: AddAddressUxState, onChanged: (String) -> Unit, onAdd: () -> Unit, onDismiss: () -> Unit) {
    MagnestDialog(
        title = stringResource(Res.string.settings_add_address),
        message = stringResource(Res.string.settings_add_note),
        onDismissRequest = onDismiss,
        showClose = false,
    ) {
        MagnestTextField(
            value = uiState.address,
            onValueChange = onChanged,
            label = stringResource(Res.string.settings_add_field),
            placeholder = stringResource(Res.string.settings_add_placeholder),
            enabled = !uiState.isBusy,
            isError = uiState.problem != null,
            errorText = uiState.problem?.let { stringResource(it.text()) },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
        )
        MagnestButton(
            text = stringResource(Res.string.settings_add),
            onClick = onAdd,
            enabled = uiState.address.isNotBlank(),
            loading = uiState.isBusy,
            modifier = Modifier.fillMaxWidth(),
        )
        MagnestButton(
            text = stringResource(Res.string.settings_add_cancel),
            onClick = onDismiss,
            variant = MagnestButtonVariant.Quiet,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun AddAddressProblem.text(): StringResource = when (this) {
    AddAddressProblem.HomeNetworkNotAllowed -> Res.string.settings_problem_home_network
    is AddAddressProblem.Refused -> when (problem) {
        AddProblem.InvalidAddress -> Res.string.settings_problem_invalid
        AddProblem.NeedsHttps -> Res.string.settings_problem_needs_https
        AddProblem.NoAnswer -> Res.string.settings_problem_no_answer
        AddProblem.NotMagnest -> Res.string.settings_problem_not_magnest
        AddProblem.OtherServer -> Res.string.settings_problem_other_server
        AddProblem.AlreadyThere -> Res.string.settings_problem_already_there
        AddProblem.UseHttpsAddress -> Res.string.settings_problem_use_https
        AddProblem.CertificateNotTrusted -> Res.string.settings_problem_certificate_untrusted
        AddProblem.CertificateExpired -> Res.string.settings_problem_certificate_expired
        AddProblem.CertificateOtherName -> Res.string.settings_problem_certificate_name
    }
}
