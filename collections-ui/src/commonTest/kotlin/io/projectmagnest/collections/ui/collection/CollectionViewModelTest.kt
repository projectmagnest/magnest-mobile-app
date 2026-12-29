package io.projectmagnest.collections.ui.collection

import io.projectmagnest.content.TrashCheckResult
import io.projectmagnest.content.TrashCheck
import io.projectmagnest.content.HiddenTrash
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertFalse
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.ChangedContent
import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.collections.ui.screen.FakeCollectionsInteractor
import io.projectmagnest.collections.ui.screen.Unsorted
import io.projectmagnest.collections.ui.screen.collection
import io.projectmagnest.collections.ui.screen.image
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerContact
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.libcommon.paging.PagingConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** MOB-LIB-6: inside a collection and in Unsorted. */
class CollectionViewModelTest {

    private val interactor = FakeCollectionsInteractor()
    private val mountains = SavedStateHandle(mapOf(CollectionsRoutes.ARG_ID to "c1"))

    private fun vm(savedState: SavedStateHandle = mountains) =
        CollectionViewModel(savedState, interactor, PagingConfig(pageSize = 10, prefetchDistance = 2))

    private val CollectionViewModel.body get() = uiState.value.body
    private val CollectionViewModel.shown
        get() = assertIs<CollectionBody.Content>(body).tiles.map { it.id.drop(1).toInt() }

    @Test
    fun `name and number are there at once and the server corrects them`() = runMainTest {
        interactor.keptEntries.value = listOf(Unsorted, collection(1))
        interactor.entries["c1"] = CollectionEntryResult.Failed(ListFailure.Unavailable)
        val vm = vm()
        assertEquals(CollectionHeader("Name 1", 5, null), vm.uiState.value.header)
        assertEquals(CollectionBody.Loading, vm.body)

        interactor.answerImages(0..2)
        assertEquals(listOf(0, 1, 2), vm.shown)
        interactor.entries["c1"] = CollectionEntryResult.Loaded(collection(1).copy(name = "Hills", description = "Ridges", imageCount = 3))
        vm.onRefresh()

        assertEquals(CollectionHeader("Hills", 3, "Ridges"), vm.uiState.value.header)
        assertEquals(List(2) { ImageGrid.OutsideSections("c1") }, interactor.imageLoads.map { it.first })
    }

    @Test
    fun `Unsorted is a grid like the others`() = runMainTest {
        interactor.entries[null] = CollectionEntryResult.Loaded(Unsorted)
        val vm = vm(SavedStateHandle())
        interactor.answerImages(0..1)

        assertEquals(
            CollectionUxState(null, CollectionHeader("", 2, null), vm.body, CollectionMenu(canChange = false, kind = PageKind.Unsorted)),
            vm.uiState.value,
        )
        assertEquals(listOf<ImageGrid>(ImageGrid.Unsorted), interactor.imageLoads.map { it.first })
    }

    @Test
    fun `an empty collection says so and can be pulled down`() = runMainTest {
        val vm = vm()
        interactor.answerImages(ListPageResult.Loaded(emptyList(), null))
        assertEquals(CollectionBody.Empty(), vm.body)

        vm.onRefresh()
        assertEquals(CollectionBody.Empty(isRefreshing = true), vm.body)
    }

    @Test
    fun `a collection that is deleted while it is open says so`() = runMainTest {
        val vm = vm()
        interactor.answerImages(0..2)

        interactor.changes.value = ChangedContent(gone = setOf("c1"))

        assertEquals(CollectionBody.Gone, vm.body)
    }

    @Test
    fun `without a server it says what is missing and goes on by itself`() = runMainTest {
        interactor.keptEntries.value = listOf(collection(1))
        val vm = vm()
        interactor.contact.value = ServerContact(1, isLost = true)
        interactor.answerImages(ListPageResult.Failed(ListFailure.Unavailable))
        assertEquals(CollectionBody.Failure(), vm.body)
        assertEquals("Name 1", vm.uiState.value.header?.name)

        interactor.contact.value = ServerContact(2)
        interactor.answerImages(0..0)

        assertEquals(listOf(0), vm.shown)
    }

