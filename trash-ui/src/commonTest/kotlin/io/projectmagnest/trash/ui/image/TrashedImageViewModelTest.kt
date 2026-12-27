package io.projectmagnest.trash.ui.image

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.TrashedImageDetails
import io.projectmagnest.content.TrashedImageResult
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.trash.ui.FakeTrashInteractor
import io.projectmagnest.trash.ui.api.TrashRoutes
import io.projectmagnest.trash.ui.trashedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** CORE-TRASH-2: looking at one image in the trash. */
class TrashedImageViewModelTest {

    private val server = FakeTrashInteractor().apply {
        image = TrashedImageResult.Loaded(TrashedImageDetails(trashedImage("a", 5), 9, listOf(NamedCollection("m", "Hills"))))
    }

    private fun vm() = TrashedImageViewModel(SavedStateHandle(mapOf(TrashRoutes.ARG_ID to "a")), server)

    @Test
    fun `it shows the image with its days and where it was`() = runMainTest {
        val body = assertIs<TrashedImageBody.Content>(vm().uiState.value.body)

        assertEquals(5, body.daysLeft)
        assertEquals(listOf("Hills"), body.collections)
        assertEquals("trash/medium/a", body.mediumUrl)
    }

    @Test
    fun `restoring closes it only when it is done`() = runMainTest {
        val vm = vm()
        vm.onRestore()
        vm.onRestore()
        assertTrue(vm.uiState.value.isBusy)
        assertFalse(vm.uiState.value.isClosed)
        assertEquals(listOf("restore a"), server.asked)

        server.changes.value = ChangedContent(outOfTrash = setOf("a"))
        assertIs<TrashedImageBody.Content>(vm.uiState.value.body)
        server.done.complete(true)
        assertTrue(vm.uiState.value.isClosed)
    }

    @Test
    fun `what failed can be done again`() = runMainTest {
        val vm = vm()
        vm.onRestore()
        server.done.complete(false)

        assertFalse(vm.uiState.value.isBusy)
        assertFalse(vm.uiState.value.isClosed)
    }

    @Test
    fun `deleting asks first`() = runMainTest {
        val vm = vm()
        vm.onDelete()
        assertTrue(vm.uiState.value.isAsking)
        vm.onDeleteDismissed()
        assertEquals(emptyList(), server.asked)

        vm.onDelete()
        vm.onDeleteConfirmed()
        assertEquals(listOf("delete a"), server.asked)
    }

    @Test
    fun `an image that was restored or deleted elsewhere says so`() = runMainTest {
        val vm = vm()
        server.image = TrashedImageResult.Failed(ListFailure.Gone)
        server.reach()

        assertEquals(TrashedImageBody.Gone, vm.uiState.value.body)
    }

    @Test
    fun `it stays without a connection and nothing can be changed`() = runMainTest {
        val vm = vm()
        server.image = TrashedImageResult.Failed(ListFailure.Unavailable)
        server.canEdit.value = false
        server.reach()
        vm.onRestore()
        vm.onDelete()

        assertIs<TrashedImageBody.Content>(vm.uiState.value.body)
        assertFalse(vm.uiState.value.isAsking)
        assertEquals(emptyList(), server.asked)
    }

    @Test
    fun `a failure can be tried again`() = runMainTest {
        val loaded = server.image
        server.image = TrashedImageResult.Failed(ListFailure.Unavailable)
        val vm = vm()
        assertEquals(TrashedImageBody.Failure(), vm.uiState.value.body)

        server.image = loaded
        vm.onRetry()
        assertIs<TrashedImageBody.Content>(vm.uiState.value.body)
    }
}
