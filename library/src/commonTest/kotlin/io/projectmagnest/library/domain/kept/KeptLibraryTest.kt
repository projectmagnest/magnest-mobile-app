package io.projectmagnest.library.domain.kept

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import io.projectmagnest.library.domain.Alex
import io.projectmagnest.library.domain.Bea
import io.projectmagnest.library.domain.FakeLocalFiles
import io.projectmagnest.library.domain.image
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeptLibraryTest {

    private val files = FakeLocalFiles()

    /** Each call is a new start of the app over the same [files]. */
    private fun library() = KeptLibrary(files, Json)

    @Test
    fun `what was kept is there after a restart with every detail`() = runTest {
        val images = listOf(image(0), image(1).copy(title = null, animatedFormat = "GIF"))
        library().write(Alex, images)

        assertEquals(images, library().images(Alex).first())
    }

    @Test
    fun `nobody sees the library of another user`() = runTest {
        val library = library()
        library.write(Alex, listOf(image(0)))

        assertEquals(emptyList(), library.images(Bea).first())
        assertEquals(emptyList(), library().images(Bea).first())
        assertTrue(library.isEmpty(Bea))
        assertFalse(library.isEmpty(Alex))
    }

    @Test
    fun `deleting spares the owner and tells whether there was something`() = runTest {
        val library = library()
        library.write(Alex, listOf(image(0)))

        assertFalse(library.deleteAllBut(Alex))
        assertEquals(listOf(image(0)), library.images(Alex).first())
        assertTrue(library.deleteAllBut(Bea))
        assertEquals(emptyMap(), files.files)
        assertEquals(emptyList(), library.images(Alex).first())
    }

    @Test
    fun `an unreadable file counts as nothing kept`() = runTest {
        library().write(Alex, listOf(image(0)))
        val name = files.files.keys.single()

        listOf("{", """[{"id":"a","width":1,"height":1,"savedAt":"yesterday"}]""").forEach { text ->
            files.files[name] = text
            assertEquals(emptyList(), library().images(Alex).first())
        }
    }
}
