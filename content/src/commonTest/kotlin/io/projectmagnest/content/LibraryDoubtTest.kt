package io.projectmagnest.content

import io.projectmagnest.content.internal.Alex
import io.projectmagnest.content.internal.FakeAuth
import io.projectmagnest.content.internal.FakeLocalFiles
import io.projectmagnest.content.internal.signedIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** MOB-LIB-15: whether what is kept of the library may be shown. */
class LibraryDoubtTest {

    private val files = FakeLocalFiles()

    /** Every call is a restart of the app: only the files stay. */
    private fun doubt() = LibraryDoubt(FakeAuth(Alex.signedIn()), ContentChanges(), files, Json)

    private suspend fun LibraryDoubt.isOpen() = isOpen(Alex).first()
    private suspend fun LibraryDoubt.hide(isUndone: Boolean = false, meanwhile: suspend () -> Unit = {}) =
        during(isCertain = true, isUndone = { it: Boolean -> it }) { isUndone.also { meanwhile() } }

    @Test
    fun `it holds after a restart until a newer list is kept`() = runTest {
        doubt().hide()
        val restarted = doubt()
        assertTrue(restarted.isOpen())

        restarted.settle(Alex, restarted.mark())
        assertFalse(restarted.isOpen())
        assertFalse(doubt().isOpen())
    }

    @Test
    fun `a list that was asked for before or during the change does not end it`() = runTest {
        val doubt = doubt()
        val before = doubt.mark()
        var during = 0L
        doubt.hide { during = doubt.mark() }

        doubt.settle(Alex, before)
        doubt.settle(Alex, during)
        assertTrue(doubt.isOpen())
    }

    @Test
    fun `a change that was not made leaves things as they were`() = runTest {
        val doubt = doubt()
        doubt.hide(isUndone = true)
        assertFalse(doubt.isOpen())

        doubt.hide()
        doubt.hide(isUndone = true)
        assertTrue(doubt.isOpen(), "the doubt of the first one stays")
    }

    @Test
    fun `whether there are hidden collections is learned from what the server lists`() = runTest {
        val doubt = doubt()
        suspend fun add() = doubt.during(isCertain = false, isUndone = { false }) { }
        doubt.onListed(hasHidden = false)
        add()
        assertFalse(doubt.isOpen())

        doubt.onListed(hasHidden = true)
        // One page without any says nothing about the others.
        doubt.onListed(hasHidden = false)
        add()
        assertTrue(doubt.isOpen())

        doubt.settle(Alex, doubt.mark())
        doubt.onListed(hasHidden = false, isAll = true)
        add()
        assertFalse(doubt.isOpen())
    }

    @Test
    fun `nothing of another user stays`() = runTest {
        val doubt = doubt()
        doubt.hide()
        doubt.deleteAllBut(null)
        assertEquals(emptyMap(), files.texts)
        assertFalse(doubt.isOpen())
    }
}
