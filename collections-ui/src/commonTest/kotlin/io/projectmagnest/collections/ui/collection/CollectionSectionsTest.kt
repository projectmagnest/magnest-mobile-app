package io.projectmagnest.collections.ui.collection

import kotlin.test.assertFalse
import io.projectmagnest.editing.SelectionWork
import io.projectmagnest.content.NamedCollection
import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.collections.ui.screen.FakeCollectionsInteractor
import io.projectmagnest.collections.ui.screen.collection
import io.projectmagnest.collections.ui.screen.section
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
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

/** MOB-LIB-14, CORE-SEC-1 to 3: the sections of a collection, and the page of one. */
class CollectionSectionsTest {

    private val interactor = FakeCollectionsInteractor().apply {
        entries["c1"] = CollectionEntryResult.Loaded(collection(1).copy(imageCount = 20, sectionCount = 2, imagesOutsideSections = 3))
        sections = SectionsResult.Loaded(listOf(section(1, images = 14), section(2, images = 3)))
    }
    private val state = SavedStateHandle(mapOf(CollectionsRoutes.ARG_ID to "c1"))

    private fun vm(savedState: SavedStateHandle = state) = CollectionViewModel(
        savedState,
        interactor,
        PagingConfig(10, prefetchDistance = 2),
    )

    private fun sectionVm() = vm(SavedStateHandle(mapOf(CollectionsRoutes.ARG_ID to "c1", CollectionsRoutes.ARG_SECTION to "s1")))

    private val CollectionViewModel.body get() = uiState.value.body
    private val CollectionViewModel.content get() = assertIs<CollectionBody.Content>(body)
    private val CollectionViewModel.grid get() = assertNotNull(content.sections)

    @Test
    fun `the cards come first and below them only what is in no section`() = runMainTest {
        val vm = vm()
        interactor.answerImages(1..3)

        assertEquals(ImageGrid.OutsideSections("c1"), interactor.imageLoads.single().first)
        assertEquals(
            listOf(SectionCard("s1", "Section 1", 14, "http://home/i1"), SectionCard("s2", "Section 2", 3, "http://home/i2")),
            vm.grid.cards,
        )
        assertEquals(3, vm.grid.imagesOutside)
        assertEquals(OutsideSections.Images, vm.grid.outside)
        assertEquals(listOf("i1", "i2", "i3"), vm.content.tiles.map { it.id })
        assertEquals(CollectionHeader("Name 1", 20, null, sectionCount = 2), vm.uiState.value.header)
    }

    @Test
    fun `a collection without sections looks as before`() = runMainTest {
        interactor.sections = SectionsResult.Loaded(emptyList())
        val vm = vm()
        interactor.answerImages(1..3)

        assertNull(vm.content.sections)
    }

    @Test
    fun `an older server is not asked for sections and shows all images`() = runMainTest {
        interactor.knowsSections.value = false
        val vm = vm()
        interactor.answerImages(1..3)

        assertEquals(ImageGrid.Collection("c1"), interactor.imageLoads.single().first)
        assertNull(vm.content.sections)

        // It was updated while the app was open.
        interactor.knowsSections.value = true
        interactor.answerImages(1..1)
        assertEquals(2, vm.grid.cards.size)
    }

    @Test
    fun `all images are in sections`() = runMainTest {
        val vm = vm()
        assertEquals(OutsideSections.Loading, vm.grid.outside)
        interactor.answerImages(ListPageResult.Loaded(emptyList(), null))
        assertEquals(OutsideSections.AllSorted, vm.grid.outside)

        interactor.entries["c1"] = CollectionEntryResult.Loaded(collection(1).copy(imageCount = 0, sectionCount = 2))
        vm.onRefresh()
        interactor.answerImages(ListPageResult.Loaded(emptyList(), null))
        assertEquals(OutsideSections.Empty, vm.grid.outside)
    }

    @Test
    fun `sections that do not load are missed and the images stay`() = runMainTest {
        interactor.sections = SectionsResult.Failed(ListFailure.Unavailable)
        val vm = vm()
        interactor.answerImages(1..3)
        assertTrue(vm.grid.hasFailed)
        assertEquals(3, vm.content.tiles.size)

        interactor.sections = SectionsResult.Loaded(listOf(section(1)))
        interactor.contact.value = ServerContact(2)
        interactor.answerImages(1..3)
        assertEquals(listOf("s1"), vm.grid.cards.map { it.id })
    }

    @Test
    fun `a lost server keeps the cards and says that the images need it`() = runMainTest {
        val vm = vm()
        interactor.answerImages(ListPageResult.Failed(ListFailure.Unavailable))

        assertEquals(2, vm.grid.cards.size)
        assertEquals(OutsideSections.Failed, vm.grid.outside)
    }

    // region without a connection (MOB-LIB-13)

    private fun offline(isHidden: Boolean = false) {
        interactor.contact.value = ServerContact(1, isLost = true)
        interactor.canEdit.value = false
        interactor.entries.clear()
        interactor.sections = SectionsResult.Failed(ListFailure.Unavailable)
        interactor.keptEntries.value = listOf(collection(1).copy(sectionCount = 2, imagesOutsideSections = 3, isHidden = isHidden))
        interactor.keptSections.value = listOf(section(1, images = 14), section(2))
    }

