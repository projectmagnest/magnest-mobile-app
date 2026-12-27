package io.projectmagnest.content.internal

import kotlin.test.assertNull
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageDetailsSource
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageTexts
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.SaveTextsResult
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.TextField
import io.projectmagnest.content.characterCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

/** MOB-LIB-9, CORE-ITEM-3. */
class DefaultImageEditorTest {

    /** A server with one image. */
    private class FakeServer : EditCalls, ImageDetailsSource {
        var texts: ImageTexts? = ImageTexts("Hut", "Evening")
        var isTrashed = false
        var canRead = true

        /** The next change is done or not, and its answer never arrives. */
        var loses = false
        var doesIt = true
        var afterPut: () -> Unit = {}
        val puts = mutableListOf<ImageTexts>()
        var restores = 0

        private fun details(texts: ImageTexts) = ImageDetails(
            ServerImage("a", 4, 3, Instant.fromEpochSeconds(0), texts.title.ifEmpty { null }),
            StoredFile("jpeg", 9),
            description = texts.description.ifEmpty { null },
        )

        override suspend fun details(id: String, grid: ImageGrid?): ImageDetailsResult {
            if (!canRead) return ImageDetailsResult.Failed(ListFailure.Unavailable)
            return texts?.takeIf { !isTrashed }?.let { ImageDetailsResult.Loaded(details(it)) }
                ?: ImageDetailsResult.Failed(ListFailure.Gone)
        }

        override suspend fun putTexts(id: String, texts: ImageTexts): EditAnswer<ImageDetails> {
            puts += texts
            if (doesIt) this.texts = texts
            afterPut()
            return if (loses) EditAnswer.Lost else EditAnswer.Done(details(texts))
        }

        var keeps = 0
        override suspend fun keepOriginal(id: String): EditAnswer<Unit> {
            keeps++
            return if (loses && keeps == 1) EditAnswer.Lost else EditAnswer.Done(Unit)
        }

        var trashes = 0
        override suspend fun trashImages(ids: List<String>): EditAnswer<Unit> {
            trashes++
            if (doesIt) isTrashed = true
            return if (loses && (trashes == 1 || !canRead)) EditAnswer.Lost else EditAnswer.Done(Unit)
        }

        override suspend fun restoreImages(ids: List<String>): EditAnswer<Unit> {
            restores++
            isTrashed = false
            return if (loses && restores == 1) EditAnswer.Lost else EditAnswer.Done(Unit)
        }

        override suspend fun isInTrash(id: String) = isTrashed

        val counted = mutableListOf<Int>()
        override suspend fun countInCollections(ids: List<String>): Int? {
            counted += ids.size
            return if (canRead) 1 else null
        }
    }

    private val server = FakeServer()
    private val changes = ContentChanges()
    private val editor = DefaultImageEditor(server, server, changes, CoroutineScope(Dispatchers.Unconfined))
    private val base = ImageTexts("Hut", "Evening")

    /** MOB-LIB-4. */
    @Test
    fun `how many images are in collections is asked in groups the server takes`() = runTest {
        assertEquals(3, editor.countInCollections(List(1200) { "$it" }))
        assertEquals(listOf(500, 500, 200), server.counted)

        server.canRead = false
        assertNull(editor.countInCollections(listOf("a", "b")))
    }

    /** MOB-LIB-12, CORE-ITEM-7. */
    @Test
    fun `an image goes to the trash and a lost answer is asked for again`() = runTest {
        server.loses = true
        assertEquals(null, editor.trash(listOf("a")))
        assertEquals(2, server.trashes)
        assertEquals(setOf("a"), changes.state.value.gone)

        assertEquals(null, editor.restore(listOf("a")))
        assertEquals(emptySet(), changes.state.value.gone)
    }

    @Test
    fun `without any answer it is not known whether an image is in the trash`() = runTest {
        server.loses = true
        server.canRead = false
        assertEquals(EditFailure(ListFailure.Unavailable, isKnown = false), editor.trash(listOf("a")))
        assertEquals(emptySet(), changes.state.value.gone)
    }

