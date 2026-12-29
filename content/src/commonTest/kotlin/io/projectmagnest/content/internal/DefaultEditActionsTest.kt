package io.projectmagnest.content.internal

import io.projectmagnest.content.TrashCheck
import io.projectmagnest.content.HiddenTrash
import kotlinx.serialization.json.Json
import io.projectmagnest.content.LibraryDoubt
import io.projectmagnest.content.PlaceInCollection
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import io.projectmagnest.content.NotCompressed
import io.projectmagnest.content.TrashSummary
import kotlin.time.Instant
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageDetailsSource
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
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
import kotlin.test.assertIs
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CORE-COL-7 and CORE-TRASH-1: at once, with "Undo". */
class DefaultEditActionsTest {

    private object InFront : AppForegroundWatch {
        override val isForeground = MutableStateFlow(true)
    }

    private class FakeSession : ContentSession {
        override val source = MutableStateFlow<ContentSource?>(ContentSource(SessionOwner("s1", "alex"), "http://home/"))
        override val contact = MutableStateFlow(ServerContact(1))
        override val canEdit = MutableStateFlow(true)
        override val knowsSections = MutableStateFlow(true)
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
        override suspend fun keepOriginal(id: String) = error("not used")
        override suspend fun saveTexts(id: String, base: ImageTexts, mine: ImageTexts) = error("not used")
        override suspend fun checkTexts(id: String, mine: ImageTexts) = error("not used")
    }

    /** In which collections an image is. */
    private val details = object : ImageDetailsSource {
        override suspend fun details(id: String, grid: ImageGrid?): ImageDetailsResult {
            if (!server.canRead) return ImageDetailsResult.Failed(ListFailure.Unavailable)
            val image = ServerImage(id, 4, 3, Instant.fromEpochSeconds(0))
            val collections =
                server.images.filterValues { id in it }.mapValues { it.key } + if (id in sections.places) mapOf("m" to "m") else emptyMap()
            val section = sections.places[id]?.let { mapOf("m" to NamedSection(it, it)) }.orEmpty()
            return ImageDetailsResult.Loaded(ImageDetails(image, StoredFile("jpeg", 9), collections = collections, sections = section))
        }
    }

    private val images = FakeImages()
    private val server = FakeCollections().apply { put("m", CollectionTexts("Mountains"), images = 2) }
    private val sections = FakeSections().apply { put("p", "Peaks", images = 14) }
    private val peaks = NamedSection("p", "Peaks")
    private val trash = FakeTrash()
    private val compression = FakeCompression()
    private val changes = ContentChanges()
    private val session = FakeSession()
    private val doubt = LibraryDoubt(FakeAuth(Alex.signedIn()), changes, FakeLocalFiles(), Json)
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val actions =
        DefaultEditActions(
            images,
            DefaultCollectionEditor(server, server, changes, doubt, scope),
            server,
            DefaultSectionEditor(sections, sections, changes, scope),
            sections,
            details,
            TrashEditor(trash, trash, changes),
            trash,
            Compressor(compression, compression, changes),
            CompressionRuns(compression, changes, session, InFront, scope),
            session,
            scope,
        )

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

    /** CORE-HID-1, 2. */
    @Test
    fun `a hidden collection can be shown again with undo but showing offers none`() = runTest {
        server.onlyHere = 2
        assertTrue(actions.setCollectionHidden(mountains, isHidden = true, isEmpty = false))
        assertEquals(EditNotice.CollectionHidden(mountains, 2), notice)

        press()
        assertEquals(EditNotice.CollectionShown("Mountains", 2), notice)
        assertEquals(emptySet(), server.hidden)
        press()
        assertEquals(emptySet(), server.hidden)
    }

    @Test
    fun `an empty collection has no images to talk about`() = runTest {
        actions.setCollectionHidden(mountains, isHidden = true, isEmpty = true)
        assertEquals(EditNotice.CollectionHidden(mountains, null), notice)
    }

