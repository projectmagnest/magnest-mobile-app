package io.projectmagnest.localimages

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageFormatTest {

    @Test
    fun `the format comes from the first bytes`() {
        assertEquals(ImageFormat.JPEG, ImageFormat.of(bytes(0xFF, 0xD8, 0xFF, 0xE1)))
        assertEquals(ImageFormat.PNG, ImageFormat.of(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertEquals(ImageFormat.GIF, ImageFormat.of("GIF89a".encodeToByteArray()))
        assertEquals(ImageFormat.WEBP, ImageFormat.of("RIFF0000WEBPVP8 ".encodeToByteArray()))
        assertEquals(ImageFormat.AVIF, ImageFormat.of(ftyp("avif", "mif1")))
        assertEquals(ImageFormat.HEIC, ImageFormat.of(ftyp("heic", "mif1")))
    }

    @Test
    fun `an avif that names a general brand first is not taken for heic`() {
        assertEquals(ImageFormat.AVIF, ImageFormat.of(ftyp("mif1", "avif")))
        assertEquals(ImageFormat.HEIC, ImageFormat.of(ftyp("mif1", "heic")))
    }

    @Test
    fun `everything else is no image`() {
        listOf("<svg xmlns=", "%PDF-1.7", "RIFF0000WAVE", "", "GIF").forEach { assertNull(ImageFormat.of(it.encodeToByteArray()), it) }
        assertNull(ImageFormat.of(ftyp("isom", "mp42")))
        assertNull(ImageFormat.of(bytes(0xFF, 0xD8)))
    }
}

internal fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

internal fun ftyp(major: String, vararg compatible: String): ByteArray =
    bytes(0, 0, 0, 16 + 4 * compatible.size) + ("ftyp$major" + "0000" + compatible.joinToString("")).encodeToByteArray()
