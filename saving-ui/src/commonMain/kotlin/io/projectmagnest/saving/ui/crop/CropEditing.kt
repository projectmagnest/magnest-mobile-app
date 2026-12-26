package io.projectmagnest.saving.ui.crop

import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.saving.domain.draft.DraftImage

/** How the frame came to be where it is; it decides the words on the screen. */
enum class CropKind {
    /** A screenshot whose picture was found, or whose frame the user has seen already. */
    FOUND,

    /** A screenshot whose picture was not found. */
    UNSURE,

    /** Any other image. */
    PHOTO,
}

/** One image on the crop screen. @param width of the whole image, in pixels. */
data class CropPage(
    val path: String,
    val width: Int,
    val height: Int,
    val screenshot: Screenshot?,
    val frame: CropRect,
    val kind: CropKind,
)

/** The size, for an image that can be cropped: one this phone can read, and that does not move. */
internal val LocalImage.croppableSize: Pair<Int, Int>?
    get() {
        val width = width ?: return null
        val height = height ?: return null
        return if (isAnimated) null else width to height
    }

/**
 * What happens on the crop screen, until "Done" or "Use whole image".
 *
 * @param images that can be cropped, by their place in the share.
 * @param crops what was cut before.
 * @param decided places of the images the user has set already, also those that stay whole.
 * @param frames of the images that were on the screen meanwhile.
 * @param isFirst it opened by itself, before the sheet: "back" leads out of the app.
 */
internal data class CropEditing(
    val images: Map<Int, DraftImage>,
    val crops: Map<Int, CropRect>,
    val decided: Set<Int>,
    val current: Int,
    val isFirst: Boolean,
    val frames: Map<Int, CropRect> = emptyMap(),
) {
    val pages: List<CropPage> = images.map { (index, draft) ->
        val (width, height) = checkNotNull(draft.image.croppableSize)
        CropPage(
            path = draft.file.toString(),
            width = width,
            height = height,
            screenshot = draft.screenshot,
            frame = frameOf(index),
            kind = when {
                draft.screenshot == null -> CropKind.PHOTO
                index in crops || index in decided || draft.frame?.isSure == true -> CropKind.FOUND
                else -> CropKind.UNSURE
            },
        )
    }
    val currentPage: Int = images.keys.indexOf(current)

    fun shown(page: Int): CropEditing {
        val index = images.keys.elementAtOrNull(page) ?: return this
        return copy(current = index, frames = frames + (index to frameOf(index)))
    }

    fun moved(handle: CropHandle, x: Float, y: Float): CropEditing {
        val page = pages[currentPage]
        return copy(frames = frames + (current to page.frame.moved(handle, x, y, page.width, page.height)))
    }

    /** All crops after "Done": an image nobody looked at keeps what it had. */
    fun done(): Map<Int, CropRect> = (crops + shown(currentPage).frames).filter { (index, frame) -> frame != wholeOf(index) }

    /** All crops after "Use whole image" or "Undo crop", which mean the image on the screen. */
    fun withoutCurrent(): Map<Int, CropRect> = done() - current

    /** The images the user has seen here. */
    val seen: Set<Int> get() = frames.keys + current

    private fun wholeOf(index: Int): CropRect? = images[index]?.image?.croppableSize?.let { (width, height) ->
        CropRect.whole(width, height)
    }

    private fun frameOf(index: Int): CropRect = frames[index]
        ?: crops[index]
        // Swiping past an image that was left whole must not crop it after all.
        ?: images.getValue(index).frame?.rect?.takeIf { index !in decided }
        ?: wholeOf(index)!!

    companion object {
        /** `null` when the image cannot be cropped. */
        fun of(
            images: Map<Int, DraftImage>,
            crops: Map<Int, CropRect>,
            decided: Set<Int>,
            index: Int,
            isFirst: Boolean,
        ): CropEditing? {
            val croppable = images.filterValues { it.image.croppableSize != null }
            if (index !in croppable) return null
            // Asked for this image, the user wants to see where its picture is, whatever was decided before.
            val start = crops[index] ?: images.getValue(index).frame?.rect
            return CropEditing(croppable, crops, decided, index, isFirst, frames = if (start == null) emptyMap() else mapOf(index to start))
        }
    }
}