    @Test
    fun `whether a collection was hidden is found out as soon as the server answers`() = runTest {
        server.loses = true
        server.canRead = false
        session.contact.value = ServerContact(1, isLost = true)
        assertFalse(actions.setCollectionHidden(mountains, isHidden = true, isEmpty = false))
        assertFalse(assertIs<EditNotice.NotDone>(notice).canRetry)

        server.loses = false
        server.canRead = true
        session.contact.value = ServerContact(2)
        // Not "0 images left": how many it were, nobody can tell any more.
        assertEquals(EditNotice.CollectionHidden(mountains, null), notice)
    }

    @Test
    fun `hiding that failed can be tried again`() = runTest {
        server.loses = true
        server.doesIt = false
        assertFalse(actions.setCollectionHidden(mountains, isHidden = true, isEmpty = false))
        assertTrue(assertIs<EditNotice.NotDone>(notice).canRetry)

        server.loses = false
        server.doesIt = true
        press()
        assertEquals(setOf("m"), server.hidden)
    }

    /** CORE-HID-6. */
    @Test
    fun `a hidden collection and its images go to the trash and come back together`() = runTest {
        server.hidden += "m"
        val decided = HiddenTrash(TrashCheck(images = 23, onlyHere = 21), withImages = true)
        assertTrue(actions.moveCollectionToTrash("m", "Mountains", decided))
        assertEquals(EditNotice.CollectionTrashed("m", "Mountains", decided), notice)
        assertEquals(setOf("m"), server.trashedWithImages)

        press()
        assertEquals(EditNotice.CollectionRestored("Mountains", "Mountains"), notice)
        assertEquals(emptySet(), server.trashedWithImages)
        assertEquals(setOf("m"), server.hidden, "still hidden")
    }

    @Test
    fun `a hidden collection goes without its images unless the user said so`() = runTest {
        val decided = HiddenTrash(TrashCheck(images = 23, onlyHere = 21), withImages = false)
        assertTrue(actions.moveCollectionToTrash("m", "Mountains", decided))
        assertEquals(EditNotice.CollectionTrashed("m", "Mountains", decided), notice)
        assertEquals(emptySet(), server.trashedWithImages)
    }

    @Test
    fun `trying again sends the images with it as well`() = runTest {
        val decided = HiddenTrash(TrashCheck(images = 23, onlyHere = 21), withImages = true)
        server.loses = true
        server.doesIt = false
        assertFalse(actions.moveCollectionToTrash("m", "Mountains", decided))

        server.loses = false
        server.doesIt = true
        press()
        assertEquals(setOf("m"), server.trashedWithImages)
        assertEquals(EditNotice.CollectionTrashed("m", "Mountains", decided), notice)
    }

    @Test
    fun `whether a hidden collection went to the trash is found out as soon as the server answers`() = runTest {
        val decided = HiddenTrash(TrashCheck(images = 23, onlyHere = 21), withImages = true)
        server.loses = true
        server.afterChange = {
            server.canRead = false
            session.contact.value = ServerContact(1, isLost = true)
        }
        assertFalse(actions.moveCollectionToTrash("m", "Mountains", decided))

        server.afterChange = {}
        server.loses = false
        server.canRead = true
        session.contact.value = ServerContact(2)
        assertEquals(EditNotice.CollectionTrashed("m", "Mountains", decided), notice)
    }

    /** CORE-SEC-8. */
    @Test
    fun `a deleted section can be taken back`() = runTest {
        assertTrue(actions.removeSection("m", peaks))
        assertEquals(EditNotice.SectionDeleted("m", peaks, 14), notice)

        sections.put("q", "Peaks")
        press()
        assertEquals(EditNotice.SectionRestored("Peaks 2", "Peaks"), notice)
        assertEquals(setOf("q", "p"), sections.sections.keys)
    }

