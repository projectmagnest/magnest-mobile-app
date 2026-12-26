package io.projectmagnest.localimages

import kotlinx.io.files.Path

/** An image that shows the screen of a phone. @param app the name of the app that was on it, such as "Instagram"; `null`: not known. */
data class Screenshot(val app: String?)

/** Finds out whether an image is a screenshot (MOB-IMG-4). */
interface ScreenshotDetector {

    /**
     * Main-safe. `null` for an ordinary image, and whenever the signs are not clear.
     *
     * @param name what the other app calls the file. It may be missing or wrong.
     */
    suspend fun detect(file: Path, image: LocalImage, name: String?): Screenshot?
}
