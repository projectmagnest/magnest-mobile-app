package io.projectmagnest.content.internal

import io.projectmagnest.content.MoveImagesResult
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.DeleteSectionResult
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.RestoreSectionResult
import io.projectmagnest.content.SaveSectionResult
import io.projectmagnest.content.sectionNameProblemOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CORE-SEC-4, 7 and 8. */
class DefaultSectionEditorTest {

    private val server = FakeSections().apply { put("p", "Peaks", images = 14) }
    private val changes = ContentChanges()
    private val editor = DefaultSectionEditor(server, server, changes, CoroutineScope(Dispatchers.Unconfined))
    private val unknown = EditFailure(ListFailure.Unavailable, isKnown = false)
    private val notDone = EditFailure(ListFailure.Unavailable)

    private fun nameOf(result: SaveSectionResult) = assertIs<SaveSectionResult.Saved>(result).section.name

    // region create

    @Test
    fun `a new section is created without the spaces around its name and every list loads again`() = runTest {
        assertEquals("Lakes", nameOf(editor.createSection("m", " Lakes ")))
        assertEquals(1, changes.state.value.times)
    }

    @Test
    fun `every problem with a name is told apart`() = runTest {
        assertEquals(SaveSectionResult.BadName(NameProblem.TAKEN), editor.createSection("m", "peaks"))
        server.refusal = "content.section-name-invalid"
        assertEquals(SaveSectionResult.BadName(NameProblem.TOO_LONG), editor.createSection("m", "x"))
        assertEquals(0, changes.state.value.times)
    }

    @Test
    fun `no name is reserved for a section`() {
        assertEquals(NameProblem.EMPTY, sectionNameProblemOf(" "))
        assertEquals(NameProblem.TOO_LONG, sectionNameProblemOf("x".repeat(101)))
        assertNull(sectionNameProblemOf("Unsorted"))
    }

    @Test
    fun `a section whose creation got no answer is found by its name`() = runTest {
        server.loses = true
        assertEquals("Lakes", nameOf(editor.createSection("m", "Lakes")))

        server.doesIt = false
        assertEquals(SaveSectionResult.Failed(notDone), editor.createSection("m", "Snow"))
        assertEquals(SaveSectionResult.BadName(NameProblem.TAKEN), editor.createSection("m", "Peaks"), "it was there before")
    }

    @Test
    fun `creating again after an unknown outcome finds the first one instead of a taken name`() = runTest {
        server.loses = true
        server.afterChange = { server.canRead = false }
        assertEquals(SaveSectionResult.Failed(unknown), editor.createSection("m", "Lakes"))

        server.loses = false
        server.canRead = true
        assertEquals("Lakes", nameOf(editor.createSection("m", "Lakes")))
        assertEquals(2, server.sections.size)
    }

    @Test
    fun `a collection that is deleted meanwhile leaves every list`() = runTest {
        server.isCollectionGone = true
        assertEquals(SaveSectionResult.Gone, editor.createSection("m", "Lakes"))
        assertEquals(setOf("m"), changes.state.value.gone)
    }

    // endregion
    // region rename

    @Test
    fun `a section is renamed also when only the capitals change`() = runTest {
        assertEquals("PEAKS", nameOf(editor.renameSection("m", "p", "Peaks", "PEAKS")))
        server.put("l", "Lakes")
        assertEquals(SaveSectionResult.BadName(NameProblem.TAKEN), editor.renameSection("m", "p", "PEAKS", "lakes"))
    }

    @Test
    fun `a name that was changed elsewhere is not overwritten`() = runTest {
        server.put("p", "Summits")
        assertEquals(SaveSectionResult.Conflict("Summits"), editor.renameSection("m", "p", "Peaks", "Tops"))
        assertEquals("Summits", nameOf(editor.renameSection("m", "p", "Peaks", "Summits")), "the same on both sides")
    }

