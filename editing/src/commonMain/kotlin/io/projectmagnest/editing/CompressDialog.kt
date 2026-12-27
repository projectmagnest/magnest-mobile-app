package io.projectmagnest.editing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.projectmagnest.content.CompressionEstimate
import io.projectmagnest.content.CompressionSettings
import io.projectmagnest.content.ListFailure
import io.projectmagnest.editing.resources.Res
import io.projectmagnest.editing.resources.editing_cancel
import io.projectmagnest.editing.resources.editing_close
import io.projectmagnest.editing.resources.editing_compress
import io.projectmagnest.editing.resources.editing_compress_already
import io.projectmagnest.editing.resources.editing_compress_animated
import io.projectmagnest.editing.resources.editing_compress_check_failed
import io.projectmagnest.editing.resources.editing_compress_checking
import io.projectmagnest.editing.resources.editing_compress_convert
import io.projectmagnest.editing.resources.editing_compress_deleted
import io.projectmagnest.editing.resources.editing_compress_frees
import io.projectmagnest.editing.resources.editing_compress_nothing
import io.projectmagnest.editing.resources.editing_compress_shared
import io.projectmagnest.editing.resources.editing_compress_title
import io.projectmagnest.editing.resources.editing_selected_offline
import io.projectmagnest.editing.resources.editing_try_again
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestDialog
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.text.fileSize
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.stringResource

/** Asks before one image is compressed. @param canEdit `false`: the connection was lost while the question was open. */
@Composable
fun CompressDialog(
    question: CompressQuestion,
    canEdit: Boolean,
    onConfirm: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val estimate = (question as? CompressQuestion.Ready)?.estimate
    val hasNothing = estimate?.toCompress == 0
    MagnestDialog(
        title = stringResource(if (hasNothing) Res.string.editing_compress_nothing else Res.string.editing_compress_title),
        message = when (question) {
            CompressQuestion.Checking -> stringResource(Res.string.editing_compress_checking)
            is CompressQuestion.Failed ->
                listOfNotNull(stringResource(Res.string.editing_compress_check_failed), question.failure.why()).joinToString(" ")
            is CompressQuestion.Ready -> message(question.estimate, canEdit)
        },
        onDismissRequest = onDismiss,
        showClose = false,
    ) {
        val wide = Modifier.fillMaxWidth()
        val close = stringResource(if (hasNothing) Res.string.editing_close else Res.string.editing_cancel)
        if (question == CompressQuestion.Checking) MagnestLoader(MagnestTheme.colors.primary)
        MagnestButton(close, onDismiss, wide, MagnestButtonVariant.Secondary)
        when {
            question is CompressQuestion.Failed -> MagnestButton(stringResource(Res.string.editing_try_again), onRetry, wide)
            estimate != null && !hasNothing -> MagnestButton(
                stringResource(Res.string.editing_compress),
                onConfirm,
                wide,
                enabled = canEdit,
            )
        }
    }
}

@Composable
private fun message(estimate: CompressionEstimate, canEdit: Boolean): String {
    if (estimate.toCompress == 0) {
        return stringResource(if (estimate.animated > 0) Res.string.editing_compress_animated else Res.string.editing_compress_already)
    }
    val settings = estimate.settings
    val space = when {
        estimate.sharedFiles > 0 -> stringResource(Res.string.editing_compress_shared)
        estimate.freedBytes > 0 -> stringResource(Res.string.editing_compress_frees, fileSize(estimate.freedBytes))
        else -> null
    }
    val what = listOfNotNull(stringResource(Res.string.editing_compress_convert, settings.maxSide, settings.quality), space)
    return listOfNotNull(
        what.joinToString(" "),
        stringResource(Res.string.editing_compress_deleted),
        if (canEdit) null else stringResource(Res.string.editing_selected_offline),
    ).joinToString("\n\n")
}

@ReferenceDevicePreview
@Composable
private fun CompressDialogPreview() = MagnestTheme {
    val estimate = CompressionEstimate(1, 0, 0, freedBytes = 2_900_000, sharedFiles = 0, CompressionSettings(1024, 95))
    CompressDialog(CompressQuestion.Ready(estimate), canEdit = true, {}, {}, {})
}

@ReferenceDevicePreview
@Composable
private fun CompressDialogFailedPreview() = MagnestTheme {
    CompressDialog(CompressQuestion.Failed(ListFailure.Unavailable), canEdit = false, {}, {}, {})
}