    @Test
    fun `a failed reload keeps the images`() = runMainTest {
        val vm = vm()
        interactor.answerImages(0..2)
        vm.onRefresh()
        interactor.answerImages(ListPageResult.Failed(ListFailure.Unavailable))

        assertEquals(listOf(0, 1, 2), vm.shown)
        assertTrue(assertIs<CollectionBody.Content>(vm.body).hasRefreshFailed)
    }

    @Test
    fun `after Android closed the app the grid waits until the old place is there`() = runMainTest {
        vm().onLastVisibleIndex(12)

        val vm = vm()
        interactor.answerImages(0..9, next = "n")
        assertEquals(CollectionBody.Loading, vm.body)
        interactor.answerImages(10..14)

        assertEquals((0..14).toList(), vm.shown)
    }

    /** MOB-LIB-7. */
    @Test
    fun `opening an image hands over what the grid shows`() = runMainTest {
        interactor.keptEntries.value = listOf(collection(1))
        val vm = vm()
        interactor.answerImages(0..3)
        interactor.changes.value = ChangedContent(gone = setOf("i2"))

        vm.onOpen()

        assertEquals(Triple(ImageGrid.OutsideSections("c1"), "Name 1", listOf(0, 1, 3).map(::image)), interactor.opened)
    }

    /** MOB-LIB-4. */
    @Test
    fun `selected images can be taken out of the open collection`() = runMainTest {
        interactor.entries["c1"] = CollectionEntryResult.Loaded(collection(1))
        val vm = vm()
        interactor.answerImages(0..2)
        vm.selection.onSelected(setOf("i0", "i2"))

        vm.selection.onTakeOut()

        assertEquals(listOf(listOf("i0", "i2") to NamedCollection("c1", "Name 1")), interactor.takenOut)
        assertFalse(vm.selection.state.value.isActive)
    }

    // region hiding (MOB-LIB-15)

    private fun hidden(isHidden: Boolean) = collection(1).copy(isHidden = isHidden)

    private fun opened(isHidden: Boolean): CollectionViewModel {
        interactor.entries["c1"] = CollectionEntryResult.Loaded(hidden(isHidden))
        return vm().also { interactor.answerImages(0..2) }
    }

    @Test
    fun `a collection is hidden at once and the page says so when it is done`() = runMainTest {
        val vm = opened(isHidden = false)
        assertEquals(false, vm.uiState.value.menu?.isHidden)

        vm.onHiddenChanged(true)
        vm.onHiddenChanged(true)
        assertEquals(listOf(Triple(NamedCollection("c1", "Name 1"), true, false)), interactor.hidings.toList(), "a second tap does nothing")
        assertEquals(false, vm.uiState.value.header?.isHidden)
        assertEquals(false, vm.uiState.value.menu?.canChange)
        interactor.hiding.complete(true)

        assertEquals(true, vm.uiState.value.header?.isHidden)
        assertEquals(true, vm.uiState.value.menu?.isHidden)
        assertEquals(listOf(0, 1, 2), vm.shown, "its images are shown here as before")
    }

    @Test
    fun `hiding that was not done changes nothing on the page`() = runMainTest {
        val vm = opened(isHidden = false)
        vm.onHiddenChanged(true)
        interactor.hiding.complete(false)

        assertEquals(false, vm.uiState.value.header?.isHidden)
        assertEquals(true, vm.uiState.value.menu?.canChange)
    }

    @Test
    fun `without a connection hiding is greyed out`() = runMainTest {
        val vm = opened(isHidden = true)
        interactor.canEdit.value = false
        assertEquals(true, vm.uiState.value.header?.isHidden)
        assertEquals(false, vm.uiState.value.menu?.canChange)

        vm.onHiddenChanged(false)
        assertEquals(emptyList(), interactor.hidings.toList())
    }