    @Test
    fun `whether a section was deleted is found out as soon as the server answers`() = runTest {
        sections.loses = true
        sections.canRead = false
        session.contact.value = ServerContact(1, isLost = true)
        assertFalse(actions.removeSection("m", peaks))
        assertFalse(assertIs<EditNotice.NotDone>(notice).canRetry)

        sections.loses = false
        sections.canRead = true
        session.contact.value = ServerContact(2)
        assertEquals(EditNotice.SectionDeleted("m", peaks, null), notice)
    }

    @Test
    fun `a section that is deleted already needs no message`() = runTest {
        sections.sections.clear()
        assertFalse(actions.removeSection("m", peaks))
        assertNull(notice)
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
        val places = ids(2).associateWith { FakeCollections.Added }
        assertEquals(EditNotice.ImagesTakenOut(mountains, 2, places), notice)

        press()
        assertEquals(EditNotice.ImagesPutBack(mountains, 2), notice)
        assertEquals<Map<String, PlaceInCollection?>>(places, server.images.getValue("m"))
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

    // region CORE-SEC-5 and 6

    private val lakes = NamedSection("l", "Lakes")

    private fun inPeaks(count: Int) {
        sections.put("l", "Lakes")
        sections.places += ids(count).associateWith { "p" }
    }

    @Test
    fun `an image goes to a section and Undo puts it back where it was`() = runTest {
        inPeaks(1)
        assertEquals(setOf("i0"), actions.moveToSection(ids(1), mountains, lakes, from = "p"))
        assertEquals(EditNotice.ImagesMoved(mountains, lakes, mapOf("i0" to "p")), notice)
        assertEquals(mapOf<String, String?>("i0" to "l"), changes.state.value.placed["m"])

        press()
        assertEquals("p", sections.places["i0"])
        assertEquals(EditNotice.ImagesMovedBack(ids(1)), notice)
    }

    @Test
    fun `any number of images is moved in groups and Undo returns each to its own section`() = runTest {
        inPeaks(1200)
        sections.places["i700"] = null
        val progress = mutableListOf<Int>()
        assertEquals(1200, actions.moveToSection(ids(1200), mountains, lakes, from = null) { progress += it }.size)
        assertEquals(listOf(500, 500, 200), sections.moves)
        assertEquals(listOf(500, 1000, 1200), progress)

        press()
        assertEquals(null, sections.places["i700"])
        assertEquals(1199, sections.places.values.count { it == "p" })
    }

    @Test
    fun `what is moved stays moved when a group fails and Undo is about that part`() = runTest {
        inPeaks(700)
        sections.afterChange = { sections.refusal = "server.unavailable" }
        assertEquals(ids(500).toSet(), actions.moveToSection(ids(700), mountains, null, from = "p"))
        assertEquals(EditNotice.ImagesMoved(mountains, null, ids(500).associateWith { "p" }, asked = 700), notice)

        sections.afterChange = {}
        sections.refusal = null
        press()
        assertEquals(700, sections.places.values.count { it == "p" })
    }

    @Test
    fun `images that left the collection are counted and never put back`() = runTest {
        inPeaks(1)
        actions.moveToSection(ids(3), mountains, lakes, from = "p")
        assertEquals(EditNotice.ImagesMoved(mountains, lakes, mapOf("i0" to "p"), asked = 3, missing = 2), notice)
        press()
        assertEquals(setOf("i0"), sections.places.keys)
    }

    @Test
    fun `a section that was deleted meanwhile takes no image`() = runTest {
        inPeaks(1)
        sections.sections -= "l"
        assertEquals(emptySet(), actions.moveToSection(ids(1), mountains, lakes, from = "p"))
        val failed = notice as EditNotice.NotDone
        assertEquals(ListFailure.SectionGone, failed.reason.failure)
        assertFalse(failed.canRetry)
        assertEquals("p", sections.places["i0"])
    }

    @Test
    fun `Undo leaves the images in no section when theirs was deleted meanwhile`() = runTest {
        inPeaks(2)
        sections.put("s", "Snow")
        sections.places["i1"] = "s"
        actions.moveToSection(ids(2), mountains, lakes, from = null)
        sections.sections -= "p"
        press()
        assertEquals(mapOf("i0" to null, "i1" to "s"), sections.places.toMap())
        assertEquals(EditNotice.ImagesMovedBack(ids(2), isSectionGone = true), notice)
    }

    @Test
    fun `a move that is only found out later can be taken back too`() = runTest {
        inPeaks(2)
        sections.loses = true
        server.canRead = false
        session.contact.value = ServerContact(1, isLost = true)
        assertEquals(emptySet(), actions.moveToSection(ids(2), mountains, lakes, from = "p"))
        assertEquals(false, (notice as EditNotice.NotDone).reason.isKnown)

        sections.loses = false
        server.canRead = true
        session.contact.value = ServerContact(2)
        assertEquals(EditNotice.ImagesMoved(mountains, lakes, ids(2).associateWith { "p" }), notice)
    }

    @Test
    fun `an unknown move that did not happen can be tried again`() = runTest {
        inPeaks(1)
        sections.loses = true
        sections.doesIt = false
        server.canRead = false
        session.contact.value = ServerContact(1, isLost = true)
        actions.moveToSection(ids(1), mountains, lakes, from = "p")
        server.canRead = true
        session.contact.value = ServerContact(2)
        assertTrue((notice as EditNotice.NotDone).canRetry)
        assertEquals("p", sections.places["i0"], "never later by itself")
    }

    // endregion

    /** CORE-TRASH-3: one image says where it is now. */
    @Test
    fun `restoring from the trash tells where the image is`() = runTest {
        trash.images["a"] = listOf("Hills", "Lakes")
        trash.images["b"] = emptyList()

        assertEquals(setOf("a"), actions.bringBackImages(listOf("a")))
        assertEquals(EditNotice.ImageBroughtBack("a", listOf("Hills", "Lakes")), notice)
        actions.bringBackImages(listOf("b"))
        assertEquals(EditNotice.ImageBroughtBack("b", emptyList()), notice)
        actions.bringBackImages(listOf("a", "b"))
        assertEquals(EditNotice.ImagesRestored(listOf("a", "b")), notice)
    }

    @Test
    fun `an image whose place is unknown is restored all the same`() = runTest {
        trash.canRead = false

        assertEquals(setOf("a"), actions.bringBackImages(listOf("a")))
        assertEquals(EditNotice.ImagesRestored(listOf("a")), notice)
    }

    /** CORE-TRASH-4. */
    @Test
    fun `any number of images is deleted forever in groups`() = runTest {
        trash.images += ids(1200).associateWith { emptyList() }

        assertEquals(ids(1200).toSet(), actions.deleteImages(ids(1200)))

        assertEquals(listOf("images 500", "images 500", "images 200"), trash.requests)
        assertEquals(EditNotice.ImagesDeleted(1200), notice)
        assertEquals(emptyMap(), trash.images)
    }

    @Test
    fun `nothing that deletes for good is offered again or repeated by itself`() = runTest {
        trash.images["a"] = emptyList()
        for (wasDone in listOf(false, true)) {
            session.contact.value = ServerContact(1, isLost = true)
            images.inTrash = if (wasDone) emptySet() else setOf("a")
            trash.loses = 2
            trash.doesIt = false
            trash.requests.clear()
            assertEquals(emptySet(), actions.deleteImages(listOf("a")))
            assertEquals(false, (notice as EditNotice.NotDone).reason.isKnown)

            session.contact.value = ServerContact(2)

            val open = EditNotice.NotDone(EditAction.DeleteImages(listOf("a")), EditFailure(ListFailure.Unavailable))
            assertFalse(open.canRetry)
            assertEquals(if (wasDone) EditNotice.ImagesDeleted(1) else open, notice)
            assertEquals(wasDone, "a" in changes.state.value.outOfTrash)
            assertEquals(2, trash.requests.size)
        }
    }

    @Test
    fun `emptying that is found out later leaves nothing in the lists`() = runTest {
        trash.images["a"] = emptyList()
        trash.loses = 1
        trash.canRead = false
        session.contact.value = ServerContact(1, isLost = true)
        val summary = TrashSummary(30, 1, 0)
        assertFalse(actions.emptyTrash(summary, setOf("a")))

        trash.canRead = true
        session.contact.value = ServerContact(2)

        assertEquals(EditNotice.TrashEmptied(summary), notice)
        assertEquals(setOf("a"), changes.state.value.outOfTrash)
        assertEquals(listOf("empty"), trash.requests)
    }

    @Test
    fun `a collection is deleted forever or brought back`() = runTest {
        trash.collections += "m"
        assertTrue(actions.deleteCollection("m", "Mountains"))
        assertEquals(EditNotice.CollectionDeleted("Mountains"), notice)

        server.trashed += "m"
        assertTrue(actions.bringBackCollection("m", "Mountains"))
        assertEquals(EditNotice.CollectionRestored("Mountains", "Mountains"), notice)
    }

    /** MOB-LIB-11. */
    @Test
    fun `compressing says what it freed and is not offered again by itself`() = runTest {
        assertTrue(actions.compressImage("a"))
        assertEquals(EditNotice.ImageCompressed("a", 2_900_000), notice)

        compression.answer = EditAnswer.Refused(ListFailure.Unavailable, "content.compression-not-smaller")
        assertFalse(actions.compressImage("b"))
        assertEquals(EditNotice.ImageNotCompressed("b", NotCompressed.NotSmaller), notice)

        compression.answer = EditAnswer.Refused(ListFailure.Unavailable, "storage.image-unreadable")
        actions.compressImage("c")
        assertFalse((notice as EditNotice.NotDone).canRetry)
    }

    @Test
    fun `whether an image was compressed is found out when the server answers`() = runTest {
        for (wasDone in listOf(true, false)) {
            session.contact.value = ServerContact(1, isLost = true)
            compression.answer = EditAnswer.Lost
            compression.canRead = false
            assertFalse(actions.compressImage("a"))
            assertEquals(false, (notice as EditNotice.NotDone).reason.isKnown)

            compression.requests = 0
            compression.canRead = true
            compression.isCompressed = wasDone
            session.contact.value = ServerContact(2)

            val open = EditNotice.NotDone(EditAction.CompressImage("a"), EditFailure(ListFailure.Unavailable))
            assertEquals(if (wasDone) EditNotice.ImageCompressed("a", null) else open, notice)
            assertEquals(0, compression.requests)
        }
    }

    /** CORE-COMP-4. */
    @Test
    fun `several images are handed to the server and one alone is compressed at once`() = runTest {
        assertEquals(setOf("a"), actions.compressImages(listOf("a"), originals = 1))
        assertEquals(EditNotice.ImageCompressed("a", 2_900_000), notice)
        assertEquals(emptyList(), compression.started)

        val ids = List(1200) { "i$it" }
        assertEquals(ids.toSet(), actions.compressImages(ids, originals = 1100))
        assertEquals(listOf(500, 500, 200), compression.started)
        assertEquals(EditNotice.ImagesCompressing(1100), notice)
    }

    @Test
    fun `an image that cannot get smaller does not stay selected but one that failed does`() = runTest {
        compression.answer = EditAnswer.Refused(ListFailure.Unavailable, "content.compression-not-smaller")
        assertEquals(setOf("a"), actions.compressImages(listOf("a"), originals = 1))
        compression.answer = EditAnswer.Refused(ListFailure.Unavailable, "storage.image-unreadable")
        assertEquals(emptySet(), actions.compressImages(listOf("a"), originals = 1))
    }

    @Test
    fun `the server is not reached for a selection`() = runTest {
        compression.canRead = false
        assertEquals(emptySet(), actions.compressImages(listOf("a", "b"), originals = 2))

        assertEquals(EditAction.CompressImages(listOf("a", "b"), emptySet()), (notice as EditNotice.NotDone).action)
        assertFalse((notice as EditNotice.NotDone).canRetry)
        assertEquals(emptyList(), compression.started)
    }
}
