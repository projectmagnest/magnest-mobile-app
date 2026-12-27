package io.projectmagnest.editing

import org.jetbrains.compose.resources.pluralStringResource
import io.projectmagnest.editing.resources.editing_compress_originals
import io.projectmagnest.editing.resources.editing_compress_skipped
import io.projectmagnest.editing.resources.editing_compress_nothing_many
import io.projectmagnest.editing.resources.editing_compress_title_many
import io.projectmagnest.editing.resources.editing_compress_skipped_animated
import io.projectmagnest.editing.resources.editing_compress_check_failed_many
import io.projectmagnest.editing.resources.editing_compress_deleted_many
import io.projectmagnest.editing.resources.editing_compress_skipped_compressed
import io.projectmagnest.editing.resources.editing_compress_convert_many
import io.projectmagnest.editing.resources.editing_compress_shared_many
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

/** Asks before images are compressed. @param count how many are selected. @param canEdit `false`: the connection was lost while the question was open. */
@Composable
fun CompressDialog(
    question: CompressQuestion,
    canEdit: Boolean,
    onConfirm: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    count: Int = 1,
) {
    val estimate = (question as? CompressQuestion.Ready)?.estimate
    val hasNothing = estimate?.toCompress == 0
    MagnestDialog(
        title = when {
            hasNothing -> stringResource(Res.string.editing_compress_nothing)
            count == 1 -> stringResource(Res.string.editing_compress_title)
            // How many of them are originals is not known yet.
            estimate == null -> pluralStringResource(Res.plurals.editing_compress_title_many, count, count)
            else -> pluralStringResource(Res.plurals.editing_compress_title_many, estimate.toCompress, estimate.toCompress)
        },
        message = when (question) {
            CompressQuestion.Checking -> stringResource(Res.string.editing_compress_checking)
            is CompressQuestion.Failed ->
                listOfNotNull(
                    stringResource(
                        if (count ==
                            1
                        ) {
                            Res.string.editing_compress_check_failed
                        } else {
                            Res.string.editing_compress_check_failed_many
                        },
                    ),
                    question.failure.why(),
                ).joinToString(" ")
            is CompressQuestion.Ready -> if (count ==
                1
            ) {
                message(question.estimate, canEdit)
            } else {
                messageForMany(question.estimate, count, canEdit)
            }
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

/** The same for a selection: how many are originals, and what is skipped (CORE-COMP-4). */
@Composable
private fun messageForMany(estimate: CompressionEstimate, count: Int, canEdit: Boolean): String {
    val originals = estimate.toCompress
    if (originals == 0) return stringResource(Res.string.editing_compress_nothing_many)
    val settings = estimate.settings
    val skipped = estimate.alreadyCompressed + estimate.animated
    val what = listOfNotNull(
        if (originals == count) null else pluralStringResource(Res.plurals.editing_compress_originals, originals, originals, count),
        pluralStringResource(Res.plurals.editing_compress_convert_many, originals, settings.maxSide, settings.quality),
        if (estimate.freedBytes > 0) stringResource(Res.string.editing_compress_frees, fileSize(estimate.freedBytes)) else null,
    )
    val besides = listOfNotNull(
        when {
            skipped == 0 -> null
            estimate.animated == 0 -> pluralStringResource(Res.plurals.editing_compress_skipped_compressed, skipped, skipped)
            estimate.alreadyCompressed == 0 -> pluralStringResource(Res.plurals.editing_compress_skipped_animated, skipped, skipped)
            else -> pluralStringResource(Res.plurals.editing_compress_skipped, skipped, skipped)
        },
        estimate.sharedFiles.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.editing_compress_shared_many, it, it) },
    )
    return listOfNotNull(
        what.joinToString(" "),
        besides.joinToString(" ").ifEmpty { null },
        pluralStringResource(Res.plurals.editing_compress_deleted_many, originals),
        if (canEdit) null else stringResource(Res.string.editing_selected_offline),
    ).joinToString("\n\n")
}

@ReferenceDevicePreview
@Composable
private fun CompressDialogManyPreview() = MagnestTheme {
    val estimate = CompressionEstimate(18, 4, 2, freedBytes = 74_000_000, sharedFiles = 1, CompressionSettings(1024, 95))
    CompressDialog(CompressQuestion.Ready(estimate), canEdit = true, {}, {}, {}, count = 24)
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
