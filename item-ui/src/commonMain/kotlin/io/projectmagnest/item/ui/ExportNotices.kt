package io.projectmagnest.item.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import io.projectmagnest.item.domain.export.ExportFailure
import io.projectmagnest.item.domain.export.ExportNotice
import io.projectmagnest.item.domain.export.ImageExport
import io.projectmagnest.itemui.resources.Res
import io.projectmagnest.itemui.resources.item_export_gone
import io.projectmagnest.itemui.resources.item_export_no_connection
import io.projectmagnest.itemui.resources.item_export_phone
import io.projectmagnest.itemui.resources.item_export_signed_out
import io.projectmagnest.itemui.resources.item_not_allowed
import io.projectmagnest.itemui.resources.item_not_saved
import io.projectmagnest.itemui.resources.item_not_shared
import io.projectmagnest.itemui.resources.item_saved_to_phone
import io.projectmagnest.itemui.resources.item_saving_to_phone
import io.projectmagnest.libui.host.HostExtension
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarData
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarHost
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarStyle
import org.jetbrains.compose.resources.stringResource

/** How saving and sharing went, on every screen: saving goes on after the image was closed. */
@Inject
@ContributesIntoSet(AppScope::class)
class ExportNotices internal constructor(private val export: ImageExport) : HostExtension {

    override val order: Int = ORDER

    @Composable
    override fun Wrap(navController: NavHostController, content: @Composable () -> Unit) {
        val notice by export.notice.collectAsStateWithLifecycle()
        TopSnackbarHost(
            data = notice?.toSnackbarData(),
            onClose = export::dismissNotice,
            onDismiss = export::dismissNotice,
            content = content,
        )
    }

    private companion object {
        /** Inside the session's. */
        const val ORDER = 50
    }
}

@Composable
private fun ExportNotice.toSnackbarData(): TopSnackbarData = when (this) {
    ExportNotice.Saving ->
        TopSnackbarData(stringResource(Res.string.item_saving_to_phone), icon = MagnestIcons.Download, showClose = true)
    ExportNotice.Saved ->
        TopSnackbarData(stringResource(Res.string.item_saved_to_phone), style = TopSnackbarStyle.Success, icon = MagnestIcons.CheckCircle)
    is ExportNotice.NotSaved -> failed(stringResource(Res.string.item_not_saved), failure)
    is ExportNotice.NotShared -> failed(stringResource(Res.string.item_not_shared), failure)
}

@Composable
private fun failed(title: String, failure: ExportFailure) = TopSnackbarData(
    title = title,
    description = stringResource(
        when (failure) {
            ExportFailure.NoConnection -> Res.string.item_export_no_connection
            ExportFailure.SignedOut -> Res.string.item_export_signed_out
            ExportFailure.NotAllowed -> Res.string.item_not_allowed
            ExportFailure.Gone -> Res.string.item_export_gone
            ExportFailure.Phone -> Res.string.item_export_phone
        },
    ),
    style = TopSnackbarStyle.Error,
    icon = MagnestIcons.ErrorCircle,
    showClose = true,
)
