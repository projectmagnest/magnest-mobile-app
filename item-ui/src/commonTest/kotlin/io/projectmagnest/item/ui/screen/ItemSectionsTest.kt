package io.projectmagnest.item.ui.screen

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.EditNotice
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.OpenedGrid
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.ShownNotice
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.item.ui.api.ItemRoutes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CORE-SEC-5 in the item view. */
class ItemSectionsTest {

    private val grid = ImageGrid.Section("c", "p")
    private val peaks = NamedSection("p", "Peaks")
    private val interactor = FakeItemInteractor().apply {
        opened = OpenedGrid(grid, onServer.map(::image), name = "Peaks", hasSections = true)
        change = { it.copy(sections = mapOf("c" to peaks)) }
    }
    private val savedState = SavedStateHandle(ROUTE)

    private fun vm() = ItemViewModel(savedState, interactor)
    private val ItemViewModel.ux get() = uiState.value
    private val ItemViewModel.chip get() = assertNotNull(ux.collections).chips.single()

    @Test
    fun `the image moves and stays on screen`() = runMainTest {
        val vm = vm()
        assertTrue(vm.ux.canMoveToSection)
        vm.onMoveToSection()
        assertEquals("p", vm.sectionChooser.value?.now)
        vm.sectionChooserIntents.onSectionPicked("l")
        vm.sectionChooserIntents.onSectionChosen()

        val asked = interactor.moves.single()
        assertEquals(listOf("i1"), asked.ids)
        assertEquals(NamedCollection("c", "Mountains"), asked.collection)
        assertEquals("p", asked.from)
        asked.answer.complete(setOf("i1"))

        assertEquals("i1", vm.ux.currentId)
        assertFalse(vm.ux.isClosed)
        vm.onDetailsOpened()
        assertEquals("Lakes", vm.chip.section)
        assertEquals(listOf("Mountains › Lakes"), vm.ux.about?.collections)
    }

    @Test
    fun `a move that failed changes nothing on screen`() = runMainTest {
        val vm = vm()
        vm.onMoveToSection()
        vm.sectionChooserIntents.onSectionPicked(null)
        vm.sectionChooserIntents.onSectionChosen()
        interactor.moves.single().answer.complete(emptySet())
        vm.onDetailsOpened()
        assertEquals("Peaks", vm.chip.section)
    }

    @Test
    fun `after Undo the server says where the image is`() = runMainTest {
        val vm = vm()
        val before = interactor.asked.size
        interactor.editNotice.value = ShownNotice(1, EditNotice.ImagesMovedBack(listOf("i1")))
        assertTrue(interactor.asked.size > before)
        assertEquals("i1", vm.ux.currentId)
    }

    @Test
    fun `a collection in the details opens the same sheet`() = runMainTest {
        val vm = vm()
        vm.onDetailsOpened()
        vm.onSectionsOpened("c")
        assertFalse(vm.ux.areDetailsOpen)
        assertEquals(NamedCollection("c", "Mountains"), vm.sectionChooser.value?.collection)
    }

    @Test
    fun `the menu has it only for a collection with sections`() = runMainTest {
        interactor.opened = OpenedGrid(grid, interactor.onServer.map(::image), hasSections = false)
        assertFalse(vm().ux.canMoveToSection)
    }

    @Test
    fun `an older server knows no sections`() = runMainTest {
        interactor.knowsSections.value = false
        val vm = vm()
        assertFalse(vm.ux.canMoveToSection)
        vm.onMoveToSection()
        assertNull(vm.sectionChooser.value)
    }

    @Test
    fun `the next image closes the sheet and Android closing the app does not`() = runMainTest {
        val vm = vm()
        vm.onMoveToSection()
        interactor.sections = SectionsResult.Loaded(emptyList())
        val restored = vm()
        assertNotNull(restored.sectionChooser.value)
        assertTrue(restored.ux.canMoveToSection)

        vm.onShown("i2")
        assertNull(vm.sectionChooser.value)
    }

    private companion object {
        val ROUTE = mapOf(
            ItemRoutes.ARG_ID to "i1",
            ItemRoutes.ARG_IN to ItemRoutes.IN_SECTION,
            ItemRoutes.ARG_COLLECTION to "c",
            ItemRoutes.ARG_SECTION to "p",
        )
    }
}
