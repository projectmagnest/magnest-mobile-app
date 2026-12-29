package io.projectmagnest.collections.ui.form

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.collections.ui.collection.CollectionBody
import io.projectmagnest.collections.ui.collection.CollectionMenu
import io.projectmagnest.collections.ui.collection.CollectionViewModel
import io.projectmagnest.collections.ui.collection.PageKind
import io.projectmagnest.collections.ui.screen.FakeCollectionsInteractor
import io.projectmagnest.collections.ui.screen.collection
import io.projectmagnest.collections.ui.screen.section
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.SaveSectionResult
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.ServerContact
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.libcommon.paging.PagingConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-LIB-14 with CORE-SEC-4, 7 and 8: creating, renaming and deleting a section. */
class SectionFormTest {

    private val interactor = FakeCollectionsInteractor().apply {
        entries["c1"] = CollectionEntryResult.Loaded(collection(1))
        sections = SectionsResult.Loaded(listOf(section(1), section(2)))
    }
    private val inside = SavedStateHandle(mapOf(CollectionsRoutes.ARG_ID to "c1"))

    private fun page(savedState: SavedStateHandle = inside) =
        CollectionViewModel(savedState, interactor, PagingConfig(pageSize = 10, prefetchDistance = 2)).also {
            interactor.answerImages(1..3)
        }

    private fun sectionPage() = page(SavedStateHandle(mapOf(CollectionsRoutes.ARG_ID to "c1", CollectionsRoutes.ARG_SECTION to "s1")))

    private val CollectionViewModel.form get() = uiState.value.sectionForm
    private val CollectionViewModel.cards get() = assertNotNull(assertIs<CollectionBody.Content>(uiState.value.body).sections).cards

    private fun answer(result: SaveSectionResult) = interactor.sectionAnswer.complete(result)

    @Test
    fun `a new section is on the page at once`() = runMainTest {
        val vm = page()
        vm.onNewSection()
        vm.onSectionNameChanged("Snow")
        vm.onSectionSaved()
        assertTrue(assertNotNull(vm.form).isSaving)

        answer(SaveSectionResult.Saved(section(3, images = 0)))
        assertNull(vm.form)
        assertEquals(listOf("s3", "s1", "s2"), vm.cards.map { it.id })
        assertEquals(listOf("create Snow"), interactor.sectionEdits)
    }

    @Test
    fun `a name that cannot be used stays in the form`() = runMainTest {
        val vm = page()
        vm.onNewSection()
        vm.onSectionSaved()
        assertEquals(NameProblem.EMPTY, vm.form?.nameProblem)
        vm.onSectionNameChanged("x".repeat(101))
        vm.onSectionSaved()
        assertEquals(NameProblem.TOO_LONG, vm.form?.nameProblem)
        assertEquals(emptyList(), interactor.sectionEdits)

        vm.onSectionNameChanged("Section 1")
        vm.onSectionSaved()
        answer(SaveSectionResult.BadName(NameProblem.TAKEN))
        assertEquals(SectionForm(null, "", "Section 1", nameProblem = NameProblem.TAKEN), vm.form)
        vm.onSectionNameChanged("Section 1b")
        assertNull(vm.form?.nameProblem)
    }

    @Test
    fun `a card is renamed in place and so is the page of a section`() = runMainTest {
        val vm = page()
        vm.onRenameSection("s2")
        vm.onSectionNameChanged("Lakes")
        vm.onSectionSaved()
        answer(SaveSectionResult.Saved(section(2).copy(name = "Lakes")))
        assertEquals(listOf("Section 1", "Lakes"), vm.cards.map { it.name })
        assertEquals("rename s2 Section 2 > Lakes", interactor.sectionEdits.single())

        val page = sectionPage()
        page.onRenameSection()
        page.onSectionNameChanged("Peaks")
        page.onSectionSaved()
        answer(SaveSectionResult.Saved(section(1).copy(name = "Peaks")))
        assertEquals("Peaks", page.uiState.value.section?.name)
    }

