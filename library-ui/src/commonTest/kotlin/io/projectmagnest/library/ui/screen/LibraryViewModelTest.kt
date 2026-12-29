package io.projectmagnest.library.ui.screen

import io.projectmagnest.content.ChangedContent
import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.libcommon.paging.PagingConfig
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ContentSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** MOB-LIB-2 and 13: what the library shows while the server answers, and while it does not. */
class LibraryViewModelTest {

    private val interactor = FakeLibraryInteractor()

    private val savedState = SavedStateHandle()

    private fun vm() = LibraryViewModel(savedState, interactor, PagingConfig(pageSize = 10, prefetchDistance = 2))

    private val LibraryViewModel.content get() = assertIs<LibraryUxState.Content>(uiState.value)
    private val LibraryViewModel.shown get() = content.tiles.map { it.id.drop(1).toInt() }

    @Test
    fun `without anything kept it waits for the server`() = runMainTest {
        val vm = vm()
        assertEquals(LibraryUxState.Loading, vm.uiState.value)

        interactor.answer(0..2, next = null)

        assertEquals(listOf(0, 1, 2), vm.shown)
        assertEquals("http://home/i0", vm.content.tiles.first().previewUrl)
    }

    /** MOB-IMG-12. */
    @Test
    fun `the mark counts what waits in the upload queue`() = runMainTest {
        val vm = vm()
        assertEquals(0, vm.openUploads.value)
        interactor.openUploads.value = 3

        assertEquals(3, vm.openUploads.value)
    }

    @Test
    fun `an empty library says so and can be pulled down`() = runMainTest {
        val vm = vm()
        interactor.answer(ListPageResult.Loaded(emptyList(), null))
        assertEquals(LibraryUxState.Empty(), vm.uiState.value)

        vm.onRefresh()
        assertEquals(LibraryUxState.Empty(isRefreshing = true), vm.uiState.value)
        interactor.answer(0..0, next = null)

        assertEquals(listOf(0), vm.shown)
    }

    @Test
    fun `without anything kept a failure fills the screen and trying again recovers`() = runMainTest {
        val vm = vm()
        interactor.answer(ListPageResult.Failed(ListFailure.Unavailable))
        assertEquals(LibraryUxState.Failure(), vm.uiState.value)

        vm.onRetry()
        assertEquals(LibraryUxState.Loading, vm.uiState.value)
        interactor.answer(0..0, next = null)

        assertEquals(listOf(0), vm.shown)
    }

    @Test
    fun `what is kept is shown at once and stays when the server does not answer`() = runMainTest {
        interactor.keptImages.value = (0..4).map(::image)
        val vm = vm()
        assertEquals((0..4).toList(), vm.shown)
        assertFalse(vm.content.hasRefreshFailed)

        interactor.answer(ListPageResult.Failed(ListFailure.Unavailable))

        assertEquals((0..4).toList(), vm.shown)
        assertTrue(vm.content.hasRefreshFailed)
        vm.onNoticeDismissed()
        assertFalse(vm.content.hasRefreshFailed)
    }

    @Test
    fun `kept images follow the first page until the server's list gets there`() = runMainTest {
        interactor.keptImages.value = (1..8).map(::image)
        val vm = vm()

        // Image 0 is new, image 2 was deleted on the server.
        interactor.answer(ListPageResult.Loaded(listOf(0, 1, 3, 4).map(::image), next = "c"))
        assertEquals(listOf(0, 1, 3, 4, 5, 6, 7, 8), vm.shown)

        vm.onLastVisibleIndex(7)
        interactor.answer(ListPageResult.Loaded(listOf(5, 8).map(::image), next = null))
        assertEquals(listOf("c"), interactor.loads.drop(1).map { it.first })
        assertEquals(listOf(0, 1, 3, 4, 5, 8), vm.shown)
    }

