package io.projectmagnest.settings.ui.screen

import io.projectmagnest.libui.ui.compose.uikit.LocalBottomOverlap
import io.projectmagnest.settingsui.resources.settings_wifi_only_off
import io.projectmagnest.settingsui.resources.settings_wifi_only_on
import io.projectmagnest.settingsui.resources.settings_wifi_only
import io.projectmagnest.libui.ui.compose.uikit.MagnestSwitchRow
import io.projectmagnest.settingsui.resources.settings_uploads_waiting
import io.projectmagnest.settingsui.resources.settings_uploads_none
import io.projectmagnest.settingsui.resources.settings_upload_queue
import io.projectmagnest.settingsui.resources.settings_uploads
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.libui.ui.compose.statusbar.AppMenuItem
import io.projectmagnest.libui.ui.compose.statusbar.AppMenuSheetContent
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonSize
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.settings.domain.AddressPlace
import io.projectmagnest.settings.domain.AddressStatus
import io.projectmagnest.settings.domain.SettingsAddress
import io.projectmagnest.settingsui.resources.Res
import io.projectmagnest.settingsui.resources.settings_account
import io.projectmagnest.settingsui.resources.settings_add_address
import io.projectmagnest.settingsui.resources.settings_address_line
import io.projectmagnest.settingsui.resources.settings_address_more
import io.projectmagnest.settingsui.resources.settings_addresses
import io.projectmagnest.settingsui.resources.settings_addresses_note
import io.projectmagnest.settingsui.resources.settings_change_server
import io.projectmagnest.settingsui.resources.settings_hint_home
import io.projectmagnest.settingsui.resources.settings_hint_later
import io.projectmagnest.settingsui.resources.settings_move_down
import io.projectmagnest.settingsui.resources.settings_move_up
import io.projectmagnest.settingsui.resources.settings_place_home
import io.projectmagnest.settingsui.resources.settings_place_internet
import io.projectmagnest.settingsui.resources.settings_place_tailscale
import io.projectmagnest.settingsui.resources.settings_remove
import io.projectmagnest.settingsui.resources.settings_server
import io.projectmagnest.settingsui.resources.settings_sign_out
import io.projectmagnest.settingsui.resources.settings_status_certificate
import io.projectmagnest.settingsui.resources.settings_status_in_use
import io.projectmagnest.settingsui.resources.settings_status_not_allowed
import io.projectmagnest.settingsui.resources.settings_status_other_server
import io.projectmagnest.settingsui.resources.settings_status_tailscale_off
import io.projectmagnest.settingsui.resources.settings_title
import io.projectmagnest.settingsui.resources.settings_user

/**
 * The server, its addresses and the account (MOB-CONN-5, 6, 10).
 *
 * @param onBack for the settings on top of another screen; as a main part of the app they have none.
 * @param startsAdding opens "Add an address" at once.
 * @param onAddingDone that dialog was closed.
 */
@Composable
fun SettingsScreen(
    onHomeNetworkNeeded: (address: String) -> Unit,
    onUploads: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    startsAdding: Boolean = false,
    onAddingDone: () -> Unit = {},
    viewModel: SettingsViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val latestOnHomeNetworkNeeded by rememberUpdatedState(onHomeNetworkNeeded)
    val latestOnAddingDone by rememberUpdatedState(onAddingDone)
    val latestOnBack by rememberUpdatedState(onBack)
    DisposableEffect(viewModel) {
        viewModel.uiCallbacks = object : SettingsViewModelContract.UiCallbacks {
            override fun openHomeNetwork(address: String) = latestOnHomeNetworkNeeded(address)
            override fun onAddingDone() = latestOnAddingDone()
        }
        onDispose { viewModel.uiCallbacks = null }
    }
    if (startsAdding) LaunchedEffect(viewModel) { viewModel.onAddAddress() }
    LifecycleResumeEffect(viewModel) {
        viewModel.onResumed()
        onPauseOrDispose {}
    }

    val title = stringResource(Res.string.settings_title)
    val hasBack = onBack != null
    SetAppStatusBar(remember(title, hasBack) { AppStatusBarConfig(title, onBack = if (hasBack) ({ latestOnBack?.invoke() }) else null) })
    SettingsContent(
        uiState = uiState,
        onAddressMenu = viewModel::onAddressMenu,
        onAddAddress = viewModel::onAddAddress,
        onHintDismissed = viewModel::onHintDismissed,
        onUploads = onUploads,
        onWifiOnlyChange = viewModel::onUploadsOnWifiOnlyChange,
        onSignOut = viewModel::onSignOut,
        onChangeServer = viewModel::onChangeServer,
        modifier = modifier,
    )
    uiState.menu?.let { AddressMenu(it, viewModel) }
    uiState.adding?.let {
        AddAddressDialog(it, viewModel::onNewAddressChanged, viewModel::onNewAddressConfirmed, viewModel::onAddingDismissed)
    }
    if (uiState.asksSignOut) SignOutDialog(uiState.openUploads, viewModel::onSignOutConfirmed, viewModel::onSignOutDismissed)
    if (uiState.asksChangeServer) {
        ChangeServerDialog(
            uiState.openUploads,
            viewModel::onChangeServerConfirmed,
            viewModel::onChangeServerDismissed,
        )
    }
}