    @Test
    fun `a new title is saved without the spaces around it and shown everywhere`() = runTest {
        val result = editor.saveTexts("a", base, base.copy(title = " Old hut  "))

        assertEquals(ImageTexts("Old hut", "Evening"), server.texts)
        assertTrue(result is SaveTextsResult.Saved)
        assertEquals(mapOf<String, String?>("a" to "Old hut"), changes.state.value.titles)
    }

    @Test
    fun `an empty title takes it away`() = runTest {
        editor.saveTexts("a", base, base.copy(title = "  "))

        assertEquals("", server.texts?.title)
        assertEquals(mapOf<String, String?>("a" to null), changes.state.value.titles)
    }

    @Test
    fun `the other text that was changed on the web meanwhile stays`() = runTest {
        server.texts = ImageTexts("Hut", "From the web")

        editor.saveTexts("a", base, base.copy(title = "Mine"))

        assertEquals(ImageTexts("Mine", "From the web"), server.texts)
    }

    @Test
    fun `the same text changed on both sides is asked about and nothing is saved`() = runTest {
        server.texts = ImageTexts("Theirs", "Evening")

        val result = editor.saveTexts("a", base, ImageTexts("Mine", "Morning"))

        assertEquals(SaveTextsResult.Conflict(setOf(TextField.TITLE), ImageTexts("Theirs", "Evening")), result)
        assertEquals(emptyList(), server.puts)
    }

    @Test
    fun `the same words on both sides need no question and no request`() = runTest {
        server.texts = ImageTexts("Same", "Evening")

        assertTrue(editor.saveTexts("a", base, base.copy(title = "Same")) is SaveTextsResult.Saved)
        assertEquals(emptyList(), server.puts)
    }

    @Test
    fun `an image in the trash is told apart from one that is gone`() = runTest {
        server.isTrashed = true
        assertEquals(SaveTextsResult.InTrash, editor.saveTexts("a", base, base.copy(title = "Mine")))

        server.isTrashed = false
        server.texts = null
        assertEquals(SaveTextsResult.Gone, editor.saveTexts("a", base, base.copy(title = "Mine")))
    }

    @Test
    fun `after a lost answer the server is asked what it did`() = runTest {
        server.loses = true
        assertTrue(editor.saveTexts("a", base, base.copy(title = "Mine")) is SaveTextsResult.Saved)

        server.texts = base
        server.doesIt = false
        assertEquals(SaveTextsResult.Failed(ListFailure.Unavailable), editor.saveTexts("a", base, base.copy(title = "Mine")))
    }

    @Test
    fun `while the server is away the outcome is not known and later it is`() = runTest {
        server.loses = true
        server.afterPut = { server.canRead = false }

        val result = editor.saveTexts("a", base, base.copy(title = "Mine"))
        assertEquals(SaveTextsResult.Failed(ListFailure.Unavailable, isKnown = false), result)
        assertEquals(emptyMap(), changes.state.value.titles)

        server.canRead = true
        assertTrue(editor.checkTexts("a", base.copy(title = "Mine")) is SaveTextsResult.Saved)
        assertEquals(1, server.puts.size)
        assertEquals(mapOf<String, String?>("a" to "Mine"), changes.state.value.titles)
    }

    @Test
    fun `restoring is sent again after a lost answer`() = runTest {
        changes.onRemoved(listOf("a"))
        server.isTrashed = true
        server.loses = true

        assertEquals(null, editor.restore(listOf("a")))

        assertEquals(2, server.restores)
        assertEquals(emptySet(), changes.state.value.gone)
    }

    @Test
    fun `characters are counted as the server does`() {
        assertEquals(3, "a🏔b".characterCount())
        assertFalse(TextField.TITLE.isTooLong("🏔".repeat(200) + "  "))
        assertTrue(TextField.TITLE.isTooLong("🏔".repeat(201)))
    }

    /** CORE-COMP-2. */
    @Test
    fun `keeping the original is sent once more after a lost answer`() = runTest {
        server.loses = true

        assertEquals(null, editor.keepOriginal("a"))
        assertEquals(2, server.keeps)
    }
}
