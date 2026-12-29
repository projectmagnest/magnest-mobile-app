package io.projectmagnest.item.ui.screen

import io.projectmagnest.content.ChangedContent
import kotlinx.io.files.Path
import io.projectmagnest.item.domain.export.SharedImage
import io.projectmagnest.item.domain.export.SaveFormat
import io.projectmagnest.item.domain.export.ExportImage
import kotlin.test.assertNotNull
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.ScreenshotOf
import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.GridPlace
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.OpenedGrid
import io.projectmagnest.content.ServerContact
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.item.ui.api.ItemRoutes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-LIB-7: one image full screen, and swiping through the grid it was opened from. */
class ItemViewModelTest {

    private val interactor = FakeItemInteractor()

    private fun ids(range: IntRange) = range.map { "i$it" }

    private fun state(id: String, inGrid: String? = ItemRoutes.IN_LIBRARY, collection: String? = null) =
        SavedStateHandle(mapOf(ItemRoutes.ARG_ID to id, ItemRoutes.ARG_IN to inGrid, ItemRoutes.ARG_COLLECTION to collection))

    private fun open(shown: List<String>, grid: ImageGrid = ImageGrid.Library) {
        interactor.opened = OpenedGrid(grid, shown.map(::image))
    }

    private val ItemViewModel.shown get() = uiState.value.pages.map { it.id }
    private val ItemViewModel.place get() = uiState.value.place

    @Test
    fun `it opens on the image with the others of the grid around it`() = runMainTest {
        open(ids(1..20))
        val vm = ItemViewModel(state("i12"), interactor)

        assertEquals(ids(1..20), vm.shown)
        assertEquals(11, vm.uiState.value.currentIndex)
        assertEquals(GridPlace(12, 48), vm.place)
        assertEquals(ItemOrigin.Library, vm.uiState.value.origin)
        assertEquals(ItemPage("i12", "http://home/i12/small", "http://home/i12/medium", "Title i12", 400, 300), vm.uiState.value.pages[11])
    }

    @Test
    fun `swiping goes on past what the grid had loaded`() = runMainTest {
        open(ids(1..20))
        val vm = ItemViewModel(state("i19"), interactor)
        assertEquals(ids(1..22), vm.shown)

        (20..48).forEach { vm.onShown("i$it") }

        assertEquals(ids(1..48), vm.shown)
        assertEquals(GridPlace(48, 48), vm.place)
    }

    @Test
    fun `a new image at the start does not move the one on screen`() = runMainTest {
        interactor.onServer = listOf("new") + ids(1..48)
        open(ids(1..20))
        val vm = ItemViewModel(state("i1"), interactor)

        assertEquals(listOf("new") + ids(1..20), vm.shown)
        assertEquals("i1", vm.uiState.value.currentId)
        assertEquals(GridPlace(2, 49), vm.place)
    }

    @Test
    fun `an image that moved is not shown twice`() = runMainTest {
        interactor.onServer = ids(1..8)
        open(listOf("i6") + ids(1..5))
        val vm = ItemViewModel(state("i4"), interactor)

        assertEquals(listOf("i6") + ids(1..5), vm.shown)
    }

    @Test
    fun `a deleted image says so and leaves when the user moves on`() = runMainTest {
        open(ids(1..20))
        val vm = ItemViewModel(state("i5"), interactor)
        interactor.onServer = interactor.onServer - "i5"
        vm.onRetry()
        assertTrue(vm.uiState.value.pages.single { it.id == "i5" }.isGone)

        vm.onShown("i6")

        assertEquals(ids(1..20) - "i5", vm.shown)
        assertEquals("i6", vm.uiState.value.currentId)
        assertEquals(GridPlace(5, 47), vm.place)
    }

    @Test
    fun `a neighbour that was deleted leaves before the user gets there`() = runMainTest {
        interactor.onServer = interactor.onServer - "i6"
        open(ids(1..20))

        assertEquals(ids(1..20) - "i6", ItemViewModel(state("i5"), interactor).shown)
    }

    @Test
    fun `swiping goes on when the last known image was deleted or taken out of the grid`() = runMainTest {
        interactor.onServer = interactor.onServer - "i20" - "i19"
        interactor.elsewhere = setOf("i19")
        open(ids(1..20))
        val vm = ItemViewModel(state("i18"), interactor)

        assertEquals(ids(1..19) + ids(21..22), vm.shown)
    }

    @Test
    fun `after Android closed the app it starts from the image and finds its neighbours`() = runMainTest {
        open(ids(1..20))
        val saved = state("i12")
        ItemViewModel(saved, interactor).onShown("i13")

        val vm = ItemViewModel(saved, interactor)

        assertEquals(ids(10..16), vm.shown)
        assertEquals("i13", vm.uiState.value.currentId)
        assertEquals(GridPlace(13, 48), vm.place)
    }