@Composable
private fun AddressMenu(menu: AddressMenuUxState, actions: SettingsViewModelContract) {
    MagnestBottomSheet(onDismissRequest = actions::onAddressMenuDismissed) {
        val dimens = MagnestTheme.dimens
        Text(
            text = menu.address.label,
            style = MagnestTheme.typography.mono,
            color = MagnestTheme.colors.onSurface,
            modifier = Modifier.padding(horizontal = dimens.screenEdge),
        )
        AppMenuSheetContent(
            items = listOfNotNull(
                AppMenuItem(stringResource(Res.string.settings_move_up), actions::onMoveUp).takeIf { menu.canMoveUp },
                AppMenuItem(stringResource(Res.string.settings_move_down), actions::onMoveDown).takeIf { menu.canMoveDown },
                AppMenuItem(stringResource(Res.string.settings_remove), actions::onRemove).takeIf { menu.canRemove },
            ),
            // Every entry closes the menu itself: it still has to know which address it is about.
            onClose = {},
        )
    }
}

@Composable
private fun SettingsContent(
    uiState: SettingsUxState,
    onAddressMenu: (SettingsAddress) -> Unit,
    onAddAddress: () -> Unit,
    onHintDismissed: () -> Unit,
    onUploads: () -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onChangeServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MagnestTheme.colors
    val dimens = MagnestTheme.dimens
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenEdge, vertical = dimens.spaceLarge)
            .padding(bottom = LocalBottomOverlap.current),
        verticalArrangement = Arrangement.spacedBy(dimens.screenEdge),
    ) {
        Section(stringResource(Res.string.settings_server)) {
            Panel {
                Fact(stringResource(Res.string.settings_server), uiState.server)
                uiState.userName?.let { Fact(stringResource(Res.string.settings_user), it) }
            }
        }
        Section(stringResource(Res.string.settings_addresses)) {
            Text(
                stringResource(Res.string.settings_addresses_note),
                style = MagnestTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            Column {
                uiState.addresses.forEachIndexed { index, address ->
                    AddressRow(index + 1, address, onMenu = { onAddressMenu(address) }.takeIf { uiState.canEditAddresses })
                }
            }
            if (uiState.showsHomeHint) HomeHint(onHintDismissed)
            MagnestButton(
                text = stringResource(Res.string.settings_add_address),
                onClick = onAddAddress,
                variant = MagnestButtonVariant.Secondary,
                size = MagnestButtonSize.Small,
                icon = MagnestIcons.Plus,
            )
        }
        Section(stringResource(Res.string.settings_uploads)) {
            Panel {
                val isWifiOnly = uiState.uploadsOnWifiOnly == true
                MagnestSwitchRow(
                    text = stringResource(Res.string.settings_wifi_only),
                    note = stringResource(if (isWifiOnly) Res.string.settings_wifi_only_on else Res.string.settings_wifi_only_off),
                    isOn = isWifiOnly,
                    onChange = onWifiOnlyChange,
                    enabled = uiState.uploadsOnWifiOnly != null,
                )
                HorizontalDivider(thickness = dimens.borderWidth, color = colors.outline)
                LinkRow(
                    name = stringResource(Res.string.settings_upload_queue),
                    value = if (uiState.openUploads == 0) {
                        stringResource(Res.string.settings_uploads_none)
                    } else {
                        stringResource(Res.string.settings_uploads_waiting, uiState.openUploads)
                    },
                    onClick = onUploads,
                )
            }
        }
        Section(stringResource(Res.string.settings_account)) {
            val isLeaving = uiState.isSigningOut || uiState.isChangingServer
            MagnestButton(
                text = stringResource(Res.string.settings_sign_out),
                onClick = onSignOut,
                variant = MagnestButtonVariant.Secondary,
                loading = uiState.isSigningOut,
                enabled = !isLeaving,
                modifier = Modifier.fillMaxWidth(),
            )
            MagnestButton(
                text = stringResource(Res.string.settings_change_server),
                onClick = onChangeServer,
                variant = MagnestButtonVariant.Quiet,
                loading = uiState.isChangingServer,
                enabled = !isLeaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The button to add an address is right below, so the hint needs none. */
@Composable
private fun HomeHint(onDismiss: () -> Unit) = MagnestInlineBanner(
    InlineBannerData(
        message = stringResource(Res.string.settings_hint_home),
        icon = MagnestIcons.Info,
        secondary = InlineBannerAction(stringResource(Res.string.settings_hint_later), onDismiss),
    ),
    asCard = true,
)

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall)) {
        Text(
            text = title.uppercase(),
            style = MagnestTheme.typography.labelMedium,
            color = MagnestTheme.colors.textSecondary,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

/** The frame around facts and settings that belong together. */
@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val dimens = MagnestTheme.dimens
    val shape = RoundedCornerShape(dimens.radiusLarge)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MagnestTheme.colors.background, shape)
            .border(dimens.borderWidth, MagnestTheme.colors.outline, shape)
            .padding(dimens.spaceRegular),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        content = content,
    )
}

@Composable
private fun LinkRow(name: String, value: String, onClick: () -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(MagnestTheme.dimens.radiusMedium))
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = MagnestTheme.dimens.touchTarget),
    horizontalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceMedium),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(name, style = MagnestTheme.typography.labelLarge, color = MagnestTheme.colors.onSurface, modifier = Modifier.weight(1f))
    Text(value, style = MagnestTheme.typography.bodyMedium, color = MagnestTheme.colors.textSecondary)
}

