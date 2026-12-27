package io.projectmagnest.content

import io.projectmagnest.content.internal.FakeServers
import io.projectmagnest.files.FileUrlResolver
import io.projectmagnest.files.FilesConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrashedPreviewTest {

    private val files = FileUrlResolver(FilesConfig("api/v1/items/"), FakeServers())

    @Test
    fun `previews of the trash have addresses of their own and are told apart`() {
        val small = files.trashedSmallPreviewUrl("a")
        assertEquals("http://192.168.1.20/api/v1/trash/items/a/preview/small", small)
        assertTrue(isOfTrash(small.orEmpty()))
        assertTrue(isOfTrash(files.trashedMediumPreviewUrl("a").orEmpty()))
        assertFalse(isOfTrash(files.smallPreviewUrl("a").orEmpty()))
    }
}
