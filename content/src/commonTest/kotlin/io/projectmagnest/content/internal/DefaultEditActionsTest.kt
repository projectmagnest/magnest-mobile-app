package io.projectmagnest.content.internal

import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.EditAction
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.EditNotice
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ServerContact
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CORE-COL-7 and CORE-TRASH-1: at once, with "Undo". */
class DefaultEditActionsTest {

    private class FakeSession : ContentSession {
        override val source = MutableStateFlow<ContentSource?>(ContentSource(SessionOwner("s1", "alex"), "http://home/"))
        override val contact = MutableStateFlow(ServerContact(1))
        override val canEdit = MutableStateFlow(true)
        override fun findServer() = Unit
    }

    private val server = FakeCollections().apply { put("m", CollectionTexts("Mountains"), images = 2) }
    private val changes = ContentChanges()
    private val session = FakeSession()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val actions = DefaultEditActions(DefaultCollectionEditor(server, server, changes, scope), server, session, scope)

    private val notice get() = actions.editNotice.value?.notice
    private fun press() = actions.onNoticeAction(requireNotNull(actions.editNotice.value).number)

    @Test
    fun `a trashed collection can be taken back`() = runTest {
        assertTrue(actions.moveCollectionToTrash("m", "Mountains"))
        assertEquals(EditNotice.CollectionTrashed("m", "Mountains"), notice)

        press()
        assertEquals(EditNotice.CollectionRestored("Mountains", "Mountains"), notice)
        assertEquals(emptySet(), server.trashed)
    }

    @Test
    fun `a notice that is replaced can neither be undone nor taken away by its own time`() = runTest {
        actions.moveCollectionToTrash("m", "Mountains")
        val first = requireNotNull(actions.editNotice.value).number
        press()

        actions.onNoticeAction(first)
        actions.onNoticeSeen(first)
        assertEquals(EditNotice.CollectionRestored("Mountains", "Mountains"), notice)
    }

    @Test
    fun `what failed can be tried again`() = runTest {
        server.loses = true
        server.doesIt = false
        assertFalse(actions.moveCollectionToTrash("m", "Mountains"))
        val failed = EditNotice.NotDone(EditAction.TrashCollection("m", "Mountains"), EditFailure(ListFailure.Unavailable))
        assertEquals(failed, notice)
        assertTrue(failed.canRetry)

        server.loses = false
        server.doesIt = true
        press()
        assertEquals(EditNotice.CollectionTrashed("m", "Mountains"), notice)
    }

    @Test
    fun `an unknown outcome is found out when the server answers`() = runTest {
        server.loses = true
        server.afterChange = {
            server.canRead = false
            session.contact.value = ServerContact(1, isLost = true)
        }
        assertFalse(actions.moveCollectionToTrash("m", "Mountains"))
        assertEquals(false, (notice as EditNotice.NotDone).reason.isKnown)

        server.afterChange = {}
        server.canRead = true
        session.contact.value = ServerContact(2)

        assertEquals(EditNotice.CollectionTrashed("m", "Mountains"), notice)
    }

    @Test
    fun `nothing is said to the next user`() = runTest {
        actions.moveCollectionToTrash("m", "Mountains")
        session.source.value = null

        assertNull(notice)
    }
}
