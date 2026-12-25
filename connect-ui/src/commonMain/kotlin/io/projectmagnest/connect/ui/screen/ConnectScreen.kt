package io.projectmagnest.connect.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.connect.domain.ConnectProblem
import io.projectmagnest.connect.ui.components.withMonoAddresses
import io.projectmagnest.connect.ui.rememberSignInBrowser
import io.projectmagnest.connectui.resources.Res
import io.projectmagnest.connectui.resources.connect_action
import io.projectmagnest.connectui.resources.connect_address
import io.projectmagnest.connectui.resources.connect_example_home
import io.projectmagnest.connectui.resources.connect_example_public
import io.projectmagnest.connectui.resources.connect_intro
import io.projectmagnest.connectui.resources.connect_notice_cancelled
import io.projectmagnest.connectui.resources.connect_notice_failed
import io.projectmagnest.connectui.resources.connect_notice_no_browser
import io.projectmagnest.connectui.resources.connect_other_user_confirm
import io.projectmagnest.connectui.resources.connect_other_user_decline
import io.projectmagnest.connectui.resources.connect_other_user_message
import io.projectmagnest.connectui.resources.connect_other_user_title
import io.projectmagnest.connectui.resources.connect_password_note
import io.projectmagnest.connectui.resources.connect_problem_certificate_expired
import io.projectmagnest.connectui.resources.connect_problem_certificate_name
import io.projectmagnest.connectui.resources.connect_problem_certificate_untrusted
import io.projectmagnest.connectui.resources.connect_problem_invalid
import io.projectmagnest.connectui.resources.connect_problem_needs_https
import io.projectmagnest.connectui.resources.connect_problem_no_answer
import io.projectmagnest.connectui.resources.connect_problem_not_magnest
import io.projectmagnest.connectui.resources.connect_problem_setup
import io.projectmagnest.connectui.resources.connect_problem_too_old
import io.projectmagnest.connectui.resources.connect_problem_use_https
import io.projectmagnest.connectui.resources.connect_scan_soon
import io.projectmagnest.connectui.resources.connect_title
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestDialog
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.compose.uikit.MagnestLogo
import io.projectmagnest.libui.ui.compose.uikit.MagnestTextField
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** Enter the server's address (MOB-CONN-1). No app bar: the screen carries the logo, as in the design. */
@Composable
fun ConnectScreen(
    onConnected: () -> Unit,
    onHomeNetworkNeeded: (address: String) -> Unit,
    modifier: Modifier = Modifier,
    startsAtOnce: Boolean = false,
    viewModel: ConnectViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val latestOnConnected by rememberUpdatedState(onConnected)
    val latestOnHomeNetworkNeeded by rememberUpdatedState(onHomeNetworkNeeded)
    val latestBrowser by rememberUpdatedState(rememberSignInBrowser())
    DisposableEffect(viewModel) {
        viewModel.uiCallbacks = object : ConnectViewModelContract.UiCallbacks {
            override fun openSignInPage(url: String): Boolean = latestBrowser.open(url)
            override fun openConnected() = latestOnConnected()
            override fun openHomeNetwork(address: String) = latestOnHomeNetworkNeeded(address)
        }
        onDispose { viewModel.uiCallbacks = null }
    }
    if (startsAtOnce) LaunchedEffect(viewModel) { viewModel.onSignInAgain() }
    LifecycleResumeEffect(viewModel) {
        viewModel.onResumed()
        onPauseOrDispose {}
    }

    SetAppStatusBar(null)
    ConnectContent(uiState, onAddressChanged = viewModel::onAddressChanged, onConnect = viewModel::onConnect, modifier = modifier)
    if (uiState.asksOtherUser) OtherUserDialog(viewModel::onOtherUserConfirmed, viewModel::onOtherUserDeclined)
}

@Composable
private fun OtherUserDialog(onConfirm: () -> Unit, onDecline: () -> Unit) {
    MagnestDialog(
        title = stringResource(Res.string.connect_other_user_title),
        message = stringResource(Res.string.connect_other_user_message),
        onDismissRequest = onDecline,
        showClose = false,
    ) {
        MagnestButton(stringResource(Res.string.connect_other_user_confirm), onConfirm, Modifier.fillMaxWidth())
        MagnestButton(
            text = stringResource(Res.string.connect_other_user_decline),
            onClick = onDecline,
            modifier = Modifier.fillMaxWidth(),
            variant = MagnestButtonVariant.Secondary,
        )
    }
}

