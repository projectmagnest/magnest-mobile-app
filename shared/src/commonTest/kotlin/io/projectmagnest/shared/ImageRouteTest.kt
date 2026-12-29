package io.projectmagnest.shared

import io.projectmagnest.content.ImageGrid
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-LIB-7, 14: the item view is told which images to go through. */
class ImageRouteTest {

    @Test
    fun `every grid has its own route`() {
        val expected = mapOf(
            ImageGrid.Library to "item/view/i?in=library",
            ImageGrid.Unsorted to "item/view/i?in=unsorted",
            ImageGrid.Collection("c") to "item/view/i?in=collection&collectionId=c",
            ImageGrid.OutsideSections("c") to "item/view/i?in=outside-sections&collectionId=c",
            ImageGrid.Section("c", "s") to "item/view/i?in=section&collectionId=c&sectionId=s",
        )

        assertEquals(expected.values.toList(), expected.keys.map { imageRoute("i", it) })
    }

    /** MOB-IMG-12, CORE-HID-5. */
    @Test
    fun `an image from the upload queue opens alone and a hidden one inside its collection`() {
        assertEquals("item/view/i", uploadedImageRoute("i", null))
        assertEquals("item/view/i?in=collection&collectionId=h", uploadedImageRoute("i", "h"))
    }
}