    @Test
    fun `a name that was changed elsewhere is the user's choice`() = runMainTest {
        val vm = page()
        vm.onRenameSection("s1")
        vm.onSectionNameChanged("Mine")
        vm.onSectionSaved()
        answer(SaveSectionResult.Conflict("Theirs"))
        assertEquals("Theirs", vm.form?.theirs)

        vm.onSectionConflictSolved(keepMine = true)
        assertEquals("rename s1 Theirs > Mine", interactor.sectionEdits.last())
        answer(SaveSectionResult.Conflict("Again"))
        vm.onSectionConflictSolved(keepMine = false)
        assertNull(vm.form)
    }

    @Test
    fun `a lost answer is looked up as soon as the server is back`() = runMainTest {
        val vm = page()
        vm.onNewSection()
        vm.onSectionNameChanged("Snow")
        vm.onSectionSaved()
        interactor.contact.value = ServerContact(1, isLost = true)
        answer(SaveSectionResult.Failed(EditFailure(ListFailure.Unavailable, isKnown = false)))
        assertEquals(FormProblem.Unknown, vm.form?.problem)

        interactor.contact.value = ServerContact(2)
        assertEquals("check null Snow", interactor.sectionEdits.last())
        answer(SaveSectionResult.Saved(section(3)))
        assertNull(vm.form)
    }

    @Test
    fun `what was typed is asked about before it is lost and survives the end of the process`() = runMainTest {
        val vm = page()
        vm.onNewSection()
        vm.onSectionNameChanged("Snow")
        assertEquals("Snow", page().form?.name)

        vm.onSectionFormClosed()
        assertTrue(assertNotNull(vm.form).isLeaving)
        vm.onSectionFormKept()
        assertEquals("Snow", vm.form?.name)
        vm.onSectionFormDiscarded()
        assertNull(vm.form)
    }

    @Test
    fun `without a connection nothing can be changed`() = runMainTest {
        interactor.canEdit.value = false
        val vm = page()
        vm.onNewSection()
        vm.onRenameSection("s1")
        vm.onDeleteSection("s1")
        assertNull(vm.form)
        assertEquals(emptyList(), interactor.sectionEdits)
        assertEquals(CollectionMenu(canChange = false, hasSections = true, isHidden = false), vm.uiState.value.menu)

        val page = sectionPage()
        assertEquals(CollectionMenu(canChange = false, kind = PageKind.Section), page.uiState.value.menu)
    }

    @Test
    fun `an older server offers no new section`() = runMainTest {
        interactor.knowsSections.value = false
        assertEquals(CollectionMenu(canChange = true), page().uiState.value.menu)
    }

    @Test
    fun `deleting a section closes its page and only that`() = runMainTest {
        val vm = page()
        vm.onDeleteSection("s2")
        val page = sectionPage()
        page.onDeleteSection()
        interactor.changes.value = ChangedContent(gone = setOf("s1", "s2"))
        assertEquals(CollectionBody.Loading, page.uiState.value.body, "it was not somebody else")

        interactor.trashing.complete(true)
        assertTrue(page.uiState.value.isTrashed)
        assertEquals(false, vm.uiState.value.isTrashed)
        assertEquals(listOf("remove Section 2", "remove Section 1"), interactor.sectionEdits)
    }

    @Test
    fun `the first section of an empty collection`() = runMainTest {
        interactor.sections = SectionsResult.Loaded(emptyList())
        val vm = page()
        interactor.answerImages(ListPageResult.Loaded(emptyList(), null))
        vm.onNewSection()
        vm.onSectionNameChanged("Snow")
        vm.onSectionSaved()
        answer(SaveSectionResult.Saved(section(1, images = 0)))
        assertEquals(listOf("s1"), vm.cards.map { it.id })
    }
}
