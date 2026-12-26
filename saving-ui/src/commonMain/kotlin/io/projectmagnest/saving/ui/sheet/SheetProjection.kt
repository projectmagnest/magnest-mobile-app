package io.projectmagnest.saving.ui.sheet

import io.projectmagnest.libui.ui.text.fileSize
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.saving.domain.choices.SaveChoices
import io.projectmagnest.saving.domain.choices.SaveCollection
import io.projectmagnest.saving.domain.choices.SaveRules
import io.projectmagnest.saving.domain.draft.DraftResult
import io.projectmagnest.saving.ui.crop.croppableSize

/** What the server would refuse. Without its rules nothing is refused here: the server decides later. @param crop what is left of it. */
internal fun SaveRules?.problemOf(image: LocalImage, crop: CropRect? = null): ImageProblem? {
    if (this == null) return null
    val pixels = crop?.pixels ?: image.pixels ?: 0
    return when {
        pixels > maxPixels -> ImageProblem.TooManyPixels((pixels + MEGA / 2) / MEGA, maxPixels / MEGA)
        // A HEIC file and a cropped one are not sent as they are, so their size says nothing.
        crop == null && image.format != ImageFormat.HEIC && image.sizeBytes > maxFileSize ->
            ImageProblem.FileTooLarge(fileSize(image.sizeBytes), fileSize(maxFileSize))
        else -> null
    }
}

internal fun DraftResult?.toSheetImage(rules: SaveRules?, crop: CropRect?, isDecided: Boolean): SheetImage = when (this) {
    null -> SheetImage.Preparing
    is DraftResult.Refused -> SheetImage.Refused(ImageProblem.Local(reason))
    is DraftResult.Ready -> with(draft.image) {
        val path = draft.file.toString()
        rules.problemOf(this, crop)?.let { SheetImage.Refused(it, path) }
            ?: SheetImage.Ready(
                path = path,
                width = width,
                height = height,
                size = fileSize(sizeBytes),
                screenshot = draft.screenshot,
                crop = crop,
                canCrop = croppableSize != null,
                needsCheck = crop == null && !isDecided && draft.frame?.isSure == false,
            )
    }
}

/** The collection of the last save comes first, then the server's order (EXT-IMG-2). Unsorted is not in it. */
internal fun SaveChoices.inOrder(first: String?): List<SaveCollection> = collections.sortedBy { it.id != first }

private const val MEGA = 1_000_000L