    /** MOB-IMG-12. */
    @Test
    fun `an image from the upload queue is on its own`() = runMainTest {
        val vm = ItemViewModel(state("i12", inGrid = null), interactor)

        assertEquals(listOf("i12"), vm.shown)
        assertEquals(ItemOrigin.Nowhere, vm.uiState.value.origin)
        assertNull(vm.place)
        assertEquals(listOf<Pair<String, ImageGrid?>>("i12" to null), interactor.asked)
    }

    @Test
    fun `the name of the collection comes from the grid or from the server`() = runMainTest {
        val collection = ImageGrid.Collection("c")
        interactor.opened = OpenedGrid(collection, listOf(image("i1")), name = "Hills")
        val fromGrid = ItemViewModel(state("i1", ItemRoutes.IN_COLLECTION, "c"), interactor)
        assertEquals(ItemOrigin.Collection("Hills"), fromGrid.uiState.value.origin)

        val fromServer = ItemViewModel(state("i1", ItemRoutes.IN_COLLECTION, "c"), interactor)
        assertEquals(ItemOrigin.Collection("Mountains"), fromServer.uiState.value.origin)
        assertTrue(interactor.asked.all { it.second == collection })
    }

    /** MOB-LIB-14: swiping stays inside the section, or among the images in none. */
    @Test
    fun `an image from a section knows its section and its collection`() = runMainTest {
        val section = ImageGrid.Section("c", "s")
        interactor.opened = OpenedGrid(section, listOf(image("i1")), name = "Peaks")
        val place = state("i1", ItemRoutes.IN_SECTION, "c").also { it[ItemRoutes.ARG_SECTION] = "s" }
        assertEquals(ItemOrigin.Section("Mountains", "Peaks"), ItemViewModel(place, interactor).uiState.value.origin)
        assertTrue(interactor.asked.isNotEmpty() && interactor.asked.all { it.second == section })

        interactor.asked.clear()
        val outside = ItemViewModel(state("i1", ItemRoutes.IN_OUTSIDE_SECTIONS, "c"), interactor)
        assertEquals(ItemOrigin.Collection("Mountains"), outside.uiState.value.origin)
        assertTrue(interactor.asked.all { it.second == ImageGrid.OutsideSections("c") })
    }

    @Test
    fun `without a server the images of the grid stay and it goes on by itself later`() = runMainTest {
        interactor.failure = ListFailure.Unavailable
        open(ids(1..20))
        val vm = ItemViewModel(state("i19"), interactor)
        vm.onShown("i20")
        assertEquals(ids(1..20), vm.shown)
        assertNull(vm.place)
        val tries = vm.uiState.value.contactTimes

        interactor.failure = null
        interactor.contact.value = ServerContact(times = 2)

        assertEquals(ids(1..23), vm.shown)
        assertEquals(GridPlace(20, 48), vm.place)
        assertTrue(vm.uiState.value.contactTimes > tries)
    }

    @Test
    fun `a phone without the permission is told so and stays signed in`() = runMainTest {
        interactor.failure = ListFailure.NotAllowed
        val vm = ItemViewModel(state("i1"), interactor)
        assertEquals(ItemHint.NotAllowed, vm.uiState.value.hint)

        interactor.failure = null
        vm.onRetry()

        assertNull(vm.uiState.value.hint)
        assertEquals(1, interactor.searches)
    }

    @Test
    fun `a tap hides the bars and shows them again and a swipe keeps them as they are`() = runMainTest {
        open(ids(1..3))
        val vm = ItemViewModel(state("i1"), interactor)
        vm.onImageTapped()
        vm.onShown("i2")
        assertFalse(vm.uiState.value.areBarsShown)

        vm.onImageTapped()
        assertTrue(vm.uiState.value.areBarsShown)
    }

    private val ItemViewModel.file get() = uiState.value.pages[uiState.value.currentIndex].file

    @Test
    fun `the file is loaded only when the user zooms in and only for that image`() = runMainTest {
        open(ids(1..5))
        val vm = ItemViewModel(state("i2"), interactor)
        assertNull(vm.file)
        assertEquals(emptyList(), interactor.filesAsked)

        vm.onDetailWanted("i2")
        assertEquals(ItemFile.Ready("/stored/i2", isAnimated = false), vm.file)
        assertEquals(listOf("i2"), vm.uiState.value.pages.filter { it.file != null }.map { it.id })

        vm.onShown("i3")
        assertNull(vm.file)
        // The pager may still report the page it is leaving.
        vm.onDetailWanted("i2")
        assertNull(vm.file)
    }

    @Test
    fun `a moving image loads its file by itself`() = runMainTest {
        val moving = image("i2").copy(animatedFormat = "GIF")
        interactor.images = mapOf("i2" to moving)
        open(ids(1..5))
        val vm = ItemViewModel(state("i1"), interactor)
        assertNull(vm.file)

        vm.onShown("i2")

        assertEquals(ItemFile.Ready("/stored/i2", isAnimated = true), vm.file)
    }

    @Test
    fun `a file that could not be loaded comes when the server is back`() = runMainTest {
        interactor.failure = ListFailure.Unavailable
        open(ids(1..5))
        val vm = ItemViewModel(state("i2"), interactor)
        vm.onDetailWanted("i2")
        assertEquals(ItemFile.Failed, vm.file)

        interactor.failure = null
        interactor.contact.value = ServerContact(times = 2)

        assertEquals(ItemFile.Ready("/stored/i2", isAnimated = false), vm.file)
    }