    @Test
    fun `after a lost answer the server says whether the new name is there`() = runTest {
        server.loses = true
        assertEquals("Tops", nameOf(editor.renameSection("m", "p", "Peaks", "Tops")))
        server.doesIt = false
        assertEquals(SaveSectionResult.Failed(notDone), editor.renameSection("m", "p", "Tops", "Hills"))
        server.afterChange = { server.canRead = false }
        assertEquals(SaveSectionResult.Failed(unknown), editor.renameSection("m", "p", "Tops", "Hills"))
    }

    @Test
    fun `a section that is deleted meanwhile leaves every list and its images come back`() = runTest {
        server.sections.clear()
        assertEquals(SaveSectionResult.Gone, editor.renameSection("m", "p", "Peaks", "Tops"))
        assertEquals(setOf("p"), changes.state.value.gone)
        assertEquals(1, changes.state.value.times)
    }

    // endregion
    // region delete

    @Test
    fun `a deleted section comes back with everything`() = runTest {
        assertEquals(DeleteSectionResult.Deleted(14), editor.deleteSection("m", "p"))
        assertEquals(setOf("p"), changes.state.value.gone)

        val back = assertIs<RestoreSectionResult.Restored>(editor.restoreSection("m", "p")).section
        assertEquals("Peaks" to 14L, back.name to back.imageCount)
        assertEquals(emptySet(), changes.state.value.gone)
    }

    @Test
    fun `its images may be shown elsewhere again after it is deleted and after it is back`() = runTest {
        val outside = ImageGrid.OutsideSections("m")
        val peaks = ImageGrid.Section("m", "p")
        fun isIn(grid: ImageGrid) = changes.state.value.missing(setOf("a"), grid).isEmpty()

        changes.onPlaced("m", mapOf("a" to "p"))
        editor.deleteSection("m", "p")
        assertTrue(isIn(outside))
        changes.onPlaced("m", mapOf("a" to null))
        editor.restoreSection("m", "p")
        assertTrue(isIn(peaks))
    }

    @Test
    fun `a taken name gets a number`() = runTest {
        editor.deleteSection("m", "p")
        server.put("q", "Peaks")
        assertEquals("Peaks 2", assertIs<RestoreSectionResult.Restored>(editor.restoreSection("m", "p")).section.name)
    }

    @Test
    fun `after an hour it cannot be put back`() = runTest {
        editor.deleteSection("m", "p")
        server.deleted.clear()
        assertEquals(RestoreSectionResult.Failed(EditFailure(ListFailure.SectionGone)), editor.restoreSection("m", "p"))
    }

    @Test
    fun `lost answers to deleting and restoring are found out`() = runTest {
        server.loses = true
        assertEquals(DeleteSectionResult.Deleted(null), editor.deleteSection("m", "p"))
        assertIs<RestoreSectionResult.Restored>(editor.restoreSection("m", "p"))

        server.doesIt = false
        assertEquals(DeleteSectionResult.Failed(notDone), editor.deleteSection("m", "p"))
        server.canRead = false
        assertEquals(DeleteSectionResult.Failed(unknown), editor.deleteSection("m", "p"))
        assertEquals(RestoreSectionResult.Failed(unknown), editor.restoreSection("m", "p"))
    }

    // endregion

    // region move

    @Test
    fun `where the images were comes from the server`() = runTest {
        server.places += mapOf("a" to null, "b" to "p")
        val moved = editor.moveToSections("m", mapOf("a" to "p", "b" to "p"), from = "x")
        assertEquals(MoveImagesResult.Moved(mapOf("a" to null, "b" to "p")), moved)
    }

    @Test
    fun `a move whose answer got lost is sent again and remembers where the images were`() = runTest {
        server.put("l", "Lakes")
        server.places["a"] = "p"
        server.loses = true
        server.afterChange = { server.loses = server.moves.size < 2 }
        assertEquals(MoveImagesResult.Moved(mapOf("a" to "p")), editor.moveToSections("m", mapOf("a" to "l"), from = "p"))
    }

    @Test
    fun `an image that is not in the collection any more leaves its lists`() = runTest {
        assertEquals(MoveImagesResult.Moved(emptyMap()), editor.moveToSections("m", mapOf("a" to "p"), from = null))
        assertEquals(setOf("a"), changes.state.value.left[ImageGrid.Collection("m")])
    }

    // endregion
}