    @Test
    fun `pulling down loads what is new and keeps the images meanwhile`() = runMainTest {
        val vm = vm()
        interactor.answer(1..3, next = null)
        assertFalse(vm.content.isRefreshing)

        vm.onRefresh()
        assertTrue(vm.content.isRefreshing)
        assertEquals(listOf(1, 2, 3), vm.shown)
        interactor.answer(0..3, next = null)

        assertFalse(vm.content.isRefreshing)
        assertEquals(listOf(0, 1, 2, 3), vm.shown)
    }

    @Test
    fun `a page that fails leaves the images and can be asked for again`() = runMainTest {
        val vm = vm()
        interactor.answer(0..9, next = "c")
        vm.onLastVisibleIndex(9)
        interactor.answer(ListPageResult.Failed(ListFailure.Unavailable))
        assertNotNull(vm.content.paging.appendFailure)
        assertFalse(vm.content.hasRefreshFailed)

        vm.onRetry()
        interactor.answer(10..11, next = null)

        assertEquals((0..11).toList(), vm.shown)
    }

    @Test
    fun `a position the server no longer knows starts the list again`() = runMainTest {
        val vm = vm()
        interactor.answer(0..9, next = "old")
        vm.onLastVisibleIndex(9)
        interactor.answer(ListPageResult.CursorExpired)

        assertEquals(listOf(null, "old", null), interactor.loads.map { it.first })
        assertEquals((0..9).toList(), vm.shown)
    }

    @Test
    fun `the end of a session is not reported by this screen`() = runMainTest {
        interactor.keptImages.value = listOf(image(0))
        val vm = vm()

        interactor.answer(ListPageResult.Failed(ListFailure.SessionExpired))

        assertFalse(vm.content.hasRefreshFailed)
    }

    @Test
    fun `another address keeps the list and another user starts a new one`() = runMainTest {
        val vm = vm()
        interactor.answer(0..2, next = null)

        interactor.source.value = Alex.copy(address = "https://away/")
        assertEquals("https://away/i0", vm.content.tiles.first().previewUrl)
        assertEquals(1, interactor.loads.size)

        interactor.source.value = ContentSource(SessionOwner("s1", "bea"), "https://away/")
        assertEquals(LibraryUxState.Loading, vm.uiState.value)
        assertEquals(2, interactor.loads.size)
        interactor.answer(7..7, next = null)
        assertEquals(listOf(7), vm.shown)
    }

    @Test
    fun `a lost server is not reported by this screen and the list is loaded again when it is back`() = runMainTest {
        interactor.keptImages.value = (1..4).map(::image)
        val vm = vm()
        interactor.lose()
        interactor.answer(ListPageResult.Failed(ListFailure.Unavailable))
        assertFalse(vm.content.hasRefreshFailed)

        interactor.reach()
        assertEquals(2, interactor.loads.size)
        assertEquals((1..4).toList(), vm.shown)
        assertFalse(vm.content.isRefreshing)
        interactor.answer(0..4, next = null)

        assertEquals((0..4).toList(), vm.shown)
        assertEquals(2, vm.content.contactTimes)
    }

    @Test
    fun `without anything kept the screen recovers by itself`() = runMainTest {
        val vm = vm()
        interactor.lose()
        interactor.answer(ListPageResult.Failed(ListFailure.Unavailable))
        assertEquals(LibraryUxState.Failure(), vm.uiState.value)

        interactor.reach()
        interactor.answer(0..0, next = null)

        assertEquals(listOf(0), vm.shown)
    }

    @Test
    fun `far down the list is loaded again as far as the user is and replaced in one go`() = runMainTest {
        val vm = vm()
        interactor.answer(0..9, next = "c")
        vm.onLastVisibleIndex(9)
        interactor.answer(10..19, next = "d")
        vm.onLastVisibleIndex(15)

        interactor.reach()
        interactor.answer(1..10, next = "c2")
        assertEquals((0..19).toList(), vm.shown)
        interactor.answer(11..20, next = "d2")

        assertEquals((1..20).toList(), vm.shown)
        assertEquals(listOf(null, "c", null, "c2"), interactor.loads.map { it.first })
    }

    @Test
    fun `asking again also looks for the server`() = runMainTest {
        val vm = vm()
        interactor.answer(ListPageResult.Failed(ListFailure.Unavailable))
        vm.onRetry()
        vm.onRefresh()

        assertEquals(2, interactor.searches)
    }