    @Test
    fun `without a connection the kept cards are there and the images say what they need`() = runMainTest {
        offline(isHidden = true)
        val vm = vm()
        interactor.answerImages(ListPageResult.Failed(ListFailure.Unavailable))

        assertEquals(listOf("Section 1" to 14, "Section 2" to 3), vm.grid.cards.map { it.name to it.imageCount })
        assertFalse(vm.grid.hasFailed)
        assertFalse(vm.grid.canChange)
        assertEquals(OutsideSections.Failed, vm.grid.outside)
        assertEquals(3, vm.grid.imagesOutside)
        assertEquals(true, vm.uiState.value.header?.isHidden)
        assertEquals(false, vm.uiState.value.menu?.canChange)
    }

    @Test
    fun `the server's sections replace the kept ones and stay`() = runMainTest {
        offline()
        val vm = vm()
        interactor.answerImages(ListPageResult.Failed(ListFailure.Unavailable))

        interactor.sections = SectionsResult.Loaded(listOf(section(3)))
        interactor.contact.value = ServerContact(2)
        interactor.answerImages(1..3)
        assertEquals(listOf("s3"), vm.grid.cards.map { it.id })
        interactor.keptSections.value = listOf(section(1))
        assertEquals(listOf("s3"), vm.grid.cards.map { it.id })
    }

    @Test
    fun `a kept section names its page and one that is gone has no card`() = runMainTest {
        offline()
        interactor.changes.value = ChangedContent(gone = setOf("s2"))
        val page = sectionVm()
        interactor.answerImages(ListPageResult.Failed(ListFailure.Unavailable))
        assertEquals(SectionHeader("s1", "Section 1", 14), page.uiState.value.section)
        assertEquals(CollectionBody.Failure(), page.body)

        val vm = vm()
        interactor.answerImages(ListPageResult.Failed(ListFailure.Unavailable))
        assertEquals(listOf("s1"), vm.grid.cards.map { it.id })
    }

    @Test
    fun `a collection that was kept without sections waits for the server's answer`() = runMainTest {
        offline()
        interactor.keptSections.value = emptyList()
        val vm = vm()
        interactor.answerImages(ListPageResult.Failed(ListFailure.Unavailable))
        assertTrue(vm.grid.hasFailed, "the list says there are two by now")

        interactor.keptEntries.value = listOf(collection(1))
        assertEquals(CollectionBody.Failure(), vm().also { interactor.answerImages(ListPageResult.Failed(ListFailure.Unavailable)) }.body)
    }

    // endregion

    @Test
    fun `all sections stay open after Android closed the app`() = runMainTest {
        vm().onSectionsToggled()

        val vm = vm()
        interactor.answerImages(1..3)
        assertTrue(vm.grid.isOpen)
    }

    @Test
    fun `a card leaves at once when its section is gone`() = runMainTest {
        val vm = vm()
        interactor.answerImages(1..3)

        interactor.changes.value = ChangedContent(gone = setOf("s1", "i2"))

        assertEquals(listOf(SectionCard("s2", "Section 2", 3, previewUrl = null)), vm.grid.cards)
    }

    @Test
    fun `the page of a section`() = runMainTest {
        val vm = sectionVm()
        interactor.answerImages(1..3)

        assertEquals(ImageGrid.Section("c1", "s1"), interactor.imageLoads.single().first)
        assertEquals(SectionHeader("s1", "Section 1", 14), vm.uiState.value.section)
        assertEquals("Name 1", vm.uiState.value.header?.name)
        assertNull(vm.content.sections)
        vm.onOpen()
        assertEquals("Section 1", interactor.opened?.second)
        assertEquals(ImageGrid.Section("c1", "s1"), interactor.opened?.first)
    }

    @Test
    fun `a section that is deleted while it is open says so`() = runMainTest {
        val vm = sectionVm()
        interactor.answerImages(1..3)

        interactor.changes.value = ChangedContent(gone = setOf("s1"))
        assertEquals(CollectionBody.SectionGone, vm.body)
        interactor.changes.value = ChangedContent(gone = setOf("s1", "c1"))
        assertEquals(CollectionBody.Gone, vm.body)
    }

    @Test
    fun `an empty section says how to fill it`() = runMainTest {
        val vm = sectionVm()
        interactor.answerImages(ListPageResult.Loaded(emptyList(), null))

        assertEquals(CollectionBody.Empty(), vm.body)
    }

    // region CORE-SEC-6

    @Test
    fun `selected images move to a section of the same collection`() = runMainTest {
        val vm = sectionVm()
        interactor.answerImages(1..3)
        assertTrue(vm.uiState.value.canMoveToSection)
        vm.selection.onToggled("i1")
        vm.selection.onToggled("i2")
        vm.onMoveSelectedToSection()
        assertEquals("s1", vm.sectionChooser.value?.now)
        assertEquals(2, vm.sectionChooser.value?.images)

        vm.sectionChooserIntents.onSectionPicked("s2")
        vm.sectionChooserIntents.onSectionChosen()
        val asked = interactor.moves.single()
        assertEquals(listOf("i1", "i2"), asked.ids)
        assertEquals(NamedCollection("c1", "Name 1"), asked.collection)
        assertEquals("s2" to "s1", asked.to?.id to asked.from)
        assertEquals(SelectionWork.Move, vm.selection.state.value.progress?.work)

        asked.answer.complete(setOf("i1", "i2"))
        assertFalse(vm.selection.state.value.isActive)
    }

    @Test
    fun `images move only where there are sections`() = runMainTest {
        interactor.sections = SectionsResult.Loaded(emptyList())
        val vm = vm()
        interactor.answerImages(1..3)
        assertFalse(vm.uiState.value.canMoveToSection)
        vm.onOpen()
        assertFalse(interactor.openedWithSections)
    }

    // endregion
}
