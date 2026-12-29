package io.projectmagnest.collections.ui.screen

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerContact
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.libcommon.paging.PagingConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** MOB-LIB-5 and 13: the list of collections, while the server answers and while it does not. */
class CollectionsViewModelTest {

    private val interactor = FakeCollectionsInteractor()

    private fun vm() = CollectionsViewModel(SavedStateHandle(), interactor, PagingConfig(pageSize = 10, prefetchDistance = 2))

    private val CollectionsViewModel.content get() = assertIs<CollectionsBody.Content>(uiState.value.body)
    private val CollectionsViewModel.ids get() = content.cards.map { it.id }

    @Test
    fun `an entry has its name and number and the previews of its newest images`() = runMainTest {
        val vm = vm()
        assertEquals(CollectionsBody.Loading, vm.uiState.value.body)

        interactor.answer(Unsorted, collection(1))

        val expected = listOf(
            CollectionCard(null, "", 2, listOf("http://home/u1", "http://home/u2")),
            CollectionCard("c1", "Name 1", 5, listOf("http://home/i1")),
        )
        assertEquals(expected, vm.content.cards)
        assertFalse(vm.content.isEmpty)
    }

    @Test
    fun `without a collection there is still Unsorted and a hint`() = runMainTest {
        val vm = vm()
        interactor.answer(CollectionEntry.Unsorted(0, emptyList()))

        assertEquals(listOf(null), vm.ids)
        assertTrue(vm.content.isEmpty)
    }

    @Test
    fun `what is kept is shown at once and gives way to the server's list`() = runMainTest {
        interactor.keptEntries.value = listOf(Unsorted, collection(1), collection(2))
        val vm = vm()
        assertEquals(listOf(null, "c1", "c2"), vm.ids)

        interactor.answer(Unsorted, collection(2))

        assertEquals(listOf(null, "c2"), vm.ids)
    }

    @Test
    fun `a failure keeps what is there and says so once`() = runMainTest {
        interactor.keptEntries.value = listOf(Unsorted, collection(1))
        val vm = vm()
        interactor.answer(ListPageResult.Failed(ListFailure.Unavailable))

        assertEquals(listOf(null, "c1"), vm.ids)
        assertTrue(vm.content.hasRefreshFailed)
        vm.onNoticeDismissed()
        assertFalse(vm.content.hasRefreshFailed)
    }

    @Test
    fun `without anything kept a failure fills the screen and recovers by itself`() = runMainTest {
        val vm = vm()
        interactor.contact.value = ServerContact(1, isLost = true)
        interactor.answer(ListPageResult.Failed(ListFailure.Unavailable))
        assertEquals(CollectionsBody.Failure(), vm.uiState.value.body)

        interactor.contact.value = ServerContact(2)
        interactor.answer(Unsorted)

        assertEquals(listOf(null), vm.ids)
    }

    @Test
    fun `a missing permission is explained and the end of a session is left to the host`() = runMainTest {
        val vm = vm()
        interactor.answer(ListPageResult.Failed(ListFailure.NotAllowed))
        assertEquals(CollectionsBody.Failure(isAllowed = false), vm.uiState.value.body)

        vm.onRetry()
        interactor.answer(ListPageResult.Failed(ListFailure.SessionExpired))
        assertEquals(CollectionsBody.Loading, vm.uiState.value.body)
    }

    @Test
    fun `scrolling loads more and pulling down starts again`() = runMainTest {
        val vm = vm()
        interactor.answer(Unsorted, collection(1), next = "c")
        vm.onLastVisibleIndex(1)
        interactor.answer(collection(2))
        assertEquals(listOf(null, "c1", "c2"), vm.ids)

        vm.onRefresh()
        assertTrue(vm.content.isRefreshing)
        interactor.answer(Unsorted, collection(2), collection(1))

        assertEquals(listOf(null, "c2", "c1"), vm.ids)
        assertEquals(listOf(null, "c", null), interactor.loads.map { it.first })
        assertEquals(1, interactor.searches)
    }

    @Test
    fun `another user sees nothing of the one before`() = runMainTest {
        val vm = vm()
        interactor.answer(Unsorted, collection(1))

        interactor.source.value = Alex.copy(owner = Alex.owner.copy(userId = "bea"))

        assertEquals(CollectionsBody.Loading, vm.uiState.value.body)
    }

    @Test
    fun `a collection that turned out to be deleted leaves the list`() = runMainTest {
        val vm = vm()
        interactor.answer(Unsorted, collection(1), collection(2))

        interactor.changes.value = ChangedContent(gone = setOf("c1"))

        assertEquals(listOf(null, "c2"), vm.ids)
    }

    /** MOB-LIB-15. */
    @Test
    fun `a hidden collection keeps its place and is marked`() = runMainTest {
        val vm = vm()
        interactor.answer(Unsorted, collection(1), collection(2).copy(isHidden = true), collection(3))

        assertEquals(listOf(null, "c1", "c2", "c3"), vm.ids)
        assertEquals(listOf(false, false, true, false), vm.content.cards.map { it.isHidden })
    }
}