    @Test
    fun `a missing permission is explained and is no sign-out`() = runMainTest {
        val vm = vm()
        interactor.answer(ListPageResult.Failed(ListFailure.NotAllowed))

        assertEquals(LibraryUxState.Failure(isAllowed = false), vm.uiState.value)
    }

    @Test
    fun `an image that turned out to be deleted leaves the grid at once`() = runMainTest {
        val vm = vm()
        interactor.answer(0..2, next = null)

        interactor.changes.value = ChangedContent(gone = setOf("i1"))

        assertEquals(listOf(0, 2), vm.shown)
    }

    @Test
    fun `after Android closed the app the grid waits until the old place is there`() = runMainTest {
        vm().onLastVisibleIndex(14)
        interactor.keptImages.value = (0..4).map(::image)

        val vm = vm()
        interactor.answer(0..9, next = "c")
        assertEquals(LibraryUxState.Loading, vm.uiState.value)
        interactor.answer(10..19, next = "d")

        assertEquals((0..19).toList(), vm.shown)
    }

    /** MOB-LIB-7: also those that only the phone knows, so the item view swipes through what the user sees. */
    @Test
    fun `opening an image hands over what the grid shows`() = runMainTest {
        interactor.keptImages.value = (1..4).map(::image)
        interactor.changes.value = ChangedContent(gone = setOf("i2"))
        val vm = vm()

        vm.onOpen()

        assertEquals(listOf(1, 3, 4).map(::image), interactor.opened)
    }

    /** MOB-LIB-4. */
    @Test
    fun `a selection survives loading more and ends when its images are in the trash`() = runMainTest {
        val vm = vm()
        interactor.answer(0..9, next = "c")
        vm.selection.onToggled("i1")
        vm.selection.onSelected(setOf("i1", "i2"))
        vm.onLastVisibleIndex(9)
        interactor.answer(10..19, next = null)
        assertEquals(setOf("i1", "i2"), vm.selection.state.value.ids)

        vm.selection.onMoveToTrash()
        assertEquals(listOf("i1", "i2"), interactor.trashed.single().first)
        interactor.trashed.single().second.complete(setOf("i1", "i2"))
        assertFalse(vm.selection.state.value.isActive)
    }

    // region hidden collections (MOB-LIB-15)

    private fun hide() {
        interactor.isInDoubt.value = true
        interactor.changes.value = ChangedContent(times = 1, libraryTurns = 1)
        interactor.reach()
    }

    @Test
    fun `after hiding the library is loaded again and the kept images do not fill it up`() = runMainTest {
        interactor.keptImages.value = (0..8).map(::image)
        val vm = vm()
        interactor.answer(0..4, next = "c")
        assertEquals((0..8).toList(), vm.shown)

        hide()
        assertEquals((0..4).toList(), vm.shown)
        interactor.answer(ListPageResult.Loaded(listOf(0, 3).map(::image), null))

        assertEquals(listOf(0, 3), vm.shown)
    }

    @Test
    fun `when the server does not answer after hiding the library is empty and says why`() = runMainTest {
        interactor.keptImages.value = (0..8).map(::image)
        val vm = vm()
        interactor.answer(0..4, next = null)
        hide()
        interactor.answer(ListPageResult.Failed(ListFailure.Unavailable))
        assertEquals(LibraryUxState.Failure(isWaitingForHidden = true), vm.uiState.value)

        interactor.reach()
        interactor.answer(ListPageResult.Loaded(listOf(0, 3).map(::image), null))
        assertEquals(listOf(0, 3), vm.shown)
    }

    @Test
    fun `it also says why after a restart without a connection`() = runMainTest {
        interactor.keptImages.value = (0..8).map(::image)
        interactor.isInDoubt.value = true
        val vm = vm()
        interactor.answer(ListPageResult.Failed(ListFailure.Unavailable))

        assertEquals(LibraryUxState.Failure(isWaitingForHidden = true), vm.uiState.value)
    }

    // endregion
}
