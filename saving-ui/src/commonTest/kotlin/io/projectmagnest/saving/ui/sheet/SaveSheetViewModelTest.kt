package io.projectmagnest.saving.ui.sheet

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.io.files.Path
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.saving.domain.SavingInteractor
import io.projectmagnest.saving.domain.draft.DraftImage
import io.projectmagnest.saving.domain.draft.DraftResult
import io.projectmagnest.saving.domain.draft.Refusal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Copies come when the test hands them out. */
private class FakeSavingInteractor(private val connected: Boolean = true) : SavingInteractor {
    val copies = mutableMapOf<String, CompletableDeferred<DraftResult>>()
    val copied = mutableListOf<String>()
    val discarded = mutableListOf<String>()
    private var drafts = 0

    override suspend fun isConnected() = connected
    override fun newDraft() = "draft${++drafts}"
    override suspend fun copy(draft: String, index: Int, address: String): DraftResult {
        copied += "$draft/$index:$address"
        return copies.getOrPut(address, ::CompletableDeferred).await()
    }
    override fun discard(draft: String) {
        discarded += draft
    }
    fun answer(address: String, result: DraftResult) = copies.getOrPut(address, ::CompletableDeferred).complete(result)
}

private val Ready =
    DraftResult.Ready(DraftImage(Path("/d/0"), "a.jpg", LocalImage(ImageFormat.JPEG, 3_250_586, 3024, 4032, isAnimated = false)))

/** MOB-IMG-1 and 9: what the sheet does with shared images before anything is saved. */
class SaveSheetViewModelTest {

    private val savedState = SavedStateHandle()

    private fun vm(interactor: SavingInteractor) = SaveSheetViewModel(savedState, interactor)

    private val SaveSheetViewModel.sheet get() = assertIs<SaveSheetUxState.Images>(uiState.value)

    @Test
    fun `an image is copied at once and then described`() = runMainTest {
        val interactor = FakeSavingInteractor()
        val vm = vm(interactor)
        vm.onImagesShared(listOf("a"))
        assertEquals(listOf<SheetImage>(SheetImage.Preparing), vm.sheet.images)

        interactor.answer("a", Ready)

        assertEquals(listOf<SheetImage>(SheetImage.Ready("/d/0", 3024, 4032, "3.1 MB")), vm.sheet.images)
    }

    @Test
    fun `without a server nothing is copied and the sheet offers to connect`() = runMainTest {
        val interactor = FakeSavingInteractor(connected = false)
        val vm = vm(interactor)
        vm.onImagesShared(listOf("a"))

        assertEquals(SaveSheetUxState.NotConnected, vm.uiState.value)
        assertEquals(emptyList(), interactor.copied)
    }

    @Test
    fun `a refused image does not stop the others`() = runMainTest {
        val interactor = FakeSavingInteractor()
        interactor.answer("a", DraftResult.Refused(Refusal.NOT_SUPPORTED))
        interactor.answer("b", Ready)
        val vm = vm(interactor)
        vm.onImagesShared(listOf("a", "b"))

        assertEquals(1, vm.sheet.refused.size)
        assertIs<SheetImage.Ready>(vm.sheet.images[1])
        assertFalse(vm.sheet.isNothingToSave)
    }

    @Test
    fun `when all are refused only closing is left`() = runMainTest {
        val interactor = FakeSavingInteractor()
        interactor.answer("a", DraftResult.Refused(Refusal.UNREADABLE))
        val vm = vm(interactor)
        vm.onImagesShared(listOf("a"))

        assertTrue(vm.sheet.isNothingToSave)
        assertTrue(SaveSheetUxState.Images(emptyList()).isNothingToSave, "an app that shares nothing")
    }

    @Test
    fun `a rotation does not copy again`() = runMainTest {
        val interactor = FakeSavingInteractor()
        val vm = vm(interactor)
        vm.onImagesShared(listOf("a"))
        vm.onImagesShared(listOf("a"))

        assertEquals(listOf("draft1/0:a"), interactor.copied)
    }

    @Test
    fun `a sheet that android brings back finds its copies`() = runMainTest {
        vm(FakeSavingInteractor())
        val restored = FakeSavingInteractor().apply { newDraft() }
        vm(restored).onImagesShared(listOf("a"))

        assertEquals(listOf("draft1/0:a"), restored.copied)
    }

    @Test
    fun `however the sheet is left its copies are deleted`() = runMainTest {
        val interactor = FakeSavingInteractor()
        val store = ViewModelStore()
        store.put("sheet", vm(interactor))
        assertEquals(emptyList(), interactor.discarded)

        store.clear()

        assertEquals(listOf("draft1"), interactor.discarded)
    }
}

class FileSizeTest {
    @Test
    fun `sizes are short and use the server's megabyte`() {
        assertEquals("1 KB", fileSize(3))
        assertEquals("640 KB", fileSize(640 * 1024))
        assertEquals("3.1 MB", fileSize(3_250_586))
        assertEquals("35 MB", fileSize(35L * 1024 * 1024))
        assertEquals("74.2 MB", fileSize(77_800_000))
        assertEquals("120 MB", fileSize(125_900_000))
    }
}
