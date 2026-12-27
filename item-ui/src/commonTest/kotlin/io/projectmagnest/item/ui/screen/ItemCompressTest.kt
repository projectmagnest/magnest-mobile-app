package io.projectmagnest.item.ui.screen

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.CompressionDetails
import io.projectmagnest.content.CompressionSettings
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.OpenedGrid
import io.projectmagnest.content.ServerContact
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.TextField
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.editing.CompressQuestion
import io.projectmagnest.item.ui.api.ItemRoutes
import kotlinx.coroutines.flow.update
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-LIB-11, CORE-COMP-1 to 3. */
class ItemCompressTest {

    private val interactor = FakeItemInteractor().apply {
        change = { it.copy(canCompress = true, isCompressingSuggested = true) }
    }

    private fun vm(id: String = "i1"): ItemViewModel {
        interactor.opened = OpenedGrid(ImageGrid.Library, interactor.onServer.map(::image))
        return ItemViewModel(SavedStateHandle(mapOf(ItemRoutes.ARG_ID to id, ItemRoutes.ARG_IN to ItemRoutes.IN_LIBRARY)), interactor)
    }

    private val ItemViewModel.compressing get() = uiState.value.compressing

    /** The server has a smaller file now, and every screen is told. */
    private fun compressNow(id: String) {
        interactor.change = { it.copy(file = StoredFile("webp", 4), isCompressed = true, compression = before) }
        interactor.changes.update { it.copy(compressed = it.compressed + id) }
        interactor.contact.value = ServerContact(interactor.contact.value.times + 1)
        interactor.compressed.last().second.complete(true)
    }

    private val before = CompressionDetails(CompressionSettings(1024, 95), 2400, 3240, 3_200_000)

    @Test
    fun `it asks first and then compresses once`() = runMainTest {
        val vm = vm()
        vm.onDetailsOpened()
        vm.onCompress()
        assertFalse(vm.uiState.value.areDetailsOpen, "the message would lie below them")
        assertIs<CompressQuestion.Ready>(vm.compressing.question)
        assertEquals(emptyList(), interactor.compressed)

        vm.onCompressConfirmed()
        vm.onCompressConfirmed()
        vm.onCompress()
        assertNull(vm.compressing.question)
        assertTrue(vm.compressing.isRunning)
        assertEquals(listOf("i1"), interactor.compressed.map { it.first })
    }

    @Test
    fun `afterwards the details are those of the new file and the original is not shown any more`() = runMainTest {
        val vm = vm()
        vm.onDetailWanted("i1")
        assertEquals(StoredFile("jpeg", 9), interactor.filesAsked.last().second)
        vm.onCompress()
        vm.onCompressConfirmed()
        compressNow("i1")

        assertFalse(vm.compressing.run { isRunning || canCompress || isSuggested })
        assertEquals(before, vm.uiState.value.about?.compression)
        assertEquals("WebP", vm.uiState.value.about?.format)
        assertEquals("i1" to StoredFile("webp", 4), interactor.filesAsked.last())
    }

    @Test
    fun `an image that was compressed is not offered again before its new details are there`() = runMainTest {
        val vm = vm()
        interactor.changes.update { it.copy(compressed = setOf("i1")) }

        assertFalse(vm.compressing.canCompress)
        assertNull(vm.uiState.value.pages.first().file)
    }

    @Test
    fun `what cannot be compressed or not now is not asked about`() = runMainTest {
        interactor.canEdit.value = false
        val vm = vm()
        vm.onCompress()
        assertNull(vm.compressing.question)
        assertEquals(ItemHint.NoConnection, vm.uiState.value.hint, "what is grey is explained")

        interactor.canEdit.value = true
        assertNull(vm.uiState.value.hint)
        interactor.change = { it }
        val animated = vm()
        assertFalse(animated.compressing.canCompress)
        animated.onCompress()
        assertNull(animated.compressing.question)
    }

    @Test
    fun `a connection that is lost during the question changes nothing`() = runMainTest {
        val vm = vm()
        vm.onCompress()
        interactor.canEdit.value = false
        vm.onCompressConfirmed()

        assertEquals(emptyList(), interactor.compressed)
        assertIs<CompressQuestion.Ready>(vm.compressing.question)
    }

    @Test
    fun `the question belongs to its image`() = runMainTest {
        val vm = vm()
        vm.onCompress()
        vm.onShown("i2")

        assertNull(vm.compressing.question)
    }

    @Test
    fun `keeping the original hides the suggestion but not the menu entry`() = runMainTest {
        val vm = vm()
        assertTrue(vm.compressing.isSuggested)
        vm.onKeepOriginal()
        vm.onKeepOriginal()
        assertTrue(vm.compressing.isKeeping)
        assertEquals(1, interactor.keeps.size)

        interactor.keeps.last().second.complete(EditFailure(ListFailure.Unavailable))
        assertTrue(vm.compressing.run { isSuggested && hasKeepFailed && !isKeeping })

        vm.onKeepOriginal()
        interactor.keeps.last().second.complete(null)
        assertFalse(vm.compressing.isSuggested || vm.compressing.hasKeepFailed)
        assertTrue(vm.compressing.canCompress)
    }

    @Test
    fun `a text that could not be saved is asked about before the compressing`() = runMainTest {
        val vm = vm()
        vm.onDetailsOpened()
        vm.onTextChanged(TextField.TITLE, "Hut")
        vm.onCompress()

        assertTrue(vm.uiState.value.leaving != null)
        assertNull(vm.compressing.question)
        vm.onTextsDiscarded()
        assertIs<CompressQuestion.Ready>(vm.compressing.question)
    }
}
