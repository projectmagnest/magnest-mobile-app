package io.projectmagnest.saving.ui.queue

import io.projectmagnest.savingui.resources.saving_queue_already_saved_hidden
import io.projectmagnest.saving.ui.sheet.placeText
import io.projectmagnest.savingui.resources.saving_queue_finished_no_section
import io.projectmagnest.saving.ui.SharedPicture
import io.projectmagnest.saving.ui.imageTitle
import io.projectmagnest.savingui.resources.saving_queue_waiting_wifi
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonSize
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.saving.ui.sheet.ImageProblem
import io.projectmagnest.saving.ui.sheet.describe
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_queue_already_saved
import io.projectmagnest.savingui.resources.saving_queue_delete
import io.projectmagnest.savingui.resources.saving_queue_empty_message
import io.projectmagnest.savingui.resources.saving_queue_empty_title
import io.projectmagnest.savingui.resources.saving_queue_failed
import io.projectmagnest.savingui.resources.saving_queue_finished
import io.projectmagnest.savingui.resources.saving_queue_finished_unsorted
import io.projectmagnest.savingui.resources.saving_queue_open
import io.projectmagnest.savingui.resources.saving_queue_retry
import io.projectmagnest.savingui.resources.saving_queue_retry_now
import io.projectmagnest.savingui.resources.saving_queue_save_anyway
import io.projectmagnest.savingui.resources.saving_queue_section_finished
import io.projectmagnest.savingui.resources.saving_queue_section_open
import io.projectmagnest.savingui.resources.saving_queue_title
import io.projectmagnest.savingui.resources.saving_queue_unreachable
import io.projectmagnest.savingui.resources.saving_queue_uploading
import io.projectmagnest.savingui.resources.saving_queue_waiting
import io.projectmagnest.savingui.resources.saving_queue_waiting_server
import io.projectmagnest.savingui.resources.saving_queue_waiting_sign_in
import io.projectmagnest.savingui.resources.saving_queue_yesterday
import io.projectmagnest.savingui.resources.saving_refused_disk_full
import io.projectmagnest.savingui.resources.saving_refused_not_supported
import io.projectmagnest.savingui.resources.saving_refused_other
import io.projectmagnest.savingui.resources.saving_refused_too_large_anywhere
import io.projectmagnest.savingui.resources.saving_refused_too_many_pixels_anywhere
import io.projectmagnest.savingui.resources.saving_refused_unreadable_image
import io.projectmagnest.uploadqueue.UploadProblem

/**
 * What waits, what needs the user, and what arrived in the last day (MOB-IMG-12).
 *
 * @param onOpenImage with the collection it is opened in, `null` for the image alone.
 */
@Composable
internal fun QueueScreen(
    onBack: () -> Unit,
    onOpenImage: (itemId: String, collectionId: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QueueViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onShown(true)
        onPauseOrDispose { viewModel.onShown(false) }
    }
    val latestOnBack by rememberUpdatedState(onBack)
    val title = stringResource(Res.string.saving_queue_title)
    SetAppStatusBar(remember(title) { AppStatusBarConfig(title, onBack = { latestOnBack() }) })
    QueueContent(uiState, viewModel, onOpenImage, modifier)
}

@Composable
private fun QueueContent(
    uiState: QueueUxState,
    actions: QueueViewModelContract,
    onOpenImage: (itemId: String, collectionId: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = MagnestTheme.dimens
    Column(modifier.fillMaxSize()) {
        if (uiState.waitsForServer) {
            MagnestInlineBanner(
                InlineBannerData(
                    message = stringResource(Res.string.saving_queue_unreachable),
                    icon = MagnestIcons.AlertTriangle,
                    primary = InlineBannerAction(stringResource(Res.string.saving_queue_retry_now), actions::onRetryNow),
                    primaryIsFilled = false,
                ),
            )
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = dimens.screenEdge, vertical = dimens.spaceRegular)) {
            if (uiState.open.isNotEmpty()) {
                section(Res.string.saving_queue_section_open, uiState.open, 0.dp, actions, onOpenImage)
            } else if (!uiState.isLoading) {
                item(key = "empty") { NothingWaiting() }
            }
            if (uiState.finished.isNotEmpty()) {
                section(Res.string.saving_queue_section_finished, uiState.finished, dimens.spaceLarge, actions, onOpenImage)
            }
        }
    }
}

