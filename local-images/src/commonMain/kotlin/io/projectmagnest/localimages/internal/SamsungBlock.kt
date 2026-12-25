package io.projectmagnest.localimages.internal

import kotlin.io.encoding.Base64

/**
 * What Samsung phones write behind the image of a screenshot. The format is not documented and may change: every part of it may be missing
 * or look different, and then only less is known.
 */
internal data class SamsungBlock(val packageName: String?) {

    companion object {
        private const val CAPTURE = "Samsung_Capture_Info"
        private const val APP = "Captured_App_Info"
        private const val APP_LENGTH = 4096
        private val BASE64 = Regex("""[A-Za-z0-9+/]{16,}""")
        private val NAMED = Regex(""""[^"]*package[^"]*"\s*:\s*"(${PackageName.pattern})"""", RegexOption.IGNORE_CASE)
        private val ANY = Regex(""""(${PackageName.pattern})"""")

        /** @param tail the last part of the file, one character per byte. */
        fun of(tail: String): SamsungBlock? {
            val start = tail.lastIndexOf(APP)
            if (start < 0) return if (CAPTURE in tail) SamsungBlock(null) else null
            val content = tail.substring(start + APP.length).take(APP_LENGTH)
            val texts = sequenceOf(content) + BASE64.findAll(content).mapNotNull { decode(it.value) }
            return SamsungBlock(texts.firstNotNullOfOrNull(::packageIn))
        }

        private fun packageIn(json: String): String? = (NAMED.find(json) ?: ANY.find(json))?.groupValues?.get(1)

        private fun decode(text: String): String? = try {
            Base64.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(text).decodeToString()
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
