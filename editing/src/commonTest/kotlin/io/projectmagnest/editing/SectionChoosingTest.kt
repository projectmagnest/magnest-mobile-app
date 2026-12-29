package io.projectmagnest.editing

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.SaveSectionResult
import io.projectmagnest.content.Section
import io.projectmagnest.content.SectionEditor
import io.projectmagnest.content.SectionsResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CORE-SEC-5 and 6: the sheet "Move to section". */
class SectionChoosingTest {

    private class FakeEditor : SectionEditor {
        val creations = mutableListOf<Pair<String, CompletableDeferred<SaveSectionResult>>>()
        override suspend fun createSection(collectionId: String, name: String) =
            CompletableDeferred<SaveSectionResult>().also { creations += name to it }.await()
        override suspend fun renameSection(collectionId: String, id: String, base: String, name: String) = error("not used")
        override suspend fun checkSection(collectionId: String, id: String?, name: String) = error("not used")
        override suspend fun deleteSection(collectionId: String, id: String) = error("not used")
        override suspend fun restoreSection(collectionId: String, id: String) = error("not used")
        override suspend fun moveToSections(collectionId: String, places: Map<String, String?>, from: String?, wasDone: Boolean) =
            error("not used")
    }

    private fun section(id: String, name: String) = Section(id, "m", name, 3, null)

    private val mountains = NamedCollection("m", "Mountains")
    private var sections: SectionsResult = SectionsResult.Loaded(listOf(section("p", "Peaks"), section("l", "Lakes")))
    private val editor = FakeEditor()
    private val saved = SavedStateHandle()
    private val moves = mutableListOf<Pair<NamedSection?, String?>>()

    private fun choosing() =
        SectionChoosing(CoroutineScope(Dispatchers.Unconfined), saved, editor, { sections }) { _, to, from -> moves += to to from }

    private val SectionChoosing.now get() = assertNotNull(state.value)
    private val SectionChoosing.rows get() = assertNotNull(now.toPicker()).rows

    @Test
    fun `no section comes first and where the images are is marked`() {
        val choosing = choosing()
        choosing.open(mountains, images = 3, now = "p")
        assertEquals(listOf(null, "p", "l"), choosing.rows.map { it.id })
        assertEquals(listOf("p"), choosing.rows.filter { it.isNow && it.isSelected }.map { it.id })
        assertFalse(choosing.now.canMove, "they are there already")
    }

    @Test
    fun `the choice is reported and the sheet closes`() {
        val choosing = choosing()
        choosing.open(mountains, images = 1, now = "p")
        choosing.onSectionPicked("l")
        choosing.onSectionChosen()
        choosing.open(mountains, images = 1, now = "l")
        choosing.onSectionPicked(null)
        choosing.onSectionChosen()
        assertEquals(listOf<Pair<NamedSection?, String?>>(NamedSection("l", "Lakes") to "p", null to "l"), moves)
        assertNull(choosing.state.value)
    }

    @Test
    fun `more than ten sections can be searched`() {
        val choosing = choosing()
        choosing.open(mountains, images = 1, now = null)
        assertNull(choosing.now.toPicker()?.search)

        sections = SectionsResult.Loaded((1..200).map { section("s$it", "Section $it") })
        choosing.open(mountains, images = 1, now = null)
        assertEquals(201, choosing.rows.size)
        choosing.onSectionSearch(" section 20 ")
        assertEquals(listOf(null, "s20"), choosing.rows.map { it.id }.take(2))
    }

    @Test
    fun `Move with a name in the field creates the section and moves there`() {
        val choosing = choosing()
        choosing.open(mountains, images = 1, now = null)
        choosing.onNewSectionName()
        assertFalse(choosing.now.canMove)
        choosing.onNewSectionNameChange("Snow")
        choosing.onSectionChosen()
        choosing.onSectionChosen()
        choosing.onSectionChooserDismissed()
        assertNotNull(choosing.state.value, "while it is being created")
        editor.creations.single().second.complete(SaveSectionResult.Saved(section("s", "Snow")))

        assertEquals(listOf<Pair<NamedSection?, String?>>(NamedSection("s", "Snow") to null), moves)
        assertNull(choosing.state.value)
    }

    @Test
    fun `a new section is only picked when its name is confirmed with the keyboard`() {
        val choosing = choosing()
        choosing.open(mountains, images = 1, now = null)
        choosing.onNewSectionName()
        choosing.onNewSectionNameChange("Snow")
        choosing.onNewSectionNameDone()
        editor.creations.single().second.complete(SaveSectionResult.Saved(section("s", "Snow")))
        assertEquals(listOf("s"), choosing.rows.filter { it.isSelected }.map { it.id })
        assertEquals(emptyList(), moves)
    }

    @Test
    fun `a name that does not work stays in the field with the reason`() {
        val choosing = choosing()
        choosing.open(mountains, images = 1, now = null)
        choosing.onNewSectionName()
        choosing.onNewSectionNameChange("peaks")
        choosing.onSectionChosen()
        editor.creations.last().second.complete(SaveSectionResult.BadName(NameProblem.TAKEN))
        assertEquals(NewCollectionField("peaks", NewCollectionProblem.Name(NameProblem.TAKEN)), choosing.now.newSection)
        choosing.onSectionChosen()
        editor.creations.last().second.complete(SaveSectionResult.Failed(EditFailure(ListFailure.Unavailable, isKnown = false)))
        assertEquals(NewCollectionProblem.Unknown, choosing.now.newSection?.problem)
        assertEquals(emptyList(), moves)
    }

    @Test
    fun `closing asks only when a name would be lost`() {
        val choosing = choosing()
        choosing.open(mountains, images = 1, now = null)
        choosing.onNewSectionName()
        choosing.onNewSectionNameChange("Snow")
        choosing.onSectionChooserDismissed()
        assertTrue(choosing.now.isLeaving)
        choosing.onSectionChooserKept()
        assertFalse(choosing.now.isLeaving)
        choosing.onNewSectionNameDismissed()
        choosing.onSectionChooserDismissed()
        assertNull(choosing.state.value)
    }

    @Test
    fun `it is still open after Android closed the app`() {
        val before = choosing()
        before.open(mountains, images = 3, now = "p")
        before.onSectionPicked("l")
        before.onNewSectionName()
        before.onNewSectionNameChange("Sn")

        val after = choosing()
        assertEquals("l", after.now.picked)
        assertEquals("p", after.now.now)
        assertEquals(3, after.now.images)
        assertEquals("Sn", after.now.newSection?.name)
        assertEquals(3, after.rows.size)
    }

    @Test
    fun `sections that do not load are asked for again`() {
        sections = SectionsResult.Failed(ListFailure.Unavailable)
        val choosing = choosing()
        choosing.open(mountains, images = 1, now = null)
        assertTrue(choosing.now.hasFailed)
        assertFalse(choosing.now.canMove)

        sections = SectionsResult.Loaded(listOf(section("p", "Peaks")))
        choosing.onSectionsRetry()
        assertEquals(2, choosing.rows.size)
        choosing.onSectionPicked("p")
        choosing.onCanEdit(false)
        assertFalse(choosing.now.canMove)
    }
}
