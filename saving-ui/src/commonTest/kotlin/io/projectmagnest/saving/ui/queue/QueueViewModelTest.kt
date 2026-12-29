package io.projectmagnest.saving.ui.queue

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.io.files.Path
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.saving.domain.choices.SaveRules
import io.projectmagnest.saving.domain.queue.QueueContent
import io.projectmagnest.saving.domain.queue.QueueInteractor
import io.projectmagnest.saving.ui.sheet.ImageProblem
import io.projectmagnest.uploadqueue.QueuedUpload
import io.projectmagnest.uploadqueue.UploadProblem
import io.projectmagnest.uploadqueue.UploadState
import io.projectmagnest.uploadqueue.UploadTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val MB = 1024L * 1024

/** MOB-IMG-10 and 12. */
class QueueViewModelTest {

    private val interactor = object : QueueInteractor {
        override val content = MutableStateFlow(QueueContent(emptyList(), SaveRules(35 * MB, 100_000_000, 1024, 95, true)))
        val calls = mutableListOf<String>()
        override fun onShown(isShown: Boolean) {
            calls += "shown $isShown"
        }
        override fun retryNow() {
            calls += "retry now"
        }
        override suspend fun retry(id: String) {
            calls += "retry $id"
        }
        override suspend fun saveAnyway(id: String) {
            calls += "save $id"
        }
        override suspend fun delete(id: String) {
            calls += "delete $id"
        }
    }

    private fun show(vararg states: UploadState, bytes: Long = 5, missing: String? = null): QueueUxState {
        val uploads = states.mapIndexed { index, state ->
            val image = LocalImage(ImageFormat.PNG, bytes, 4, 3, isAnimated = false)
            QueuedUpload(
                "$index",
                UploadTarget("m", "Mountains"),
                image,
                null,
                Path("/q/$index"),
                Instant.fromEpochSeconds(0),
                state,
                missing,
                screenshot = Screenshot("Instagram"),
            )
        }
        interactor.content.value = interactor.content.value.copy(uploads = uploads)
        return QueueViewModel(interactor).uiState.value
    }

    @Test
    fun `every state is told with picture and collection`() = runMainTest {
        val state = show(
            UploadState.Uploading(60),
            UploadState.Waiting,
            UploadState.WaitingForServer,
            UploadState.WaitingForWifi,
            UploadState.WaitingForSignIn,
            UploadState.AlreadySaved("item"),
            UploadState.AlreadySaved("item", "hidden"),
        )

        assertEquals(
            listOf(
                QueueRowState.Uploading(60),
                QueueRowState.Waiting,
                QueueRowState.WaitingForServer,
                QueueRowState.WaitingForWifi,
                QueueRowState.WaitingForSignIn,
                QueueRowState.AlreadySaved("item"),
                QueueRowState.AlreadySaved("item", "hidden"),
            ),
            state.open.map { it.state },
        )
        assertEquals(QueueRow("0", "/q/0", "Mountains", QueueRowState.Uploading(60), Screenshot("Instagram")), state.open.first())
        assertTrue(state.waitsForServer)
    }

    @Test
    fun `what moves is above what needs the user`() = runMainTest {
        val state = show(UploadState.AlreadySaved("i"), UploadState.WaitingForWifi, UploadState.Uploading(1), UploadState.Waiting)

        assertEquals(listOf("2", "1", "3", "0"), state.open.map { it.id })
    }

    @Test
    fun `finished uploads are apart and the newest is first`() = runMainTest {
        val (early, late) = listOf(1L, 2L).map { UploadState.Finished(Instant.fromEpochSeconds(it), "item") }
        val state = show(early, UploadState.Waiting, late, missing = "Night skies")

        assertEquals(listOf("1"), state.open.map { it.id })
        assertEquals(listOf("2", "0"), state.finished.map { it.id })
        assertEquals(QueueRowState.Finished(late.at, "item", "Night skies"), state.finished.first().state)
        assertFalse(state.waitsForServer)
    }

    @Test
    fun `a section is named and one that was deleted is worth a look`() = runMainTest {
        val image = LocalImage(ImageFormat.PNG, 5, 4, 3, isAnimated = false)
        val at = Instant.fromEpochSeconds(1)
        val waiting = QueuedUpload("0", UploadTarget("m", "Mountains", "p", "Peaks"), image, null, null, at, UploadState.Waiting)
        val finished =
            QueuedUpload("1", UploadTarget("m", "Mountains"), image, null, null, at, UploadState.Finished(at, "i"), missingSection = "Snow")
        interactor.content.value = interactor.content.value.copy(uploads = listOf(waiting, finished))
        val state = QueueViewModel(interactor).uiState.value

        assertEquals("Mountains" to "Peaks", state.open.single().let { it.collection to it.section })
        val row = state.finished.single().state as QueueRowState.Finished
        assertEquals("Snow", row.missingSection)
        assertTrue(row.isElsewhere)
        assertFalse(row.copy(missingSection = null).isElsewhere)
    }

    @Test
    fun `a refusal has the numbers when they are known`() = runMainTest {
        val limit = ImageProblem.FileTooLarge("74 MB", "35 MB")
        assertEquals(
            QueueRowState.Failed(UploadProblem.TOO_LARGE, limit),
            show(UploadState.Failed(UploadProblem.TOO_LARGE), bytes = 74 * MB).open.single().state,
        )
        assertEquals(
            QueueRowState.Failed(UploadProblem.DISK_FULL, null),
            show(UploadState.Failed(UploadProblem.DISK_FULL)).open.single().state,
        )
    }

    @Test
    fun `the buttons reach the queue`() = runMainTest {
        val vm = QueueViewModel(interactor)
        vm.onShown(true)
        vm.onRetryNow()
        vm.onRetry("a")
        vm.onSaveAnyway("b")
        vm.onDelete("c")

        assertEquals(listOf("shown true", "retry now", "retry a", "save b", "delete c"), interactor.calls)
    }
}
