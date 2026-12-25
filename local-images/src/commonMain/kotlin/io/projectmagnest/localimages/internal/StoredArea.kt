package io.projectmagnest.localimages.internal

import io.projectmagnest.localimages.CropRect

/** Where a part of the upright image lies in the file. Cameras often store a photo lying on its side and note how to turn it. */
internal object StoredArea {

    /**
     * The file's picture is shown by flipping it from left to right if [isFlipped], then turning it by [degrees] clockwise.
     *
     * @return `null` when [crop] is empty or lies outside.
     */
    fun of(crop: CropRect, isFlipped: Boolean, degrees: Int, storedWidth: Int, storedHeight: Int): CropRect? {
        val turned = with(crop) {
            when (degrees) {
                90 -> CropRect(top, storedHeight - right, height, width)
                180 -> CropRect(storedWidth - right, storedHeight - bottom, width, height)
                270 -> CropRect(storedWidth - bottom, left, height, width)
                else -> this
            }
        }
        val stored = if (isFlipped) turned.copy(left = storedWidth - turned.right) else turned
        val isInside = stored.width > 0 && stored.height > 0 && stored.left >= 0 && stored.top >= 0 &&
            stored.right <= storedWidth && stored.bottom <= storedHeight
        return stored.takeIf { isInside }
    }
}
