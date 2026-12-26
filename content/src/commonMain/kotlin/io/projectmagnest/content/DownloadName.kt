package io.projectmagnest.content

import kotlin.time.Instant

/**
 * The name of an image's file outside of Magnest, without its ending: the title, else the name it was uploaded with, else the day and time
 * it was saved. The same rule as the server's own downloads (CORE-ITEM-6), but also short enough for a phone, which counts bytes.
 */
fun downloadName(title: String?, fileName: String?, savedAt: Instant): String =
    title?.let(::safe)
        ?: fileName?.let { safe(it.substringBeforeLast('.', it)) }
        ?: "Image ${savedAt.toString().take(DATE_AND_TIME).replace('T', ' ').replace(':', '.')}"

private fun safe(text: String): String? {
    val clean = text.map { if (it in REFUSED || it.isISOControl()) '_' else it }.joinToString("").trim().trim('.').take(MAX_LENGTH)
    var end = clean.length
    while (clean.substring(0, end).encodeToByteArray().size > MAX_BYTES) end--
    // Not through the middle of an emoji.
    if (end in 1..<clean.length && clean[end - 1].isHighSurrogate()) end--
    return clean.substring(0, end).trim().ifBlank { null }
}

private const val REFUSED = "\\/:*?\"<>|"
private const val MAX_LENGTH = 150

/** A file name has 255 bytes at most, and the phone may add a number. */
private const val MAX_BYTES = 200
private const val DATE_AND_TIME = 19
