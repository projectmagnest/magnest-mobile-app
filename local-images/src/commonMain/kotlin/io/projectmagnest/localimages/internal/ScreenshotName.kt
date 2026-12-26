package io.projectmagnest.localimages.internal

/**
 * What the name of a file says about a screenshot. Phones write the word, the date and the time, and some of them the app:
 * `Screenshot_20261225_112906_Instagram.jpg` (Samsung), `Screenshot_20261225-112906.png` (Pixel),
 * `Screenshot_2026-12-25-11-29-06-123_com.instagram.android.jpg` (Xiaomi). The word alone is not enough.
 */
internal data class ScreenshotName(val app: String? = null, val packageName: String? = null) {

    companion object {
        private val START = Regex("""^screen[ _-]?shot[ _-]+(?:\d{8}|\d{4}-\d{2}-\d{2})(?!\d)""", RegexOption.IGNORE_CASE)
        private val APP = Regex("""^[ _-]\d{2}[-.]?\d{2}[-.]?\d{2}(?:[-.]?\d{3})?_(.+)$""")
        private val EXTENSION = Regex("""\.(?:jpe?g|png|webp|heic|heif|avif)$""", RegexOption.IGNORE_CASE)

        /** Added when a file is copied or edited: `Instagram (1)`, `Instagram~2`. */
        private val COPY = Regex("""(?: ?\(\d+\)|~\d+)+$""")

        /** Some phones put a random number where others put the app. */
        private val RANDOM = Regex("""^[0-9a-fA-F]{16,}$""")
        private const val MAX_LENGTH = 255

        fun of(name: String?): ScreenshotName? {
            val text = name?.take(MAX_LENGTH)?.trim() ?: return null
            val start = START.find(text) ?: return null
            val rest = text.substring(start.range.last + 1).replace(EXTENSION, "").replace(COPY, "")
            val app = APP.find(rest)?.groupValues?.get(1)?.trim()
            return when {
                app == null || app.none { it.isLetter() } || RANDOM.matches(app) -> ScreenshotName()
                PackageName.matches(app) -> ScreenshotName(packageName = app)
                else -> ScreenshotName(app = app)
            }
        }
    }
}

/** `com.instagram.android` */
internal val PackageName = Regex("""[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+""")