    /** MOB-LIB-8. */
    @Test
    fun `the details show what the server knows about the image`() = runMainTest {
        open(ids(1..5))
        interactor.change = {
            it.copy(
                file = StoredFile("webp", 421_888),
                isCompressed = true,
                description = "From the hut",
                screenshot = ScreenshotOf("Instagram"),
            )
        }
        val vm = ItemViewModel(state("i2"), interactor)

        val about = assertNotNull(vm.uiState.value.about)
        assertEquals("Title i2", about.title)
        assertEquals("From the hut", about.description)
        assertEquals(listOf("Mountains"), about.collections)
        assertEquals("WebP", about.format)
        assertEquals(true, about.isCompressed)
        assertEquals(421_888, about.bytes)
        assertEquals(ScreenshotOf("Instagram"), about.screenshot)
        assertNull(vm.uiState.value.hint)
    }

    @Test
    fun `without a server the details show what the grid knew and fill up when it is back`() = runMainTest {
        interactor.failure = ListFailure.Unavailable
        open(ids(1..5))
        val vm = ItemViewModel(state("i2"), interactor)
        assertEquals("Title i2", vm.uiState.value.about?.title)
        assertNull(vm.uiState.value.about?.collections)
        assertEquals(ItemHint.NoConnection, vm.uiState.value.hint)

        interactor.failure = null
        interactor.contact.value = ServerContact(times = 2)

        assertEquals(listOf("Mountains"), vm.uiState.value.about?.collections)
        assertNull(vm.uiState.value.hint)
    }

    @Test
    fun `open details survive the end of the process and close with a deleted image`() = runMainTest {
        open(ids(1..5))
        val saved = state("i2")
        ItemViewModel(saved, interactor).onDetailsOpened()
        val vm = ItemViewModel(saved, interactor)
        assertEquals(true, vm.uiState.value.areDetailsOpen)

        interactor.changes.value = ChangedContent(gone = setOf("i2"))
        assertEquals(false, vm.uiState.value.areDetailsOpen)
        assertNull(vm.uiState.value.about)
    }

    @Test
    fun `only web addresses are links`() {
        assertEquals(true, isWebAddress("https://example.org/a"))
        assertEquals(false, isWebAddress("intent://scan"))
        assertEquals(false, isWebAddress("file:///data"))
    }

    /** MOB-LIB-10. */
    @Test
    fun `sharing prepares the file and opens the menu once`() = runMainTest {
        open(ids(1..5))
        val vm = ItemViewModel(state("i2"), interactor)
        vm.onShare()
        vm.onShare()
        assertEquals(true, vm.uiState.value.isPreparingShare)
        assertEquals(listOf(ExportImage("i2", "Title i2", StoredFile("jpeg", 9)) to null), interactor.exported.toList())

        val file = SharedImage(Path("/copy/Title i2.jpg"), "image/jpeg")
        interactor.sharing.complete(file)
        assertEquals(file, vm.uiState.value.toShare)
        assertEquals(false, vm.uiState.value.isPreparingShare)

        vm.onShareOpened()
        assertNull(vm.uiState.value.toShare)
    }

    @Test
    fun `swiping on gives up sharing`() = runMainTest {
        open(ids(1..5))
        val vm = ItemViewModel(state("i2"), interactor)
        vm.onShare()
        vm.onShown("i3")
        interactor.sharing.complete(SharedImage(Path("/copy/a.jpg"), "image/jpeg"))

        assertNull(vm.uiState.value.toShare)
        assertEquals(false, vm.uiState.value.isPreparingShare)
    }

    @Test
    fun `the format an image has is not offered twice and a moving one stays as it is`() = runMainTest {
        interactor.images = mapOf("i3" to image("i3").copy(animatedFormat = "GIF"))
        open(ids(1..5))
        val vm = ItemViewModel(state("i2"), interactor)
        vm.onSaveOpened()
        assertEquals(ItemSaveChoice("Title i2", listOf(SaveFormat.STORED, SaveFormat.PNG), SaveFormat.STORED), vm.uiState.value.saveChoice)

        vm.onShown("i3")
        assertNull(vm.uiState.value.saveChoice)
        vm.onSaveOpened()
        assertEquals(listOf(SaveFormat.STORED), vm.uiState.value.saveChoice?.formats)
    }

    @Test
    fun `saving uses the chosen format and closes the question`() = runMainTest {
        open(ids(1..5))
        val vm = ItemViewModel(state("i2"), interactor)
        vm.onDetailsOpened()
        vm.onSaveOpened()
        assertEquals(false, vm.uiState.value.areDetailsOpen)
        vm.onSaveFormatChosen(SaveFormat.PNG)
        vm.onSaveConfirmed()

        assertEquals(listOf(SaveFormat.PNG), interactor.exported.map { it.second })
        assertNull(vm.uiState.value.saveChoice)
    }
}
