package io.projectmagnest.item.ui.screen

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.SaveTextsResult
import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.EditNotice
import io.projectmagnest.content.GridPlace
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.OpenedGrid
import io.projectmagnest.content.ShownNotice
import io.projectmagnest.content.TextField
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.item.ui.api.ItemRoutes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** MOB-LIB-12 with CORE-ITEM-7: at once, with "Undo", and the next image. */
@OptIn(ExperimentalCoroutinesApi::class)
class ItemTrashTest {

    private val interactor = FakeItemInteractor()

    private fun vm(id: String, inGrid: String? = ItemRoutes.IN_LIBRARY): ItemViewModel {
        interactor.opened = OpenedGrid(ImageGrid.Library, interactor.onServer.map(::image))
        return ItemViewModel(SavedStateHandle(mapOf(ItemRoutes.ARG_ID to id, ItemRoutes.ARG_IN to inGrid)), interactor)
    }

    private val ItemViewModel.ux get() = uiState.value
    private val ItemViewModel.shown get() = ux.pages.map { it.id }

    @Test
    fun `the image stays until the server has confirmed it and then the next one is shown`() = runMainTest {
        interactor.onServer = listOf("i1", "i2", "i3")
        val vm = vm("i2")
        vm.onMoveToTrash()
        assertTrue(vm.ux.isMovingToTrash)
        vm.onMoveToTrash()
        assertEquals(listOf(listOf("i2") to 1), interactor.trashed.map { it.first to it.second }, "once, with its number of collections")

        interactor.trashNow("i2")
        assertEquals("i3", vm.ux.currentId)
        assertEquals(listOf("i1", "i3"), vm.shown)
        assertEquals(GridPlace(2, 2), vm.ux.place)
        assertFalse(vm.ux.isMovingToTrash)
    }

    @Test
    fun `while the answer is on its way the image does not count as deleted`() = runMainTest {
        interactor.onServer = listOf("i1", "i2")
        val vm = vm("i1")
        vm.onMoveToTrash()
        interactor.changes.value = interactor.changes.value.copy(gone = setOf("i1"))

        assertFalse(vm.ux.pages.first().isGone)
        assertTrue(vm.ux.about != null)
    }

    @Test
    fun `at the end the one before is shown and after the last one the screen closes`() = runMainTest {
        interactor.onServer = listOf("i1", "i2")
        val vm = vm("i2")
        vm.onMoveToTrash()
        interactor.trashNow("i2")
        assertEquals("i1", vm.ux.currentId)
        assertFalse(vm.ux.isClosed)

        vm.onMoveToTrash()
        interactor.trashNow("i1")
        assertTrue(vm.ux.isClosed)
    }

    @Test
    fun `undo leads back to the image`() = runMainTest {
        interactor.onServer = listOf("i1", "i2", "i3")
        val vm = vm("i2")
        vm.onMoveToTrash()
        interactor.trashNow("i2")
        interactor.undo("i2", before = "i3")

        assertEquals("i2", vm.ux.currentId)
        assertEquals(1, vm.ux.jumps)
        assertEquals(listOf("i1", "i2", "i3"), vm.shown)
        assertEquals(GridPlace(2, 3), vm.ux.place)
    }

    @Test
    fun `a refusal leaves everything as it is`() = runMainTest {
        val vm = vm("i2")
        vm.onMoveToTrash()
        interactor.trashed.single().third.complete(emptySet())

        assertEquals("i2", vm.ux.currentId)
        assertFalse(vm.ux.isMovingToTrash)
    }

    @Test
    fun `who swiped on meanwhile stays where they are`() = runMainTest {
        val vm = vm("i2")
        vm.onMoveToTrash()
        vm.onShown("i5")
        interactor.trashNow("i2")

        assertEquals("i5", vm.ux.currentId)
    }

    @Test
    fun `a notice from before the screen is not acted on`() = runMainTest {
        interactor.editNotice.value = ShownNotice(1, EditNotice.ImagesRestored(listOf("i7")))
        assertEquals("i2", vm("i2").ux.currentId)
    }

    @Test
    fun `not without a connection and not with a text that is not saved`() = runMainTest {
        interactor.canEdit.value = false
        val vm = vm("i2")
        assertFalse(vm.ux.canChange)
        vm.onMoveToTrash()

        interactor.canEdit.value = true
        vm.onTextChanged(TextField.TITLE, "Typed")
        vm.onMoveToTrash()
        assertEquals(0, interactor.trashed.size)
    }

    @Test
    fun `from the details they close first`() = runMainTest {
        interactor.onServer = listOf("i1", "i2")
        val vm = vm("i1")
        vm.onDetailsOpened()
        vm.onMoveToTrashFromDetails()

        assertFalse(vm.ux.areDetailsOpen, "the message with Undo would lie below them")
        interactor.trashNow("i1")
        assertEquals("i2", vm.ux.currentId)
    }

    @Test
    fun `a text typed before is saved first and one that cannot be saved is asked about`() = runMainTest {
        val vm = vm("i1")
        vm.onDetailsOpened()
        vm.onTextChanged(TextField.TITLE, "Hut")
        vm.onMoveToTrashFromDetails()
        assertEquals(1, interactor.saves.size)
        assertEquals(0, interactor.trashed.size)

        interactor.saves.last().third.complete(SaveTextsResult.Failed(ListFailure.Unavailable))
        assertEquals(0, interactor.trashed.size)
        assertTrue(vm.ux.leaving != null)

        vm.onTextsRetry()
        assertEquals(0, interactor.trashed.size, "only when it is asked for again")
    }

    @Test
    fun `once the typed text is saved the image goes to the trash`() = runMainTest {
        val main = PhoneMain().also { Dispatchers.setMain(it) }
        interactor.onServer = listOf("i1", "i2")
        val vm = vm("i1")
        main.runAll()
        vm.onDetailsOpened()
        vm.onTextChanged(TextField.TITLE, "Hut")
        vm.onMoveToTrashFromDetails()
        // The field loses the focus when the details close.
        vm.onTextLeft()
        main.runAll()
        assertEquals(0, interactor.trashed.size)

        val saved = ImageDetails(image("i1").copy(title = "Hut"), StoredFile("jpeg", 9))
        interactor.saves.single().third.complete(SaveTextsResult.Saved(saved))
        main.runAll()
        assertEquals(1, interactor.trashed.size)
        assertEquals(null, vm.ux.leaving)
    }

    /** Like the main thread of a phone: whatever waits for a state sees it at once, also one that lasts only for a moment. */
    private class PhoneMain : CoroutineDispatcher() {
        private val queue = ArrayDeque<Runnable>()
        private var isRunning = false

        override fun isDispatchNeeded(context: CoroutineContext) = !isRunning

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queue += block
        }

        fun runAll() {
            isRunning = true
            while (queue.isNotEmpty()) queue.removeFirst().run()
            isRunning = false
        }
    }
}
