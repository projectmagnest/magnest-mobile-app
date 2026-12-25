package io.projectmagnest.saving.ui.sheet

import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.saving.domain.choices.SaveChoices
import io.projectmagnest.saving.domain.choices.SaveCollection
import io.projectmagnest.saving.domain.choices.SaveRules
import io.projectmagnest.saving.domain.draft.DraftResult

/** What the server would refuse. Without its rules nothing is refused here: the server decides later. */
internal fun SaveRules?.problemOf(image: LocalImage): ImageProblem? {
    if (this == null) return null
    val pixels = image.pixels ?: 0
    return when {
        pixels > maxPixels -> ImageProblem.TooManyPixels((pixels + MEGA / 2) / MEGA, maxPixels / MEGA)
        // A HEIC file is not sent as it is, so its size says nothing.
        image.format != ImageFormat.HEIC && image.sizeBytes > maxFileSize ->
            ImageProblem.FileTooLarge(fileSize(image.sizeBytes), fileSize(maxFileSize))
        else -> null
    }
}

internal fun DraftResult?.toSheetImage(rules: SaveRules?): SheetImage = when (this) {
    null -> SheetImage.Preparing
    is DraftResult.Refused -> SheetImage.Refused(ImageProblem.Local(reason))
    is DraftResult.Ready -> with(draft.image) {
        val path = draft.file.toString()
        rules.problemOf(this)?.let { SheetImage.Refused(it, path) }
            ?: SheetImage.Ready(path, width, height, fileSize(sizeBytes), draft.screenshot)
    }
}

/** The collection of the last save comes first, then the server's order (EXT-IMG-2). Unsorted is not in it. */
internal fun SaveChoices.inOrder(first: String?): List<SaveCollection> = collections.sortedBy { it.id != first }

private const val MEGA = 1_000_000L
