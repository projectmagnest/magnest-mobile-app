package io.projectmagnest.trash.ui.screen

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.TrashSummary
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.libcommon.paging.PagingConfig
import io.projectmagnest.trash.ui.FakeTrashInteractor
import io.projectmagnest.trash.ui.trashedCollection
import io.projectmagnest.trash.ui.trashedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-LIB-12 and CORE-TRASH-2 to 4. */
class TrashViewModelTest {

    private val server = FakeTrashInteractor().apply {
        fill(listOf(trashedImage("a", 30), trashedImage("b", 2)), listOf(trashedCollection("m", 3, newest = listOf("x", "y"))))
    }
    private val savedState = SavedStateHandle()
    private fun vm() = TrashViewModel(savedState, server, PagingConfig(pageSize = 10, prefetchDistance = 2))

    private val TrashViewModel.ux get() = uiState.value
    private val TrashViewModel.images get() = assertIs<TrashRows.Images>(assertIs<TrashBody.Content>(ux.body).rows)
    private val TrashViewModel.cards get() = assertIs<TrashRows.Collections>(assertIs<TrashBody.Content>(ux.body).rows).cards

    @Test
    fun `images show the days they have left and their previews of the trash`() = runMainTest {
        val vm = vm()

        assertEquals(mapOf("a" to 30, "b" to 2), vm.images.daysLeft)
        assertEquals(listOf<String?>("trash/small/a", "trash/small/b"), vm.images.tiles.map { it.previewUrl })
        assertEquals(TrashSummary(30, 2, 1), vm.ux.summary)
    }

    @Test
    fun `collections are on their own tab and the tab is kept`() = runMainTest {
        vm().onTab(TrashTab.Collections)

        val card = vm().cards.single()
        assertEquals(3, card.daysLeft)
        assertEquals(listOf<String?>("library/x", "library/y"), card.previewUrls)
    }

    @Test
    fun `an empty tab and an empty trash are told apart`() = runMainTest {
        server.fill(emptyList(), listOf(trashedCollection("m")))
        assertEquals(TrashBody.Empty(isAll = false), vm().ux.body)

        server.fill(emptyList())
        val vm = vm()
        assertEquals(TrashBody.Empty(isAll = true), vm.ux.body)
        assertFalse(vm.ux.canEmpty)
    }

    @Test
    fun `without the server or the permission it says so`() = runMainTest {
        server.images = ListPageResult.Failed(ListFailure.NotAllowed)
        assertEquals(TrashBody.Failure(isAllowed = false), vm().ux.body)

        server.images = ListPageResult.Failed(ListFailure.Unavailable)
        val vm = vm()
        assertEquals(TrashBody.Failure(), vm.ux.body)
        server.fill(listOf(trashedImage("a")))
        vm.onRetry()
        assertEquals(1, vm.images.tiles.size)
    }

    @Test
    fun `selected images are restored without a question`() = runMainTest {
        val vm = vm()
        vm.selection.onToggled("a")
        vm.onRestoreSelected()

        assertEquals(listOf("restore a"), server.asked)
        server.done.complete(true)
        assertFalse(vm.selection.state.value.isActive)
    }

    @Test
    fun `deleting selected images asks with their number first`() = runMainTest {
        val vm = vm()
        vm.selection.onSelected(setOf("a", "b"))
        vm.onDeleteSelected()
        assertEquals(DeleteQuestion.Images(2), vm.ux.question)

        vm.onQuestionDismissed()
        assertEquals(emptyList(), server.asked)
        assertEquals(2, vm.selection.state.value.ids.size)

        vm.onDeleteSelected()
        vm.onConfirmed()
        assertNull(vm.ux.question)
        assertEquals(listOf("delete a b"), server.asked)
    }

