package io.projectmagnest.localimages

import kotlinx.io.Source

/** What a file really is, by its first bytes. Neither the name nor the type another app reports is trusted. */
enum class ImageFormat {
    JPEG,
    PNG,
    GIF,
    WEBP,
    AVIF,
    HEIC,
    ;

    companion object {
        /** Enough for [of]. */
        const val HEAD_BYTES = 64

        /** Looks at the start of [source] and takes nothing out of it. */
        fun peek(source: Source): ImageFormat? = of(source.peek().readHead(HEAD_BYTES))

        /** The same rules as the server's (core, `ImageSniffer`). `null` for everything that is not an image Magnest knows. */
        fun of(head: ByteArray): ImageFormat? = when {
            head.startsWith(0xFF, 0xD8, 0xFF) -> JPEG
            head.startsWith(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> PNG
            head.text(0, 6) == "GIF87a" || head.text(0, 6) == "GIF89a" -> GIF
            head.text(0, 4) == "RIFF" && head.text(8, 4) == "WEBP" -> WEBP
            head.text(4, 4) == "ftyp" -> ofBrands(head.brands())
            else -> null
        }

        private fun ofBrands(brands: List<String>): ImageFormat? = when {
            brands.any { it in AVIF_BRANDS } -> AVIF
            brands.any { it in HEIC_BRANDS } -> HEIC
            else -> null
        }

        private val AVIF_BRANDS = setOf("avif", "avis")
        private val HEIC_BRANDS = setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs", "mif1", "msf1")
    }
}

/** The major brand and the compatible ones, as far as they fit into the head. The four bytes between them are a version. */
internal fun ByteArray.brands(): List<String> {
    val boxSize = if (size < 4) 0 else (0..3).fold(0L) { sum, i -> (sum shl 8) or (this[i].toLong() and 0xFF) }
    val end = minOf(boxSize, size.toLong()).toInt()
    return listOf(text(8, 4)) + (16..end - 4 step 4).map { text(it, 4) }
}

/** Up to [size] bytes; fewer when the file is shorter. */
internal fun Source.readHead(size: Int): ByteArray {
    val head = ByteArray(size)
    var filled = 0
    while (filled < size) {
        val read = readAtMostTo(head, filled, size)
        if (read < 0) break
        filled += read
    }
    return head.copyOf(filled)
}

internal fun ByteArray.text(from: Int, length: Int): String =
    if (from + length <= size) copyOfRange(from, from + length).decodeToString() else ""

private fun ByteArray.startsWith(vararg bytes: Int): Boolean =
    size >= bytes.size && bytes.withIndex().all { (index, byte) -> this[index] == byte.toByte() }
