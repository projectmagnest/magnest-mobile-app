package io.projectmagnest.trash.ui.image

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import io.projectmagnest.images.ui.FullImageState
import io.projectmagnest.images.ui.MagnestFullImage
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.BlockingAction
import io.projectmagnest.libui.ui.compose.uikit.MagnestBlockingMessageScreen
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.text.day
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.trash.domain.SOON_DAYS
import io.projectmagnest.trash.ui.screen.DeleteDialog
import io.projectmagnest.trash.ui.screen.DeleteQuestion
import io.projectmagnest.trash.ui.screen.daysLeftText
import io.projectmagnest.trashui.resources.Res
import io.projectmagnest.trashui.resources.trash_delete
import io.projectmagnest.trashui.resources.trash_failure_message
import io.projectmagnest.trashui.resources.trash_image_back
import io.projectmagnest.trashui.resources.trash_image_failure_title
import io.projectmagnest.trashui.resources.trash_image_gone_text
import io.projectmagnest.trashui.resources.trash_image_gone_title
import io.projectmagnest.trashui.resources.trash_image_tap
import io.projectmagnest.trashui.resources.trash_image_title
import io.projectmagnest.trashui.resources.trash_moved_at
import io.projectmagnest.trashui.resources.trash_not_allowed
import io.projectmagnest.trashui.resources.trash_offline
import io.projectmagnest.trashui.resources.trash_purge_at
import io.projectmagnest.trashui.resources.trash_restore
import io.projectmagnest.trashui.resources.trash_retry
import io.projectmagnest.trashui.resources.trash_untitled
import io.projectmagnest.trashui.resources.trash_was_in
import io.projectmagnest.trashui.resources.trash_was_in_none
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** CORE-TRASH-2: look at an image in the trash, with its dates and where it was. */
@Composable
fun TrashedImageScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: TrashedImageViewModel = metroViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val title = stringResource(Res.string.trash_image_title)
    val currentOnBack by rememberUpdatedState(onBack)
    SetAppStatusBar(remember(title) { AppStatusBarConfig(title, onBack = { currentOnBack() }) })
    LaunchedEffect(uiState.isClosed) { if (uiState.isClosed) currentOnBack() }
    TrashedImage(uiState, viewModel::onRetry, viewModel::onRestore, viewModel::onDelete, onBack, modifier)
    if (uiState.isAsking) DeleteDialog(DeleteQuestion.Images(1), viewModel::onDeleteConfirmed, viewModel::onDeleteDismissed)
}

@Composable
private fun TrashedImage(
    uiState: TrashedImageUxState,
    onRetry: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val body = uiState.body) {
        TrashedImageBody.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MagnestLoader(color = MagnestTheme.colors.primary)
        }
        is TrashedImageBody.Failure -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.trash_image_failure_title),
            message = stringResource(if (body.isAllowed) Res.string.trash_failure_message else Res.string.trash_not_allowed),
            actions = listOf(BlockingAction(stringResource(Res.string.trash_retry), onRetry, icon = MagnestIcons.Refresh)),
            modifier = modifier,
        )
        TrashedImageBody.Gone -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.trash_image_gone_title),
            message = stringResource(Res.string.trash_image_gone_text),
            actions = listOf(BlockingAction(stringResource(Res.string.trash_image_back), onBack)),
            modifier = modifier,
        )
        is TrashedImageBody.Content -> Column(modifier.fillMaxSize()) {
            MagnestFullImage(
                smallUrl = body.smallUrl,
                largeUrl = body.mediumUrl,
                size = IntSize(body.width, body.height).takeIf { body.width > 0 && body.height > 0 },
                contentDescription = body.title ?: stringResource(Res.string.trash_untitled),
                onClick = {},
                onClickLabel = stringResource(Res.string.trash_image_tap),
                modifier = Modifier.weight(1f).fillMaxWidth().background(MagnestTheme.colors.imageBackdrop),
                retryKey = uiState.contactTimes,
            ) { state ->
                if (state == FullImageState.Loading) MagnestLoader(MagnestTheme.colors.primary, Modifier.align(Alignment.Center))
            }
            About(body, uiState, onRestore, onDelete)
        }
    }
}

@Composable
private fun About(image: TrashedImageBody.Content, uiState: TrashedImageUxState, onRestore: () -> Unit, onDelete: () -> Unit) {
    val dimens = MagnestTheme.dimens
    val typography = MagnestTheme.typography
    val colors = MagnestTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .heightIn(max = dimens.listInSheet * 2)
            .verticalScroll(rememberScrollState())
            .padding(dimens.spaceRegular),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
    ) {
        if (image.title != null) Text(image.title, style = typography.titleMedium, color = colors.onSurface)
        Text(
            daysLeftText(image.daysLeft),
            style = typography.labelLarge,
            color = if (image.daysLeft <= SOON_DAYS) colors.errorText else colors.onSurface,
        )
        Fact(stringResource(Res.string.trash_moved_at), day(image.deletedAt))
        Fact(stringResource(Res.string.trash_purge_at), day(image.purgeAt))
        val places = image.collections.joinToString().ifEmpty { stringResource(Res.string.trash_was_in_none) }
        Fact(stringResource(Res.string.trash_was_in), places)
        if (!uiState.canEdit) Text(stringResource(Res.string.trash_offline), style = typography.bodyMedium, color = colors.textSecondary)
        val isEnabled = uiState.canEdit && !uiState.isBusy
        MagnestButton(
            stringResource(Res.string.trash_restore),
            onRestore,
            Modifier.fillMaxWidth(),
            icon = MagnestIcons.Undo,
            enabled = isEnabled,
            loading = uiState.isBusy,
        )
        MagnestButton(
            stringResource(Res.string.trash_delete),
            onDelete,
            Modifier.fillMaxWidth(),
            variant = MagnestButtonVariant.Negative,
            icon = MagnestIcons.Trash,
            enabled = isEnabled,
        )
    }
}

@Composable
private fun Fact(name: String, value: String) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceMedium),
) {
    Text(name, style = MagnestTheme.typography.bodyMedium, color = MagnestTheme.colors.textSecondary)
    Text(value, style = MagnestTheme.typography.bodyMedium, color = MagnestTheme.colors.onSurface, modifier = Modifier.weight(1f))
}

@ReferenceDevicePreview
@Composable
private fun TrashedImagePreview() = MagnestTheme {
    val at = Instant.fromEpochSeconds(1_790_000_000)
    val body = TrashedImageBody.Content("Hut", null, null, 4, 3, at, at, daysLeft = 28, listOf("Mountains", "Autumn palette"))
    TrashedImage(TrashedImageUxState(body, canEdit = true), {}, {}, {}, {})
}