private fun LazyListScope.section(
    title: StringResource,
    rows: List<QueueRow>,
    topSpace: Dp,
    actions: QueueViewModelContract,
    onOpenImage: (itemId: String, collectionId: String?) -> Unit,
) {
    item(key = title.key) {
        Text(
            text = stringResource(title).uppercase(),
            style = MagnestTheme.typography.labelMedium,
            color = MagnestTheme.colors.textSecondary,
            modifier = Modifier.padding(top = topSpace).semantics { heading() },
        )
    }
    items(rows, key = { it.id }) { row ->
        Column(Modifier.animateItem()) {
            UploadRow(row, actions, onOpenImage)
            HorizontalDivider(thickness = MagnestTheme.dimens.borderWidth, color = MagnestTheme.colors.outline)
        }
    }
}

@Composable
private fun UploadRow(row: QueueRow, actions: QueueViewModelContract, onOpenImage: (itemId: String, collectionId: String?) -> Unit) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = dimens.spaceMedium), horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium)) {
        Box(Modifier.size(dimens.thumbnail).clip(RoundedCornerShape(dimens.radiusMedium)).background(colors.surfaceVariant)) {
            row.picture?.let { SharedPicture(it, row.area, contentDescription = null, Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.spaceTiny)) {
            Text(imageTitle(row.screenshot), style = MagnestTheme.typography.labelLarge, color = colors.onSurface)
            Text(row.describe(), style = MagnestTheme.typography.bodySmall, color = row.state.color())
            if (row.state is QueueRowState.Uploading) Progress(row.state.percent)
            RowActions(row, actions, onOpenImage)
        }
    }
}

/** The text above it says the percent. */
@Composable
private fun Progress(percent: Int) = LinearProgressIndicator(
    progress = { percent / 100f },
    color = MagnestTheme.colors.primary,
    trackColor = MagnestTheme.colors.outline,
    strokeCap = StrokeCap.Round,
    gapSize = 0.dp,
    drawStopIndicator = {},
    modifier = Modifier.fillMaxWidth().height(MagnestTheme.dimens.spaceTiny).clearAndSetSemantics {},
)

@Composable
private fun RowActions(row: QueueRow, actions: QueueViewModelContract, onOpenImage: (itemId: String, collectionId: String?) -> Unit) {
    val state = row.state
    if (state is QueueRowState.Uploading) return
    if (state is QueueRowState.Finished) {
        if (state.isElsewhere && state.itemId != null) {
            MagnestButton(
                text = stringResource(Res.string.saving_queue_open),
                onClick = { onOpenImage(state.itemId, null) },
                variant = MagnestButtonVariant.Quiet,
                size = MagnestButtonSize.Small,
            )
        }
        return
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall),
        modifier = Modifier.padding(top = MagnestTheme.dimens.spaceTiny),
    ) {
        if (state is QueueRowState.AlreadySaved) {
            RowButton(Res.string.saving_queue_open) { onOpenImage(state.itemId, state.collectionId) }
            RowButton(Res.string.saving_queue_save_anyway) { actions.onSaveAnyway(row.id) }
        }
        if (state is QueueRowState.Failed && state.problem.canPass) RowButton(Res.string.saving_queue_retry) { actions.onRetry(row.id) }
        RowButton(Res.string.saving_queue_delete) { actions.onDelete(row.id) }
    }
}

@Composable
private fun RowButton(text: StringResource, onClick: () -> Unit) =
    MagnestButton(stringResource(text), onClick, variant = MagnestButtonVariant.Secondary, size = MagnestButtonSize.Small)