    @Test
    fun `an older server offers no hiding`() = runMainTest {
        interactor.knowsSections.value = false
        val vm = opened(isHidden = false)
        assertNull(vm.uiState.value.menu?.isHidden)
        assertNotNull(vm.uiState.value.menu)
    }

    // endregion

    // region a hidden collection and the trash (CORE-HID-6)

    private val numbers = TrashCheck(images = 23, onlyHere = 21)

    private fun CollectionViewModel.answer(result: TrashCheckResult) = interactor.trashChecks.last().complete(result)

    @Test
    fun `a hidden collection asks first and waits for the numbers`() = runMainTest {
        val vm = opened(isHidden = true)
        vm.onMoveToTrash()
        assertEquals(HiddenTrashCheck.Checking, vm.trashQuestion.value?.check)
        vm.trashIntents.onTrashConfirmed()
        assertNotNull(vm.trashQuestion.value, "nothing can be confirmed without them")

        vm.answer(TrashCheckResult.Loaded(numbers))
        assertEquals(HiddenTrashCheck.Ready(numbers), vm.trashQuestion.value?.check)
        assertEquals(false, vm.trashQuestion.value?.withImages, "off at first")
        assertEquals(emptyList(), interactor.trashed.toList())

        vm.trashIntents.onTrashConfirmed()
        vm.trashIntents.onTrashConfirmed()
        assertNull(vm.trashQuestion.value)
        assertEquals(listOf<HiddenTrash?>(HiddenTrash(numbers, withImages = false)), interactor.trashedHidden.toList())
        interactor.trashing.complete(true)
        assertTrue(vm.uiState.value.isTrashed)
    }

    @Test
    fun `the images go with it when the user ticks that`() = runMainTest {
        val vm = opened(isHidden = true)
        vm.onMoveToTrash()
        vm.answer(TrashCheckResult.Loaded(numbers))
        vm.trashIntents.onTrashWithImages(true)
        vm.trashIntents.onTrashConfirmed()
        assertEquals(listOf<HiddenTrash?>(HiddenTrash(numbers, withImages = true)), interactor.trashedHidden.toList())
    }

    @Test
    fun `without the numbers it can be tried again`() = runMainTest {
        val vm = opened(isHidden = true)
        vm.onMoveToTrash()
        vm.answer(TrashCheckResult.Failed(ListFailure.Unavailable))
        assertEquals(HiddenTrashCheck.Failed(), vm.trashQuestion.value?.check)
        vm.trashIntents.onTrashConfirmed()
        assertEquals(emptyList(), interactor.trashed.toList())

        vm.trashIntents.onTrashCheckRetry()
        assertEquals(HiddenTrashCheck.Checking, vm.trashQuestion.value?.check)
        vm.answer(TrashCheckResult.Failed(ListFailure.NotAllowed))
        assertEquals(HiddenTrashCheck.Failed(isAllowed = false), vm.trashQuestion.value?.check)
    }

    @Test
    fun `the question closes with the collection and without a connection nothing is sent`() = runMainTest {
        val vm = opened(isHidden = true)
        vm.onMoveToTrash()
        vm.answer(TrashCheckResult.Failed(ListFailure.Gone))
        assertNull(vm.trashQuestion.value)

        vm.onMoveToTrash()
        vm.answer(TrashCheckResult.Loaded(numbers))
        interactor.canEdit.value = false
        vm.trashIntents.onTrashConfirmed()
        assertEquals(emptyList(), interactor.trashed.toList())
    }

    @Test
    fun `a closed question ignores a late answer`() = runMainTest {
        val vm = opened(isHidden = true)
        vm.onMoveToTrash()
        vm.trashIntents.onTrashDismissed()
        vm.answer(TrashCheckResult.Loaded(numbers))
        assertNull(vm.trashQuestion.value)
    }

    @Test
    fun `a collection that is shown goes to the trash without a question`() = runMainTest {
        val vm = opened(isHidden = false)
        vm.onMoveToTrash()
        assertNull(vm.trashQuestion.value)
        assertEquals(listOf<HiddenTrash?>(null), interactor.trashedHidden.toList())
    }

    // endregion
}
