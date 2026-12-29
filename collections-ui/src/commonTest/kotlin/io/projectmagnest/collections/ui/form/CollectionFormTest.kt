package io.projectmagnest.collections.ui.form

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.collections.ui.collection.CollectionBody
import io.projectmagnest.collections.ui.collection.CollectionMenu
import io.projectmagnest.collections.ui.collection.CollectionViewModel
import io.projectmagnest.collections.ui.collection.PageKind
import io.projectmagnest.collections.ui.screen.CollectionsViewModel
import io.projectmagnest.collections.ui.screen.FakeCollectionsInteractor
import io.projectmagnest.collections.ui.screen.collection
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.CollectionField
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.RestoreCollectionResult
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.content.ServerContact
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.libcommon.paging.PagingConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-LIB-6 with CORE-COL-2, 3, 5 and 7: creating, editing and trashing a collection. */
class CollectionFormTest {

    private val interactor = FakeCollectionsInteractor().apply { entries["c1"] = CollectionEntryResult.Loaded(collection(1)) }
    private val paging = PagingConfig(pageSize = 10, prefetchDistance = 2)
    private val inside = SavedStateHandle(mapOf(CollectionsRoutes.ARG_ID to "c1"))

    private fun list(savedState: SavedStateHandle = SavedStateHandle()) = CollectionsViewModel(savedState, interactor, paging)

    /** The page asks for its collection together with its images. */
    private fun page(savedState: SavedStateHandle = inside) = CollectionViewModel(savedState, interactor, paging)

    private fun CollectionsViewModel.type(name: String) = onFormChanged(CollectionField.NAME, name)
    private val CollectionsViewModel.form get() = uiState.value.form
    private val CollectionViewModel.form get() = uiState.value.form
    private fun saved(name: String) = SaveCollectionResult.Saved(collection(1).copy(name = name))
    private fun failed(isKnown: Boolean) = SaveCollectionResult.Failed(EditFailure(ListFailure.Unavailable, isKnown))

    @Test
    fun `a new collection closes the form only when the server has it`() = runMainTest {
        val vm = list()
        vm.onNewCollection()
        vm.type("Dunes")
        vm.onFormChanged(CollectionField.DESCRIPTION, "Sand")
        vm.onFormSaved()
        assertEquals(true, vm.form?.isSaving)
        assertEquals(CollectionTexts("Dunes", "Sand"), interactor.saves.single().second)

        interactor.answerSave(saved("Dunes"))
        assertNull(vm.form)
    }

    @Test
    fun `a bad name is said at its field and everything typed stays`() = runMainTest {
        val vm = list()
        vm.onNewCollection()
        vm.onFormSaved()
        assertEquals(NameProblem.EMPTY, vm.form?.nameProblem)
        vm.type(" unsorted")
        vm.onFormSaved()
        assertEquals(NameProblem.RESERVED, vm.form?.nameProblem)
        vm.type("x".repeat(101))
        vm.onFormSaved()
        assertEquals(NameProblem.TOO_LONG, vm.form?.nameProblem)
        assertEquals(0, interactor.saves.size)

        vm.type("Mountains")
        vm.onFormSaved()
        interactor.answerSave(SaveCollectionResult.BadName(NameProblem.TAKEN))
        assertEquals(NameProblem.TAKEN, vm.form?.nameProblem)
        assertEquals("Mountains", vm.form?.mine?.name)
        vm.type("Mountains 2")
        assertNull(vm.form?.nameProblem)
    }

    @Test
    fun `a description that is too long is not sent`() = runMainTest {
        val vm = list()
        vm.onNewCollection()
        vm.type("Dunes")
        vm.onFormChanged(CollectionField.DESCRIPTION, "x".repeat(2001))
        vm.onFormSaved()

        assertEquals(true, vm.form?.isDescriptionTooLong)
        assertEquals(0, interactor.saves.size)
    }

    @Test
    fun `leaving asks only when something was typed`() = runMainTest {
        val vm = list()
        vm.onNewCollection()
        vm.onFormClosed()
        assertNull(vm.form)

        vm.onNewCollection()
        vm.type("Dunes")
        vm.onFormClosed()
        assertEquals(true, vm.form?.isLeaving)
        vm.onFormKept()
        assertEquals("Dunes", vm.form?.mine?.name)
        vm.onFormClosed()
        vm.onFormDiscarded()
        assertNull(vm.form)
    }

    @Test
    fun `typed text is there again after Android closed the app`() = runMainTest {
        val state = SavedStateHandle()
        list(state).apply { onNewCollection() }.type("Dunes")

        assertEquals("Dunes", list(state).form?.mine?.name)
    }

