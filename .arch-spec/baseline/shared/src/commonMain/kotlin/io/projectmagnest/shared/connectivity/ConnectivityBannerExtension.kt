package io.projectmagnest.shared.connectivity

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.connectivity.banner.ConnectivityBanner
import io.projectmagnest.connectivity.banner.ConnectivityBannerController
import io.projectmagnest.libui.host.HostExtension
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarData
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarHost
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.shared.resources.Res
import io.projectmagnest.shared.resources.connectivity_offline_message
import io.projectmagnest.shared.resources.connectivity_offline_title
import io.projectmagnest.shared.resources.connectivity_restored_title

/**
 * The connectivity banner layer of the host: below session and access notices, above screen banners (order 30).
 * Offline carries retry + close and stays until closed or recovered; Restored has no close and times out
 * (`TopSnackbarData.autoDismissMillis`). Retry is disabled while a re-probe spins.
 *
 * **Optional.** An app that shows connectivity its own way deletes this file and `connectivity_strings.xml`; the state stays
 * available from `NetworkStateWatch`.
 */
@Inject
@ContributesIntoSet(AppScope::class)
internal class ConnectivityBannerExtension(
    private val controller: ConnectivityBannerController,
) : HostExtension {

    override val order: Int = ORDER

    @Composable
    override fun Wrap(navController: NavHostController, content: @Composable () -> Unit) {
        val banner by controller.banner.collectAsStateWithLifecycle()
        val retrying by controller.retrying.collectAsStateWithLifecycle()
        TopSnackbarHost(
            data = banner?.toSnackbarData(),
            onRetry = if (retrying) null else controller::onRetry,
            onClose = controller::onDismiss,
            onDismiss = controller::onDismiss,
            content = content,
        )
    }

    private companion object {
        const val ORDER = 30
    }
}

@Composable
private fun ConnectivityBanner.toSnackbarData(): TopSnackbarData = when (this) {
    ConnectivityBanner.Offline -> TopSnackbarData(
        title = stringResource(Res.string.connectivity_offline_title),
        description = stringResource(Res.string.connectivity_offline_message),
        style = TopSnackbarStyle.Warning,
        icon = MagnestIcons.AlertTriangle,
        showRetry = true,
        showClose = true,
    )
    ConnectivityBanner.Restored -> TopSnackbarData(
        title = stringResource(Res.string.connectivity_restored_title),
        style = TopSnackbarStyle.Success,
        icon = MagnestIcons.CheckCircle,
    )
}