@Composable
private fun Fact(name: String, value: String) = Row(horizontalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceMedium)) {
    Text(name, style = MagnestTheme.typography.bodyLarge, color = MagnestTheme.colors.textSecondary)
    Text(
        value,
        style = MagnestTheme.typography.labelLarge,
        color = MagnestTheme.colors.onSurface,
        textAlign = TextAlign.End,
        modifier = Modifier.weight(1f),
    )
}

@Composable
private fun AddressRow(number: Int, address: SettingsAddress, onMenu: (() -> Unit)?) {
    val colors = MagnestTheme.colors
    val typography = MagnestTheme.typography
    val dimens = MagnestTheme.dimens
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = dimens.spaceMedium),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            number.toString(),
            style = typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(dimens.iconSize),
        )
        Column(
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(dimens.spaceTiny),
        ) {
            Text(address.label, style = typography.mono, color = colors.onSurface)
            val status = address.status.text()
            val place = address.place.text()
            Text(
                if (status == null) place else stringResource(Res.string.settings_address_line, place, status),
                style = typography.bodySmall,
                color = address.status.color(),
            )
        }
        if (onMenu != null) {
            IconButton(onClick = onMenu, modifier = Modifier.size(dimens.touchTarget)) {
                Icon(
                    MagnestIcons.More,
                    contentDescription = stringResource(Res.string.settings_address_more, address.label),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(dimens.iconSize),
                )
            }
        }
    }
    HorizontalDivider(thickness = dimens.borderWidth, color = colors.outline)
}

@Composable
private fun AddressPlace.text() = stringResource(
    when (this) {
        AddressPlace.HomeNetwork -> Res.string.settings_place_home
        AddressPlace.Tailscale -> Res.string.settings_place_tailscale
        AddressPlace.Internet -> Res.string.settings_place_internet
    },
)

@Composable
private fun AddressStatus.text(): String? = when (this) {
    AddressStatus.Idle -> null
    AddressStatus.InUse -> Res.string.settings_status_in_use
    AddressStatus.OtherServer -> Res.string.settings_status_other_server
    AddressStatus.BadCertificate -> Res.string.settings_status_certificate
    AddressStatus.HomeNetworkNotAllowed -> Res.string.settings_status_not_allowed
    AddressStatus.TailscaleOff -> Res.string.settings_status_tailscale_off
}?.let { stringResource(it) }

@Composable
private fun AddressStatus.color(): Color = when (this) {
    AddressStatus.Idle -> MagnestTheme.colors.textSecondary
    AddressStatus.InUse -> MagnestTheme.colors.success
    AddressStatus.OtherServer, AddressStatus.BadCertificate -> MagnestTheme.colors.errorText
    AddressStatus.HomeNetworkNotAllowed, AddressStatus.TailscaleOff -> MagnestTheme.colors.warning
}

private val previewAddresses = listOf(
    SettingsAddress("1", "192.168.1.20:8080", AddressPlace.HomeNetwork, AddressStatus.OtherServer),
    SettingsAddress("2", "home-server.tail1234.ts.net", AddressPlace.Tailscale, AddressStatus.InUse),
)

@ReferenceDevicePreview
@Composable
private fun SettingsPreview() = MagnestTheme {
    SettingsContent(SettingsUxState("192.168.1.20", "Alex", previewAddresses, canEditAddresses = true), {}, {}, {}, {}, {}, {}, {})
}

@ReferenceDevicePreview
@Composable
private fun SettingsHintPreview() = MagnestTheme {
    SettingsContent(SettingsUxState("192.168.1.20", "Alex", previewAddresses.take(1), showsHomeHint = true), {}, {}, {}, {}, {}, {}, {})
}