    /** CORE-HID-6. */
    @Test
    fun `a hidden collection says so and how many images went with it`() = runMainTest {
        server.fill(emptyList(), listOf(trashedCollection("h").copy(isHidden = true, imagesTrashedWithIt = 21), trashedCollection("m")))
        val vm = vm()
        vm.onTab(TrashTab.Collections)
        val cards = assertIs<TrashRows.Collections>(assertIs<TrashBody.Content>(vm.ux.body).rows).cards
        assertEquals(listOf(true to 21, false to 0), cards.map { it.isHidden to it.imagesTrashedWithIt })

        vm.onCollection("h")
        vm.onDeleteCollection()
        assertEquals(DeleteQuestion.Collection("Name of h", isHidden = true), vm.ux.question)
    }

    @Test
    fun `a collection is restored or after a question deleted`() = runMainTest {
        val vm = vm()
        vm.onTab(TrashTab.Collections)
        vm.onCollection("m")
        assertEquals("m", vm.ux.opened?.id)
        vm.onRestoreCollection()
        assertNull(vm.ux.opened)

        vm.onCollection("m")
        vm.onDeleteCollection()
        assertEquals(DeleteQuestion.Collection("Name of m"), vm.ux.question)
        vm.onConfirmed()

        assertEquals(listOf("restore collection m", "delete collection m"), server.asked)
        assertNull(vm.ux.opened)
    }

    @Test
    fun `emptying asks with all numbers and is not started twice`() = runMainTest {
        val vm = vm()
        vm.onEmpty()
        assertEquals(DeleteQuestion.Everything(TrashSummary(30, 2, 1)), vm.ux.question)
        vm.onConfirmed()
        assertTrue(vm.ux.isEmptying)
        assertFalse(vm.ux.canEmpty)

        vm.onEmpty()
        vm.onConfirmed()
        assertEquals(listOf("empty a b m"), server.asked)

        server.done.complete(true)
        assertFalse(vm.ux.isEmptying)
    }

    @Test
    fun `what left the trash disappears at once and is no longer selected`() = runMainTest {
        val vm = vm()
        vm.selection.onSelected(setOf("a", "b"))

        server.changes.value = ChangedContent(outOfTrash = setOf("a"))

        assertEquals(listOf("b"), vm.images.tiles.map { it.id })
        assertEquals(setOf("b"), vm.selection.state.value.ids)
    }

    @Test
    fun `without a connection the lists stay and nothing can be changed`() = runMainTest {
        val vm = vm()
        vm.selection.onToggled("a")
        vm.onDeleteSelected()
        server.canEdit.value = false

        // The question was open when the connection was lost.
        vm.onConfirmed()
        vm.onEmpty()
        vm.onRestoreSelected()
        vm.onTab(TrashTab.Collections)
        vm.onCollection("m")
        vm.onRestoreCollection()
        vm.onDeleteCollection()

        assertEquals(1, vm.cards.size)
        assertNull(vm.ux.question)
        assertEquals(emptyList(), server.asked)
    }

    @Test
    fun `the next user sees nothing of it`() = runMainTest {
        val vm = vm()
        server.source.value = null

        assertEquals(TrashBody.Loading, vm.ux.body)
        assertNull(vm.ux.summary)
    }

    @Test
    fun `lists and numbers are read again when the server is back`() = runMainTest {
        val vm = vm()
        server.fill(listOf(trashedImage("c")))
        server.reach()

        assertEquals(listOf("c"), vm.images.tiles.map { it.id })
        assertEquals(TrashSummary(30, 1, 0), vm.ux.summary)
    }

    @Test
    fun `pulling down reads both tabs and their numbers again`() = runMainTest {
        val vm = vm()
        vm.onTab(TrashTab.Collections)
        server.fill(listOf(trashedImage("c")), listOf(trashedCollection("n")))

        vm.onRefresh()

        assertEquals("n", vm.cards.single().id)
        assertEquals(TrashSummary(30, 1, 1), vm.ux.summary)
        vm.onTab(TrashTab.Images)
        assertEquals(listOf("c"), vm.images.tiles.map { it.id })
    }
}
