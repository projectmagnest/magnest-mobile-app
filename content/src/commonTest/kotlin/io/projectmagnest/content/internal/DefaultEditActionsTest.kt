package io.projectmagnest.content.internal

import kotlin.time.Instant
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageDetailsSource
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.ImageTexts
import io.projectmagnest.content.ImageEditor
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

    /** The trash of images. */
    private class FakeImages : ImageEditor {
        var failure: EditFailure? = null
        var inTrash = emptySet<String>()
        var canRead = true
        val groups = mutableListOf<Int>()

        /** From this group on, nothing works. */
        var failsFrom = Int.MAX_VALUE
        override suspend fun trash(ids: List<String>): EditFailure? {
            groups += ids.size
            val answer = failure ?: EditFailure(ListFailure.Unavailable).takeIf { groups.size > failsFrom }
            if (answer == null) inTrash += ids
            return answer
        }
        override suspend fun restore(ids: List<String>) = failure.also { if (it == null) inTrash -= ids.toSet() }
        override suspend fun isInTrash(id: String) = if (canRead) id in inTrash else null
        override suspend fun countInCollections(ids: List<String>) = 3
        override suspend fun saveTexts(id: String, base: ImageTexts, mine: ImageTexts) = error("not used")
        override suspend fun checkTexts(id: String, mine: ImageTexts) = error("not used")
    }

    /** In which collections an image is. */
    private val details = object : ImageDetailsSource {
        override suspend fun details(id: String, grid: ImageGrid?): ImageDetailsResult {
            if (!server.canRead) return ImageDetailsResult.Failed(ListFailure.Unavailable)
            val image = ServerImage(id, 4, 3, Instant.fromEpochSeconds(0))
            val collections = server.images.filterValues { id in it }.mapValues { it.key }
            return ImageDetailsResult.Loaded(ImageDetails(image, StoredFile("jpeg", 9), collections = collections))
        }
    }

    private val images = FakeImages()
    private val server = FakeCollections().apply { put("m", CollectionTexts("Mountains"), images = 2) }
    private val changes = ContentChanges()
    private val session = FakeSession()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val actions =
        DefaultEditActions(images, DefaultCollectionEditor(server, server, changes, scope), server, details, session, scope)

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

    /** MOB-LIB-12. */
    @Test
    fun `an image in the trash can be taken back`() = runTest {
        assertEquals(setOf("a"), actions.moveImagesToTrash(listOf("a"), inCollections = 2))
        assertEquals(EditNotice.ImagesTrashed(listOf("a"), 2), notice)

        press()
        assertEquals(EditNotice.ImagesRestored(listOf("a")), notice)
        assertEquals(emptySet(), images.inTrash)
    }

    @Test
    fun `whether an image is in the trash is looked up and never done later by itself`() = runTest {
        for (wasDone in listOf(true, false)) {
            session.contact.value = ServerContact(1, isLost = true)
            images.inTrash = if (wasDone) setOf("a") else emptySet()
            images.failure = EditFailure(ListFailure.Unavailable, isKnown = false)
            assertEquals(emptySet(), actions.moveImagesToTrash(listOf("a"), 1))
            images.failure = null
            session.contact.value = ServerContact(2)

            val open = EditNotice.NotDone(EditAction.TrashImages(listOf("a"), 1), EditFailure(ListFailure.Unavailable))
            assertEquals(if (wasDone) EditNotice.ImagesTrashed(listOf("a"), 1) else open, notice)
            assertEquals(wasDone, "a" in images.inTrash)
        }
    }

    @Test
    fun `nothing is said to the next user`() = runTest {
        actions.moveCollectionToTrash("m", "Mountains")
        session.source.value = null

        assertNull(notice)
    }

    private val mountains = NamedCollection("m", "Mountains")
    private fun ids(count: Int) = List(count) { "i$it" }

    /** MOB-LIB-4: the server takes 500 at once. */
    @Test
    fun `any number of images goes in groups`() = runTest {
        val sizes = mapOf(499 to listOf(499), 500 to listOf(500), 501 to listOf(500, 1), 1200 to listOf(500, 500, 200))
        for ((count, groups) in sizes) {
            images.groups.clear()
            val progress = mutableListOf<Int>()

            assertEquals(ids(count).toSet(), actions.moveImagesToTrash(ids(count)) { progress += it })

            assertEquals(groups, images.groups)
            assertEquals(count, progress.last())
            assertEquals(EditNotice.ImagesTrashed(ids(count), inCollections = 3), notice)
        }
    }

    @Test
    fun `what is done stays done when a group fails and Undo is about that part`() = runTest {
        images.failsFrom = 2

        assertEquals(ids(1000).toSet(), actions.moveImagesToTrash(ids(1200)))
        assertEquals(EditNotice.ImagesTrashed(ids(1000), 3, asked = 1200), notice)

        press()
        assertEquals(EditNotice.ImagesRestored(ids(1000)), notice)
        assertEquals(emptySet(), images.inTrash)
    }

    @Test
    fun `images are added to several collections and the deleted ones are counted`() = runTest {
        server.put("n", CollectionTexts("Night"))
        server.deletedImages = setOf("i1")
        val both = listOf(mountains, NamedCollection("n", "Night"))

        assertEquals(ids(3).toSet(), actions.addImages(ids(3), both))

        assertEquals(EditNotice.ImagesAdded(2, both, asked = 3, missing = 1), notice)
        assertEquals(setOf("i0", "i2"), server.images.getValue("m").keys)
        assertEquals(setOf("i0", "i2"), server.images.getValue("n").keys)
    }

    @Test
    fun `images that were taken out return to their old places`() = runTest {
        actions.addImages(ids(2), listOf(mountains))
        assertEquals(ids(2).toSet(), actions.takeOutImages(ids(2), mountains))
        val addedAt = ids(2).associateWith { FakeCollections.Added }
        assertEquals(EditNotice.ImagesTakenOut(mountains, 2, addedAt), notice)

        press()
        assertEquals(EditNotice.ImagesPutBack(mountains, 2), notice)
        assertEquals<Map<String, Instant?>>(addedAt, server.images.getValue("m"))
    }

    @Test
    fun `a removal that is only found out later can be taken back too`() = runTest {
        actions.addImages(ids(2), listOf(mountains))
        server.loses = true
        server.canRead = false
        session.contact.value = ServerContact(1, isLost = true)
        assertEquals(emptySet(), actions.takeOutImages(ids(2), mountains))
        assertEquals(false, (notice as EditNotice.NotDone).reason.isKnown)

        server.loses = false
        server.canRead = true
        session.contact.value = ServerContact(2)

        assertEquals(EditNotice.ImagesTakenOut(mountains, 2, ids(2).associateWith { null }), notice)
    }
}