@Composable
private fun ConnectContent(
    uiState: ConnectUxState,
    onAddressChanged: (String) -> Unit,
    onConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MagnestTheme.colors
    val typography = MagnestTheme.typography
    val dimens = MagnestTheme.dimens
    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenEdge, vertical = dimens.spaceXLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.screenEdge),
    ) {
        MagnestLogo()
        Column(verticalArrangement = Arrangement.spacedBy(dimens.screenEdge)) {
            Text(
                stringResource(Res.string.connect_title),
                style = typography.headlineMedium,
                color = colors.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(introText(), style = typography.bodyMedium, color = colors.textSecondary)
        }
        uiState.notice?.let { notice ->
            MagnestInlineBanner(
                InlineBannerData(
                    message = stringResource(notice.text()),
                    icon = MagnestIcons.Info,
                    style = if (notice == ConnectNotice.Cancelled) InlineBannerStyle.Info else InlineBannerStyle.Warning,
                ),
                asCard = true,
            )
        }
        MagnestTextField(
            value = uiState.address,
            onValueChange = onAddressChanged,
            label = stringResource(Res.string.connect_address),
            enabled = !uiState.isBusy,
            isError = uiState.problem != null,
            errorText = uiState.problem?.let { stringResource(it.text()) },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { onConnect() }),
        )
        MagnestButton(
            text = stringResource(Res.string.connect_action),
            onClick = onConnect,
            enabled = uiState.address.isNotBlank(),
            loading = uiState.isBusy,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(Res.string.connect_password_note), style = typography.bodyMedium, color = colors.textSecondary)
        Spacer(Modifier.weight(1f))
        HorizontalDivider(thickness = dimens.borderWidth, color = colors.outline)
        Text(stringResource(Res.string.connect_scan_soon), style = typography.bodyMedium, color = colors.textSecondary)
    }
}

@Composable
private fun introText(): AnnotatedString {
    val examples = listOf(stringResource(Res.string.connect_example_home), stringResource(Res.string.connect_example_public))
    return withMonoAddresses(stringResource(Res.string.connect_intro, examples[0], examples[1]), examples)
}

private fun ConnectNotice.text(): StringResource = when (this) {
    ConnectNotice.Cancelled -> Res.string.connect_notice_cancelled
    ConnectNotice.Failed -> Res.string.connect_notice_failed
    ConnectNotice.NoBrowser -> Res.string.connect_notice_no_browser
}

private fun ConnectProblem.text(): StringResource = when (this) {
    ConnectProblem.InvalidAddress -> Res.string.connect_problem_invalid
    ConnectProblem.NeedsHttps -> Res.string.connect_problem_needs_https
    ConnectProblem.NoAnswer -> Res.string.connect_problem_no_answer
    ConnectProblem.NotMagnest -> Res.string.connect_problem_not_magnest
    ConnectProblem.CertificateNotTrusted -> Res.string.connect_problem_certificate_untrusted
    ConnectProblem.CertificateExpired -> Res.string.connect_problem_certificate_expired
    ConnectProblem.CertificateOtherName -> Res.string.connect_problem_certificate_name
    ConnectProblem.SetupNotFinished -> Res.string.connect_problem_setup
    ConnectProblem.UseHttpsAddress -> Res.string.connect_problem_use_https
    ConnectProblem.ServerTooOld -> Res.string.connect_problem_too_old
}

@ReferenceDevicePreview
@Composable
private fun ConnectEmptyPreview() = MagnestTheme { ConnectContent(ConnectUxState(), {}, {}) }

@ReferenceDevicePreview
@Composable
private fun ConnectProblemPreview() = MagnestTheme {
    ConnectContent(ConnectUxState("192.168.1.20:8080", problem = ConnectProblem.CertificateNotTrusted), {}, {})
}

@ReferenceDevicePreview
@Composable
private fun ConnectCancelledPreview() = MagnestTheme {
    ConnectContent(ConnectUxState("192.168.1.20:8080", notice = ConnectNotice.Cancelled), {}, {})
}

@ReferenceDevicePreview
@Composable
private fun ConnectBusyPreview() = MagnestTheme { ConnectContent(ConnectUxState("192.168.1.20:8080", isBusy = true), {}, {}) }
