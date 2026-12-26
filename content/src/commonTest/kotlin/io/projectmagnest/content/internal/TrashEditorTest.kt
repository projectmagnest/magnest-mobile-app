package io.projectmagnest.content.internal

import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** CORE-TRASH-4, and what a lost answer means there. */
class TrashEditorTest {

    private val server = FakeTrash().apply {
        images += mapOf("a" to emptyList(), "b" to emptyList())
        collections += listOf("m", "n", "o")
    }
    private val changes = ContentChanges()
    private val editor = TrashEditor(server, server, changes)
    private val erased get() = changes.state.value.outOfTrash
    private val unknown = EditFailure(ListFailure.Unavailable, isKnown = false)
    private val notDone = EditFailure(ListFailure.Unavailable)

    @Test
    fun `what is deleted leaves every list at once`() = runTest {
        assertNull(editor.deleteImages(listOf("a")))
        assertNull(editor.deleteCollection("n"))

        assertEquals(setOf("a", "n"), erased)
        assertEquals(setOf("a", "n"), changes.state.value.gone)
        assertEquals(2, changes.state.value.times)
    }

    @Test
    fun `deleting images is sent once more after a lost answer`() = runTest {
        server.loses = 1
        assertNull(editor.deleteImages(listOf("a")))
        assertEquals(listOf("images 1", "images 1"), server.requests)

        server.loses = 2
        assertEquals(unknown, editor.deleteImages(listOf("b")))
        assertEquals(setOf("a"), erased)
    }

    @Test
    fun `whether a collection was deleted is looked up on every page`() = runTest {
        server.loses = 1
        server.doesIt = false
        assertEquals(notDone, editor.deleteCollection("o"))

        server.loses = 1
        server.doesIt = true
        assertNull(editor.deleteCollection("o"))

        server.loses = 1
        server.canRead = false
        assertEquals(unknown, editor.deleteCollection("m"))
        assertEquals(setOf("o"), erased)
    }

    @Test
    fun `a collection that is not in the trash any more is said to be gone`() = runTest {
        server.refuses = ListFailure.Gone

        assertEquals(EditFailure(ListFailure.Gone), editor.deleteCollection("m"))
        // It may have been restored: every list looks again.
        assertEquals(emptySet(), erased)
        assertEquals(1, changes.state.value.times)
    }

    @Test
    fun `emptying is never sent twice`() = runTest {
        val known = setOf("a", "b", "m")
        server.loses = 1
        server.doesIt = false
        assertEquals(notDone, editor.empty(known))
        assertEquals(emptySet(), erased)

        server.loses = 1
        server.canRead = false
        assertEquals(unknown, editor.empty(known))
        assertEquals(listOf("empty", "empty"), server.requests)

        server.canRead = true
        server.loses = 1
        server.doesIt = true
        assertNull(editor.empty(known))
        assertEquals(known, erased)
        assertEquals(3, server.requests.size)
    }
}