@Composable
private fun QueueRow.describe(): String {
    val collection = placeText(collection, section)
    return when (state) {
        is QueueRowState.Uploading -> stringResource(Res.string.saving_queue_uploading, collection, state.percent)
        QueueRowState.Waiting -> stringResource(Res.string.saving_queue_waiting, collection)
        QueueRowState.WaitingForServer -> stringResource(Res.string.saving_queue_waiting_server, collection)
        QueueRowState.WaitingForWifi -> stringResource(Res.string.saving_queue_waiting_wifi, collection)
        QueueRowState.WaitingForSignIn -> stringResource(Res.string.saving_queue_waiting_sign_in, collection)
        is QueueRowState.AlreadySaved -> stringResource(
            if (state.collectionId == null) Res.string.saving_queue_already_saved else Res.string.saving_queue_already_saved_hidden,
        )
        is QueueRowState.Failed -> stringResource(Res.string.saving_queue_failed, state.describe())
        is QueueRowState.Finished -> {
            val at = timeText(state.at).let { if (it.isToday) it.time else stringResource(Res.string.saving_queue_yesterday, it.time) }
            when {
                state.missingCollection != null -> stringResource(Res.string.saving_queue_finished_unsorted, state.missingCollection, at)
                state.missingSection != null ->
                    stringResource(Res.string.saving_queue_finished_no_section, state.missingSection, collection, at)
                else -> stringResource(Res.string.saving_queue_finished, collection, at)
            }
        }
    }
}

@Composable
private fun QueueRowState.Failed.describe(): String = when {
    problem == UploadProblem.TOO_LARGE && limit is ImageProblem.FileTooLarge -> limit.describe()
    problem == UploadProblem.TOO_MANY_PIXELS && limit is ImageProblem.TooManyPixels -> limit.describe()
    else -> stringResource(
        when (problem) {
            UploadProblem.NOT_SUPPORTED -> Res.string.saving_refused_not_supported
            UploadProblem.TOO_LARGE -> Res.string.saving_refused_too_large_anywhere
            UploadProblem.TOO_MANY_PIXELS -> Res.string.saving_refused_too_many_pixels_anywhere
            UploadProblem.UNREADABLE -> Res.string.saving_refused_unreadable_image
            UploadProblem.DISK_FULL -> Res.string.saving_refused_disk_full
            UploadProblem.REFUSED -> Res.string.saving_refused_other
        },
    )
}

@Composable
private fun QueueRowState.color(): Color = when (this) {
    is QueueRowState.Uploading -> MagnestTheme.colors.primary
    is QueueRowState.AlreadySaved -> MagnestTheme.colors.warning
    is QueueRowState.Failed -> MagnestTheme.colors.errorText
    is QueueRowState.Finished -> if (isElsewhere) MagnestTheme.colors.warning else MagnestTheme.colors.success
    else -> MagnestTheme.colors.textSecondary
}

@Composable
private fun NothingWaiting() {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = dimens.spaceLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
    ) {
        Box(Modifier.size(dimens.stateIcon).background(colors.successContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(MagnestIcons.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(dimens.iconSize))
        }
        Text(stringResource(Res.string.saving_queue_empty_title), style = MagnestTheme.typography.titleMedium, color = colors.onSurface)
        Text(
            text = stringResource(Res.string.saving_queue_empty_message),
            style = MagnestTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

private object NoActions : QueueViewModelContract {
    override val uiState get() = error("previews pass the state")
    override fun onShown(isShown: Boolean) = Unit
    override fun onRetryNow() = Unit
    override fun onRetry(id: String) = Unit
    override fun onSaveAnyway(id: String) = Unit
    override fun onDelete(id: String) = Unit
}

@Composable
private fun QueuePreview(vararg states: QueueRowState) = MagnestTheme {
    val rows = states.mapIndexed { index, state -> QueueRow("$index", null, "Mountains", state) }
    Box(Modifier.background(MagnestTheme.colors.surface)) {
        QueueContent(QueueUxState(isLoading = false, open = rows), NoActions, { _, _ -> })
    }
}

@ReferenceDevicePreview
@Composable
private fun QueueMixedPreview() = QueuePreview(
    QueueRowState.Uploading(60),
    QueueRowState.Waiting,
    QueueRowState.AlreadySaved("i"),
    QueueRowState.Failed(UploadProblem.TOO_LARGE, ImageProblem.FileTooLarge("74 MB", "35 MB")),
    QueueRowState.Failed(UploadProblem.DISK_FULL, null),
    QueueRowState.WaitingForSignIn,
)

@ReferenceDevicePreview
@Composable
private fun QueueOfflinePreview() = QueuePreview(QueueRowState.WaitingForServer)

@ReferenceDevicePreview
@Composable
private fun QueueEmptyPreview() = QueuePreview()
