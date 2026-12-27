package io.projectmagnest.item.ui.screen

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageTexts
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.SaveTextsResult
import io.projectmagnest.content.ServerContact
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.TextField
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.item.ui.api.ItemRoutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-LIB-9: the title and the description in the item view. */
@OptIn(ExperimentalCoroutinesApi::class)
class ItemTextsTest {

    private val interactor = FakeItemInteractor()
    private val savedState = SavedStateHandle(mapOf(ItemRoutes.ARG_ID to "i1", ItemRoutes.ARG_IN to ItemRoutes.IN_LIBRARY))
    private val base = ImageTexts("Title i1", "")

    private fun vm() = ItemViewModel(savedState, interactor).also { it.onDetailsOpened() }

    private val ItemViewModel.ux get() = uiState.value
    private val ItemViewModel.texts get() = requireNotNull(ux.texts)

    private fun ItemViewModel.type(title: String) = onTextChanged(TextField.TITLE, title)

    private fun answer(result: SaveTextsResult) = interactor.saves.last().third.complete(result)

    private fun saved(title: String, about: String = "") =
        SaveTextsResult.Saved(ImageDetails(image("i1").copy(title = title), StoredFile("jpeg", 9), description = about.ifEmpty { null }))

    @Test
    fun `a text is saved when the user leaves the field and confirmed for a moment`() = runMainTest {
        val vm = vm()
        vm.type("Hut")
        assertEquals(0, interactor.saves.size)

        vm.onTextLeft()
        assertEquals(base to base.copy(title = "Hut"), interactor.saves.single().let { it.first to it.second })
        assertFalse(vm.texts.title.isSaved, "not before the server has it")
        answer(saved("Hut"))

        assertTrue(vm.texts.title.isSaved)
        assertFalse(vm.texts.description.isSaved)
        assertEquals("Hut", vm.ux.about?.title)
        pass(2_001)
        assertFalse(vm.texts.title.isSaved)
    }

    private fun TestScope.pass(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    @Test
    fun `leaving a field that was not changed sends nothing`() = runMainTest {
        val vm = vm()
        vm.onTextLeft()
        vm.type("Hut")
        vm.type("Title i1")
        vm.onTextLeft()
        vm.onDetailsClosed()

        assertEquals(0, interactor.saves.size)
        assertNull(vm.ux.leaving)
    }

    @Test
    fun `a text that is too long stays and is marked and not sent`() = runMainTest {
        val vm = vm()
        vm.type("x".repeat(201))
        assertTrue(vm.texts.title.isTooLong)

        vm.onDetailsClosed()

        assertEquals(0, interactor.saves.size)
        assertEquals(ItemLeaving.Question(TextsProblem.TooLong), vm.ux.leaving)
        vm.onKeepEditing()
        assertTrue(vm.ux.areDetailsOpen)
        assertEquals(201, vm.texts.title.text.length)
    }

    @Test
    fun `what is typed while saving is kept and saved after it`() = runMainTest {
        val vm = vm()
        vm.type("Hut")
        vm.onTextLeft()
        vm.onTextChanged(TextField.DESCRIPTION, "At six")
        vm.onTextLeft()
        assertEquals(1, interactor.saves.size, "one after the other")
        answer(saved("Hut"))

        assertEquals("At six", vm.texts.description.text)
        assertEquals(ImageTexts("Hut", "") to ImageTexts("Hut", "At six"), interactor.saves.last().let { it.first to it.second })
    }

    @Test
    fun `closing the details saves and only a failure asks`() = runMainTest {
        val vm = vm()
        vm.type("Hut")
        vm.onDetailsClosed()
        assertEquals(ItemLeaving.Saving, vm.ux.leaving)
        answer(saved("Hut"))
        assertNull(vm.ux.leaving)

        vm.type("Hut 2")
        vm.onDetailsClosed()
        answer(SaveTextsResult.Failed(ListFailure.Unavailable))
        assertEquals(ItemLeaving.Question(TextsProblem.Failed), vm.ux.leaving)
        vm.onTextsDiscarded()
        assertNull(vm.ux.leaving)
        assertEquals("Hut", vm.texts.title.text)
    }

    /** MOB-CONN-8. */
    @Test
    fun `without a connection nothing can be started and a text that was begun stays`() = runMainTest {
        val vm = vm()
        interactor.canEdit.value = false
        assertFalse(vm.texts.isEnabled)

        interactor.canEdit.value = true
        vm.type("Hut")
        interactor.canEdit.value = false
        vm.onTextLeft()

        assertEquals(0, interactor.saves.size)
        assertEquals(TextsProblem.NoConnection, vm.texts.problem)
        assertEquals("Hut", vm.texts.title.text)
        interactor.canEdit.value = true
        interactor.contact.value = ServerContact(2)
        assertEquals(0, interactor.saves.size, "an edit is never kept for later")
        assertEquals(TextsProblem.Failed, vm.texts.problem, "it is still not saved")
        vm.onTextsRetry()
        assertEquals(1, interactor.saves.size)
    }

    @Test
    fun `an unknown outcome is looked up when the server answers again`() = runMainTest {
        val vm = vm()
        vm.type("Hut")
        vm.onTextLeft()
        answer(SaveTextsResult.Failed(ListFailure.Unavailable, isKnown = false))
        assertEquals(TextsProblem.Unknown, vm.texts.problem)

        interactor.contact.value = ServerContact(2)
        interactor.checks.single().complete(saved("Hut"))

        assertNull(vm.texts.problem)
        assertEquals(1, interactor.saves.size)
    }

    @Test
    fun `the user chooses between two texts and neither is lost before`() = runMainTest {
        val vm = vm()
        vm.type("Mine")
        vm.onTextLeft()
        val conflict = SaveTextsResult.Conflict(setOf(TextField.TITLE), ImageTexts("Theirs", "New"))
        answer(conflict)
        assertEquals("Mine" to "Theirs", vm.texts.title.let { it.text to it.theirs })

        vm.onConflictSolved(TextField.TITLE, keepMine = true)
        assertEquals(ImageTexts("Theirs", "") to ImageTexts("Mine", ""), interactor.saves.last().let { it.first to it.second })
        answer(conflict)
        vm.onConflictSolved(TextField.TITLE, keepMine = false)

        assertEquals(2, interactor.saves.size, "the other one is saved already")
        assertNull(vm.texts.problem)
    }

    @Test
    fun `an image that was moved to the trash is restored first and the text is not lost`() = runMainTest {
        val vm = vm()
        vm.type("Hut")
        interactor.changes.value = interactor.changes.value.copy(gone = setOf("i1"))
        assertTrue(vm.ux.areDetailsOpen)
        vm.onTextLeft()
        answer(SaveTextsResult.InTrash)
        assertEquals(TextsProblem.InTrash, vm.texts.problem)

        vm.onRestoreAndSave()

        assertEquals(listOf("i1"), interactor.restored)
        assertEquals("Hut", interactor.saves.last().second.title)
    }

    @Test
    fun `a text survives that Android closes the app`() = runMainTest {
        vm().type("Hut")

        val vm = ItemViewModel(SavedStateHandle(savedState.keys().associateWith { savedState.get<Any>(it) }), interactor)

        assertTrue(vm.ux.areDetailsOpen)
        assertEquals("Hut", vm.texts.title.text)
        vm.onTextLeft()
        assertEquals(base, interactor.saves.last().first, "what the user started from")
    }
}