    @Test
    fun `without a connection nothing is opened or sent and nothing is lost`() = runMainTest {
        interactor.canEdit.value = false
        val vm = list()
        assertFalse(vm.uiState.value.canCreate)
        assertFalse(vm.uiState.value.isOffline, "the app is still looking for the server")
        interactor.contact.value = ServerContact(1, isLost = true)
        assertTrue(vm.uiState.value.isOffline)
        vm.onNewCollection()
        assertNull(vm.form)

        interactor.canEdit.value = true
        vm.onNewCollection()
        vm.type("Dunes")
        interactor.canEdit.value = false
        vm.onFormSaved()
        assertEquals(FormProblem.NoConnection, vm.form?.problem)
        assertEquals(0, interactor.saves.size)

        interactor.canEdit.value = true
        interactor.contact.value = ServerContact(2)
        assertEquals(0, interactor.saves.size, "an edit is never kept for later")
        assertEquals("Dunes", vm.form?.mine?.name)
    }

    @Test
    fun `an unknown outcome is cleared up when the server answers`() = runMainTest {
        val vm = list()
        vm.onNewCollection()
        vm.type("Dunes")
        vm.onFormSaved()
        interactor.contact.value = ServerContact(1, isLost = true)
        interactor.answerSave(failed(isKnown = false))
        assertEquals(FormProblem.Unknown, vm.form?.problem)

        interactor.contact.value = ServerContact(2)
        interactor.checks.single().complete(saved("Dunes"))
        assertNull(vm.form)
        assertEquals(1, interactor.saves.size)
    }

    @Test
    fun `the page shows the new name as soon as it is saved`() = runMainTest {
        val vm = page()
        vm.onEdit()
        assertEquals(CollectionTexts("Name 1", ""), vm.form?.base)
        vm.onFormChanged(CollectionField.NAME, "Hills")
        assertEquals("Name 1", vm.uiState.value.header?.name)
        vm.onFormSaved()
        interactor.answerSave(saved("Hills"))

        assertEquals("Hills", vm.uiState.value.header?.name)
        assertNull(vm.form)
    }

    @Test
    fun `what only the phone remembers cannot be edited`() = runMainTest {
        interactor.entries.clear()
        interactor.keptEntries.value = listOf(collection(1))
        val vm = page()

        assertEquals(CollectionMenu(canChange = false, canSelect = false, hasSections = true, isHidden = false), vm.uiState.value.menu)
        vm.onEdit()
        assertNull(vm.form)
    }

    @Test
    fun `a name changed on both sides is decided by the user`() = runMainTest {
        val vm = page()
        vm.onEdit()
        vm.onFormChanged(CollectionField.NAME, "Mine")
        vm.onFormSaved()
        interactor.answerSave(SaveCollectionResult.Conflict(setOf(CollectionField.NAME), CollectionTexts("Theirs", "")))
        assertEquals(FormProblem.Conflict, vm.form?.problem)
        vm.onFormSaved()
        assertEquals(1, interactor.saves.size, "not before it is decided")

        vm.onFormConflictSolved(CollectionField.NAME, keepMine = true)
        assertEquals("Mine", interactor.saves.last().second.name)
        assertEquals(2, interactor.saves.size)
    }

    @Test
    fun `a collection trashed elsewhere can be restored and saved`() = runMainTest {
        val vm = page()
        vm.onEdit()
        vm.onFormChanged(CollectionField.DESCRIPTION, "Ridges")
        vm.onFormSaved()
        interactor.answerSave(SaveCollectionResult.Gone)
        assertEquals(FormProblem.Gone, vm.form?.problem)

        vm.onFormRestoreAndSave()
        assertEquals(FormProblem.Deleted, vm.form?.problem)
        interactor.restoring = RestoreCollectionResult.Restored(collection(1).copy(name = "Name 1 2"))
        vm.onFormRestoreAndSave()
        assertEquals(CollectionTexts("Name 1 2", "Ridges"), interactor.saves.last().second)
    }

    @Test
    fun `moving to the trash closes the page without calling it deleted`() = runMainTest {
        val vm = page()
        vm.onMoveToTrash()
        vm.onMoveToTrash()
        assertEquals(listOf("Name 1"), interactor.trashed)
        interactor.changes.value = ChangedContent(gone = setOf("c1"))
        assertNotEquals(CollectionBody.Gone, vm.uiState.value.body)

        interactor.trashing.complete(true)
        assertTrue(vm.uiState.value.isTrashed)
    }

    @Test
    fun `Unsorted can be neither edited nor trashed`() = runMainTest {
        assertEquals(PageKind.Unsorted, page(SavedStateHandle()).uiState.value.menu?.kind)
    }
}
