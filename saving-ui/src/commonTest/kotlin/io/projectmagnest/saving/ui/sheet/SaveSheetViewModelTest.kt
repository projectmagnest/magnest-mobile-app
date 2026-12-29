package io.projectmagnest.saving.ui.sheet

import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.distinctUntilChanged
import io.projectmagnest.saving.domain.choices.SaveSections
import io.projectmagnest.saving.domain.choices.SaveSection
import io.projectmagnest.libui.ui.text.fileSize
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.io.files.Path
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.saving.domain.SavingInteractor
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.editing.NewCollectionField
import io.projectmagnest.editing.NewCollectionProblem
import io.projectmagnest.saving.domain.choices.SaveChoices
import io.projectmagnest.saving.domain.choices.SaveCollection
import io.projectmagnest.saving.domain.choices.SaveRules
import io.projectmagnest.saving.domain.choices.SaveServer
import io.projectmagnest.saving.domain.draft.DraftImage
import io.projectmagnest.saving.domain.draft.DraftResult
import io.projectmagnest.saving.domain.draft.Refusal
import io.projectmagnest.saving.domain.frame.FoundFrame
import io.projectmagnest.saving.ui.SaveInto
import io.projectmagnest.saving.ui.crop.CropHandle
import io.projectmagnest.saving.ui.crop.CropKind
import io.projectmagnest.saving.ui.crop.CropPage
import io.projectmagnest.uploadqueue.SaveQuality
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MB = 1024L * 1024

private fun ready(index: Int, format: ImageFormat = ImageFormat.JPEG, bytes: Long = 3_250_586, side: Int = 3024) =
    DraftResult.Ready(DraftImage(Path("/d/$index"), "$index.jpg", LocalImage(format, bytes, side, 4032, isAnimated = false)))

private val Mountains = SaveCollection("m", "Mountains")
private val Skies = SaveCollection("s", "Night skies")
private val Rules = SaveRules(35 * MB, 100_000_000, 1024, 95, originalsAllowed = true)

/** Copies come when the test hands them out. */
private class FakeSavingInteractor(private val connected: Boolean = true) : SavingInteractor {
    data class Save(
        val draft: String,
        val files: List<String>,
        val collection: SaveCollection?,
        val quality: SaveQuality,
        val section: SaveSection? = null,
    )

    val savedCrops = mutableListOf<List<CropRect?>>()

    val copies = mutableMapOf<String, CompletableDeferred<DraftResult>>()
    val copied = mutableListOf<String>()
    val discarded = mutableListOf<String>()
    private var drafts = 0
    var asksForNotifications = false
    override suspend fun shouldAskForNotifications() = asksForNotifications
    override fun onNotificationsAnswered() = Unit

    override val choices = MutableStateFlow(SaveChoices(listOf(Skies, Mountains), Rules, lastCollectionId = "m"))
    override val server = MutableStateFlow(SaveServer.ANSWERS)
    var refreshes = 0
    var answers = true
    val created = mutableListOf<String>()
    var creation = CompletableDeferred<SaveCollectionResult>()
    val saves = mutableListOf<Save>()
    var hasRoom = true

    override suspend fun isConnected() = connected
    override fun newDraft() = "draft${++drafts}"
    override suspend fun copy(draft: String, index: Int, address: String): DraftResult {
        copied += "$draft/$index:$address"
        return copies.getOrPut(address, ::CompletableDeferred).await()
    }
    override fun discard(draft: String) {
        discarded += draft
    }
    override suspend fun refresh(): Boolean {
        refreshes++
        return answers
    }
    override suspend fun createCollection(name: String): SaveCollectionResult {
        created += name
        return creation.await()
    }

    /** By the collection; what is missing is not known yet. */
    val sections = MutableStateFlow(emptyMap<String, SaveSections>())
    override fun sections(collectionId: String) = sections.mapNotNull { it[collectionId] }.distinctUntilChanged()

    override suspend fun save(
        draft: String,
        images: List<DraftImage>,
        collection: SaveCollection?,
        section: SaveSection?,
        quality: SaveQuality,
    ): Boolean {
        savedCrops += images.map { it.crop }
        if (hasRoom) saves += Save(draft, images.map { it.file.name }, collection, quality, section)
        return hasRoom
    }
    fun answer(address: String, result: DraftResult) = copies.getOrPut(address, ::CompletableDeferred).complete(result)
}

@OptIn(ExperimentalCoroutinesApi::class)
class SaveSheetViewModelTest {

    private val savedState = SavedStateHandle()
    private val interactor = FakeSavingInteractor()
    private val closed = mutableListOf<String>()

    private fun vm(interactor: SavingInteractor = this.interactor) = SaveSheetViewModel(savedState, interactor).also {
        it.uiCallbacks = object : SaveSheetViewModelContract.UiCallbacks {
            override fun close() {
                closed += "close"
            }
            override fun connect() {
                closed += "connect"
            }
            override fun askForNotifications() {
                closed += "ask"
            }
            override fun seeUploads() {
                closed += "uploads"
            }
        }
    }

    /** A sheet with [images], all of them copied. */
    private fun sheet(vararg images: DraftResult): SaveSheetViewModel {
        images.forEachIndexed { index, image -> interactor.answer("$index", image) }
        return vm().apply { onImagesShared(images.indices.map { "$it" }) }
    }

    private val SaveSheetViewModel.sheet get() = assertIs<SaveSheetUxState.Images>(uiState.value)
    private val SaveSheetViewModel.names get() = sheet.collections.rows.map { it.name }
    private val SaveSheetViewModel.selected get() = sheet.collections.rows.filter { it.isSelected }.map { it.name }

    // region MOB-IMG-5 and 6 cropping

    private val picture = CropRect(0, 351, 1080, 1076)
    private fun screenshot(index: Int = 0, isSure: Boolean = true) = DraftResult.Ready(
        DraftImage(
            Path("/d/$index"),
            "$index.jpg",
            LocalImage(ImageFormat.JPEG, 5 * MB, 1080, 2340, isAnimated = false),
            Screenshot("Instagram"),
            FoundFrame(picture, isSure),
        ),
    )

    private val SaveSheetViewModel.cropping get() = assertIs<SaveSheetUxState.Cropping>(uiState.value)
    private val SaveSheetViewModel.page get() = cropping.run { pages[current] }
    private val SaveSheetViewModel.only get() = sheet.images.single() as SheetImage.Ready

    @Test
    fun `one screenshot opens the crop screen first with the frame set`() = runMainTest {
        val vm = sheet(screenshot())

        assertEquals(CropPage("/d/0", 1080, 2340, Screenshot("Instagram"), picture, CropKind.FOUND), vm.page)
        vm.onCropDone()

        assertEquals(picture, vm.only.crop)
        vm.onSave()
        assertEquals(listOf(listOf<CropRect?>(picture)), interactor.savedCrops)
    }

    @Test
    fun `an unsure frame says so until the user has seen it`() = runMainTest {
        val vm = sheet(screenshot(isSure = false))
        assertEquals(CropKind.UNSURE, vm.page.kind)

        vm.onFrameMove(CropHandle.TOP, 0f, 500f)
        vm.onCropDone()
        vm.onCrop(0)

        assertEquals(CropKind.FOUND, vm.page.kind)
        assertEquals(CropRect.ofEdges(0, 500, 1080, 1427), vm.page.frame)
    }

    @Test
    fun `the whole image of a screenshot is saved when the user says so`() = runMainTest {
        val vm = sheet(screenshot())
        vm.onWholeImage()

        assertEquals(null, vm.only.crop)
        vm.onSave()
        assertEquals(listOf(listOf<CropRect?>(null)), interactor.savedCrops)
    }

    @Test
    fun `back on the first crop screen leaves everything`() = runMainTest {
        sheet(screenshot()).onCropBack()

        assertEquals(listOf("close"), closed)
        assertEquals(emptyList(), interactor.saves)
    }

    @Test
    fun `a photo is cropped only when asked and starts with the whole image`() = runMainTest {
        val vm = sheet(ready(0))
        assertEquals(true, vm.only.canCrop)

        vm.onCrop(0)
        assertEquals(CropRect.whole(3024, 4032), vm.page.frame)
        assertEquals(CropKind.PHOTO, vm.page.kind)
        vm.onCropDone()
        assertEquals(null, vm.only.crop, "an untouched frame is no crop")

        vm.onCrop(0)
        vm.onFrameMove(CropHandle.BOTTOM_RIGHT, 1000f, 2000f)
        vm.onCropDone()
        assertEquals(CropRect(0, 0, 1000, 2000), vm.only.crop)

        vm.onCrop(0)
        vm.onWholeImage()
        assertEquals(null, vm.only.crop)
    }

    @Test
    fun `back from the crop screen changes nothing`() = runMainTest {
        val vm = sheet(ready(0))
        vm.onCrop(0)
        vm.onFrameMove(CropHandle.BOTTOM_RIGHT, 1000f, 2000f)

        vm.onCropBack()

        assertEquals(null, vm.only.crop)
        assertEquals(emptyList(), closed)
    }

    @Test
    fun `an animated image and one this phone cannot read are not cropped`() = runMainTest {
        fun with(width: Int?, isAnimated: Boolean) =
            DraftResult.Ready(DraftImage(Path("/d/0"), null, LocalImage(ImageFormat.AVIF, 5, width, width, isAnimated)))
        listOf(with(null, false), with(40, true)).forEach { image ->
            val interactor = FakeSavingInteractor().apply { answer("a", image) }
            val vm = vm(interactor).apply { onImagesShared(listOf("a")) }

            vm.onCrop(0)

            assertEquals(false, vm.only.canCrop)
        }
    }

    @Test
    fun `nothing is drawn until it is clear what comes first and a slow copy is shown`() = runMainTest {
        val vm = vm()
        vm.onImagesShared(listOf("a"))
        assertEquals(SaveSheetUxState.Opening, vm.uiState.value)

        advanceTimeBy(500)

        assertEquals(listOf<SheetImage>(SheetImage.Preparing), vm.sheet.images)
    }

    // endregion

    // region MOB-IMG-7 several images

    private val SaveSheetViewModel.ready get() = sheet.images.map { it as SheetImage.Ready }
    private fun batch() = sheet(screenshot(0), screenshot(1, isSure = false), ready(2))

    @Test
    fun `in a batch sure screenshots are cropped and unsure ones only marked`() = runMainTest {
        val vm = batch()

        assertEquals(listOf(picture, null, null), vm.ready.map { it.crop })
        assertEquals(listOf(false, true, false), vm.ready.map { it.needsCheck })
        vm.onSave()
        assertEquals(listOf(listOf(picture, null, null)), interactor.savedCrops)
    }

    @Test
    fun `swiping leads through the batch and done keeps every frame that was seen`() = runMainTest {
        val vm = batch()
        vm.onCrop(1)
        assertEquals(1 to 3, vm.cropping.current to vm.cropping.pages.size)
        vm.onFrameMove(CropHandle.TOP, 0f, 400f)
        vm.onCropPageShown(2)
        vm.onFrameMove(CropHandle.RIGHT, 2000f, 0f)
        vm.onCropDone()

        assertEquals(listOf(picture, CropRect.ofEdges(0, 400, 1080, 1427), CropRect(0, 0, 2000, 4032)), vm.ready.map { it.crop })
        assertEquals(false, vm.ready.any { it.needsCheck })
    }

    @Test
    fun `the whole image counts only for the one on the screen`() = runMainTest {
        val vm = batch()
        vm.onCrop(1)
        vm.onWholeImage()

        assertEquals(listOf(picture, null, null), vm.ready.map { it.crop })
        assertEquals(false, vm.ready[1].needsCheck, "it was looked at")
    }

    @Test
    fun `a crop that was undone does not come back by swiping past`() = runMainTest {
        val vm = batch()
        vm.onUndoCrop(0)
        assertEquals(null, vm.ready[0].crop)

        vm.onCrop(1)
        vm.onCropPageShown(0)
        vm.onCropDone()
        assertEquals(null, vm.ready[0].crop)

        vm.onCrop(0)
        assertEquals(picture, vm.page.frame, "but it is offered when asked for")
    }

    @Test
    fun `a removed image is not saved and the others keep their crop`() = runMainTest {
        val vm = sheet(ready(0), screenshot(1), ready(2))
        vm.onRemove(0)

        assertEquals(listOf(1, 2), vm.sheet.places)
        assertEquals(listOf(picture, null), vm.ready.map { it.crop })
        vm.onCrop(2)
        assertEquals("/d/2", vm.page.path)
        vm.onCropBack()
        vm.onSave()
        assertEquals(listOf("1", "2"), interactor.saves.single().files)
    }

    @Test
    fun `removing the last image closes the sheet`() = runMainTest {
        val vm = sheet(ready(0), ready(1))
        vm.onRemove(0)
        assertEquals(emptyList(), closed)

        vm.onRemove(1)

        assertEquals(listOf("close"), closed)
    }

    // endregion

    // region MOB-IMG-1 sharing

    @Test
    fun `an image is copied at once and then described`() = runMainTest {
        val vm = vm()
        vm.onImagesShared(listOf("a"))
        advanceTimeBy(500)
        assertEquals(listOf<SheetImage>(SheetImage.Preparing), vm.sheet.images)

        interactor.answer("a", ready(0))

        assertEquals(listOf<SheetImage>(SheetImage.Ready("/d/0", 3024, 4032, "3.1 MB", canCrop = true)), vm.sheet.images)
    }

    @Test
    fun `a screenshot is called one with its app`() = runMainTest {
        val vm = vm()
        vm.onImagesShared(listOf("a"))
        val ready = ready(0)

        interactor.answer("a", ready.copy(draft = ready.draft.copy(screenshot = Screenshot("Instagram"))))
        vm.onCropDone()

        assertEquals(Screenshot("Instagram"), (vm.sheet.images.single() as SheetImage.Ready).screenshot)
    }

    @Test
    fun `without a server nothing is copied and the sheet offers to connect`() = runMainTest {
        val interactor = FakeSavingInteractor(connected = false)
        val vm = vm(interactor)
        vm.onImagesShared(listOf("a"))
        vm.onSave()

        assertEquals(SaveSheetUxState.NotConnected, vm.uiState.value)
        assertEquals(emptyList(), interactor.copied)
        assertEquals(emptyList(), interactor.saves)
    }

    @Test
    fun `a rotation does not copy again`() = runMainTest {
        val vm = vm()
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
    fun `however the sheet is left its copies are deleted and nothing is saved`() = runMainTest {
        val store = ViewModelStore()
        val vm = sheet(ready(0))
        store.put("sheet", vm)
        vm.onCancel()
        assertEquals(listOf("close"), closed)

        store.clear()

        assertEquals(listOf("draft1"), interactor.discarded)
        assertEquals(emptyList(), interactor.saves)
    }

    // endregion

    // region MOB-IMG-2 collections

    @Test
    fun `unsorted is first then the last collection which is selected then the server's order`() = runMainTest {
        val vm = sheet(ready(0))

        assertEquals(listOf(null, "Mountains", "Night skies"), vm.names)
        assertEquals(listOf<String?>("Mountains"), vm.selected)
    }

    @Test
    fun `the first time and after the last collection was deleted it is unsorted`() = runMainTest {
        interactor.choices.value = SaveChoices(listOf(Skies))
        val vm = sheet(ready(0))
        assertEquals(listOf<String?>(null), vm.selected)

        vm.onCollectionPicked("s")
        assertEquals(listOf<String?>("Night skies"), vm.selected)
        interactor.choices.value = SaveChoices(emptyList())

        assertEquals(listOf<String?>(null), vm.selected)
    }

    @Test
    fun `the order does not change while the sheet is open`() = runMainTest {
        val vm = sheet(ready(0))
        vm.onCollectionPicked("s")
        interactor.choices.value = interactor.choices.value.copy(lastCollectionId = "s")

        assertEquals(listOf(null, "Mountains", "Night skies"), vm.names)
    }

    @Test
    fun `a search appears above ten collections and finds by a part of the name`() = runMainTest {
        val ten = List(9) { SaveCollection("$it", "Trip $it") } + Mountains
        interactor.choices.value = SaveChoices(ten)
        val vm = sheet(ready(0))
        assertNull(vm.sheet.collections.search)

        interactor.choices.value = SaveChoices(ten + Skies)
        assertEquals("", vm.sheet.collections.search)
        vm.onSearchChange(" sKi")

        assertEquals(listOf<String?>("Night skies"), vm.names)
    }

    @Test
    fun `a new collection is created on save and gets the images`() = runMainTest {
        val vm = sheet(ready(0))
        vm.onNewCollection()
        vm.onNewCollectionNameChange("Dunes")
        assertEquals(emptyList(), vm.selected)
        assertEquals(emptyList(), interactor.created, "cancel would have to create nothing")

        vm.onSave()
        assertTrue(vm.sheet.isSaving)
        interactor.creation.complete(SaveCollectionResult.Saved(CollectionEntry.Collection("d", "Dunes", null, 0, emptyList())))

        assertEquals(SaveCollection("d", "Dunes"), interactor.saves.single().collection)
        assertEquals(SaveSheetUxState.Saved(1, "Dunes"), vm.uiState.value)
    }

    @Test
    fun `a taken name is said at the field and nothing is saved`() = runMainTest {
        val vm = sheet(ready(0))
        vm.onNewCollection()
        vm.onNewCollectionNameChange("mountains")
        val refreshes = interactor.refreshes
        interactor.creation.complete(SaveCollectionResult.BadName(NameProblem.TAKEN))
        vm.onSave()

        assertEquals(NewCollectionField("mountains", NewCollectionProblem.Name(NameProblem.TAKEN)), vm.sheet.collections.newCollection)
        assertFalse(vm.sheet.isSaving)
        assertEquals(emptyList(), interactor.saves)
        assertEquals(refreshes + 1, interactor.refreshes)

        vm.onNewCollectionNameChange("Mountains 2")
        assertNull(vm.sheet.collections.newCollection?.problem)
    }

    @Test
    fun `an empty name is not sent`() = runMainTest {
        val vm = sheet(ready(0))
        vm.onNewCollection()
        vm.onSave()

        assertEquals(NewCollectionProblem.Name(NameProblem.EMPTY), vm.sheet.collections.newCollection?.problem)
        assertEquals(emptyList(), interactor.created)
    }

    @Test
    fun `a collection that was created is not created again when saving fails`() = runMainTest {
        interactor.hasRoom = false
        val vm = sheet(ready(0))
        vm.onNewCollection()
        vm.onNewCollectionNameChange("Dunes")
        interactor.creation.complete(SaveCollectionResult.Saved(CollectionEntry.Collection("d", "Dunes", null, 0, emptyList())))
        vm.onSave()
        assertTrue(vm.sheet.isPhoneFull)
        interactor.hasRoom = true

        vm.onSave()

        assertEquals(listOf("Dunes"), interactor.created)
        assertEquals("d", interactor.saves.single().collection?.id)
    }

    // endregion

    // region MOB-IMG-3 quality

    @Test
    fun `the last quality is the start and one choice counts for all images`() = runMainTest {
        val vm = sheet(ready(0), ready(1))
        assertEquals(QualityChoice(SaveQuality.COMPRESSED, canChoose = true, maxSide = 1024, compression = 95), vm.sheet.quality)

        vm.onQualityPicked(SaveQuality.ORIGINAL)
        vm.onSave()

        assertEquals(FakeSavingInteractor.Save("draft1", listOf("0", "1"), Mountains, SaveQuality.ORIGINAL), interactor.saves.single())
    }

    @Test
    fun `without originals there is no switch and images are compressed`() = runMainTest {
        interactor.choices.value = SaveChoices(rules = Rules.copy(originalsAllowed = false), lastQuality = SaveQuality.ORIGINAL)
        val vm = sheet(ready(0))
        assertFalse(vm.sheet.quality.canChoose)

        vm.onSave()

        assertEquals(SaveQuality.COMPRESSED, interactor.saves.single().quality)
    }

    // endregion

    // region MOB-IMG-8 save

    /** MOB-IMG-13. */
    @Test
    fun `the message stays while the phone asks about notifications`() = runMainTest {
        interactor.asksForNotifications = true
        val vm = sheet(ready(0))
        vm.onSave()
        advanceTimeBy(60_000)
        assertEquals(listOf("ask"), closed)

        vm.onNotificationsAnswered()
        advanceTimeBy(7_000)
        runCurrent()

        assertEquals(listOf("ask", "close"), closed)
    }

    /** CORE-HID-5. */
    @Test
    fun `a hidden collection is marked in the list and the message says so`() = runMainTest {
        interactor.choices.value = interactor.choices.value.copy(collections = listOf(Skies, Mountains.copy(isHidden = true)))
        val vm = sheet(ready(0))
        assertEquals(listOf("Mountains"), vm.sheet.collections.rows.filter { it.isHidden }.map { it.name })

        vm.onSave()
        assertEquals(SaveSheetUxState.Saved(1, "Mountains", isHidden = true), vm.uiState.value)
    }

    @Test
    fun `after save a message replaces the sheet and goes away by itself`() = runMainTest {
        val vm = sheet(ready(0), ready(1))
        vm.onSave()
        assertEquals(SaveSheetUxState.Saved(2, "Mountains"), vm.uiState.value)
        assertEquals(emptyList(), closed)

        advanceTimeBy(7_000)
        runCurrent()

        assertEquals(listOf("close"), closed)
    }

    @Test
    fun `the message leads to the uploads`() = runMainTest {
        val vm = sheet(ready(0))
        vm.onSave()
        vm.onSeeUploads()

        assertEquals(listOf("uploads"), closed)
    }

    @Test
    fun `save waits until every image is copied`() = runMainTest {
        val vm = vm()
        vm.onImagesShared(listOf("a", "b"))
        interactor.answer("a", ready(0))
        vm.onSave()
        vm.onSave()
        assertTrue(vm.sheet.isSaving)
        assertEquals(emptyList(), interactor.saves)

        interactor.answer("b", ready(1))

        assertEquals(listOf("0", "1"), interactor.saves.single().files)
    }

    @Test
    fun `when the phone is full the sheet stays and says so`() = runMainTest {
        interactor.hasRoom = false
        val vm = sheet(ready(0))
        vm.onSave()

        assertTrue(vm.sheet.isPhoneFull)
        assertFalse(vm.sheet.isSaving)
    }

    // endregion

    // region MOB-IMG-9 refused images

    @Test
    fun `an image above the server's limit is refused with the reason and the others are saved`() = runMainTest {
        val vm = sheet(ready(0), ready(1, bytes = 74 * MB), DraftResult.Refused(Refusal.NOT_SUPPORTED))
        assertEquals(
            listOf<SheetImage>(
                SheetImage.Refused(ImageProblem.FileTooLarge("74 MB", "35 MB"), "/d/1"),
                SheetImage.Refused(ImageProblem.Local(Refusal.NOT_SUPPORTED)),
            ),
            vm.sheet.images.drop(1),
        )
        assertEquals(1, vm.sheet.savable)

        vm.onSave()

        assertEquals(listOf("0"), interactor.saves.single().files)
    }

    @Test
    fun `an image with too many pixels is refused`() = runMainTest {
        val vm = sheet(ready(0, side = 40_000))

        assertEquals(ImageProblem.TooManyPixels(161, 100), vm.sheet.refused.single().problem)
    }

    @Test
    fun `a large heic file is not refused because it is converted`() = runMainTest {
        val vm = sheet(ready(0, ImageFormat.HEIC, bytes = 74 * MB))

        assertEquals(1, vm.sheet.savable)
        assertTrue(vm.sheet.hasHeic)
    }

    @Test
    fun `when all are refused only closing is left`() = runMainTest {
        val vm = sheet(DraftResult.Refused(Refusal.UNREADABLE))
        assertTrue(vm.sheet.isNothingToSave)

        vm.onSave()

        assertEquals(emptyList(), interactor.saves)
        assertTrue(SaveSheetUxState.Images(emptyList()).isNothingToSave, "an app that shares nothing")
    }

    // endregion

    // region MOB-IMG-10 without a connection

    @Test
    fun `without the server images can be saved but no collection created`() = runMainTest {
        interactor.server.value = SaveServer.UNREACHABLE
        val vm = sheet(ready(0))
        assertEquals(WaitingNote.SERVER_UNREACHABLE, vm.sheet.waiting)
        assertFalse(vm.sheet.collections.canCreate)
        assertEquals(0, interactor.refreshes)

        vm.onCollectionPicked("s")
        vm.onSave()

        assertEquals(Skies, interactor.saves.single().collection)
    }

    @Test
    fun `when the server answers again the note goes and the list is loaded`() = runMainTest {
        interactor.server.value = SaveServer.UNREACHABLE
        val vm = sheet(ready(0))

        interactor.server.value = SaveServer.ANSWERS

        assertNull(vm.sheet.waiting)
        assertTrue(vm.sheet.collections.canCreate)
        assertEquals(1, interactor.refreshes)
    }

    @Test
    fun `a server that is there but gives no usable answer counts as not reached`() = runMainTest {
        interactor.answers = false

        assertEquals(WaitingNote.SERVER_UNREACHABLE, sheet(ready(0)).sheet.waiting)
    }

    @Test
    fun `after the session ended the sheet says that the image waits`() = runMainTest {
        interactor.server.value = SaveServer.SIGNED_OUT

        assertEquals(WaitingNote.SIGNED_OUT, sheet(ready(0)).sheet.waiting)
    }

    // endregion

    private fun SaveSheetViewModel.selected() = sheet.collections.rows.filter { it.isSelected }.map { it.name }

    /** MOB-LIB-3: "+" inside a collection, which this phone may not know yet, and in Unsorted. */
    @Test
    fun `the place the images were added from is chosen`() = runMainTest {
        fun opened(into: SaveInto?): SaveSheetViewModel {
            interactor.answer("a", ready(0))
            return vm().apply { onImagesShared(listOf("a"), into) }
        }

        assertEquals(listOf<String?>("Mountains"), opened(null).selected())
        assertEquals(listOf<String?>("Night skies"), opened(SaveInto("s", "Night skies")).selected())
        assertEquals(listOf<String?>("Brand new"), opened(SaveInto("n", "Brand new")).selected())
        assertEquals(listOf<String?>(null), opened(SaveInto(null, null)).selected())
    }

    @Test
    fun `the chosen place gives way to another pick and to a collection that is gone`() = runMainTest {
        interactor.answer("a", ready(0))
        val vm = vm().apply { onImagesShared(listOf("a"), SaveInto("n", "Brand new")) }

        interactor.choices.value = interactor.choices.value.copy(collections = listOf(Mountains))
        assertEquals(listOf<String?>(null), vm.selected())
        vm.onCollectionPicked("m")
        assertEquals(listOf<String?>("Mountains"), vm.selected())
    }
}

/** CORE-SEC-9 and MOB-IMG-2: the section of the chosen collection. */
@OptIn(ExperimentalCoroutinesApi::class)
class SaveSheetSectionTest {

    private val savedState = SavedStateHandle()
    private val peaks = SaveSection("p", "Peaks")
    private val lakes = SaveSection("l", "Lakes")
    private val interactor = FakeSavingInteractor().apply {
        answer("a", ready(0))
        sections.value =
            mapOf("m" to SaveSections(listOf(peaks, lakes), isCurrent = true), "s" to SaveSections(emptyList(), isCurrent = true))
    }

    private fun vm(into: SaveInto? = null) = SaveSheetViewModel(savedState, interactor).apply { onImagesShared(listOf("a"), into) }
    private val SaveSheetViewModel.sheet get() = assertIs<SaveSheetUxState.Images>(uiState.value)
    private fun SaveSheetViewModel.pick(id: String?) {
        onSectionsToggled()
        onSectionPicked(id)
    }

    private fun knows(vararg sections: SaveSection, isCurrent: Boolean = true) {
        interactor.sections.value = mapOf("m" to SaveSections(sections.toList(), isCurrent))
    }

    @Test
    fun `it starts with no section and only for a collection that has some`() = runMainTest {
        val vm = vm()
        assertEquals(SectionChoice("Mountains"), vm.sheet.section)

        vm.onCollectionPicked("s")
        assertNull(vm.sheet.section)
        vm.onCollectionPicked(null)
        assertNull(vm.sheet.section)
        vm.onCollectionPicked("m")
        vm.onNewCollection()
        assertNull(vm.sheet.section)
    }

    @Test
    fun `the image goes to the picked section and the message says so`() = runMainTest {
        val vm = vm()
        vm.onSectionsToggled()
        assertEquals(listOf(null, "Peaks", "Lakes"), vm.sheet.section?.picker?.rows?.map { it.name })
        vm.onSectionPicked("p")
        assertEquals(SectionChoice("Mountains", "Peaks"), vm.sheet.section)

        vm.onSave()
        assertEquals(peaks, interactor.saves.single().section)
        assertEquals(SaveSheetUxState.Saved(1, "Mountains", "Peaks"), vm.uiState.value)
    }

    @Test
    fun `another collection forgets the section and the same one keeps it`() = runMainTest {
        val vm = vm()
        vm.pick("p")
        vm.onCollectionPicked("m")
        assertEquals("Peaks", vm.sheet.section?.picked)
        vm.onCollectionPicked("s")
        vm.onCollectionPicked("m")
        assertNull(vm.sheet.section?.picked)
    }

    @Test
    fun `saving does not wait for the sections`() = runMainTest {
        interactor.sections.value = emptyMap()
        val vm = vm()
        assertNull(vm.sheet.section)
        vm.onSave()
        assertEquals(listOf(Mountains to null), interactor.saves.map { it.collection to it.section })
    }

    @Test
    fun `from the page of a section it is chosen before anything is known about it`() = runMainTest {
        interactor.sections.value = emptyMap()
        val vm = vm(SaveInto("m", "Mountains", peaks))
        assertEquals(SectionChoice("Mountains", "Peaks", canChoose = false), vm.sheet.section)
        // What is remembered can be older than the section.
        knows(lakes, isCurrent = false)
        assertEquals("Peaks", vm.sheet.section?.picked)
        vm.onSave()
        assertEquals(peaks, interactor.saves.single().section)
    }

    @Test
    fun `a section that is deleted meanwhile becomes no section with a note`() = runMainTest {
        val vm = vm()
        vm.pick("p")
        knows(lakes)
        assertEquals(SectionChoice("Mountains", picked = null, gone = "Peaks"), vm.sheet.section)
        knows()
        assertEquals(SectionChoice("Mountains", picked = null, gone = "Peaks", canChoose = false), vm.sheet.section)
        vm.onSave()
        assertNull(interactor.saves.single().section)
    }

    @Test
    fun `a renamed section keeps being chosen`() = runMainTest {
        val vm = vm()
        vm.pick("p")
        knows(SaveSection("p", "Summits"), lakes)
        assertEquals("Summits", vm.sheet.section?.picked)
    }

    @Test
    fun `more than ten sections can be searched`() = runMainTest {
        knows(*Array(200) { SaveSection("$it", "Section $it") })
        val vm = vm()
        vm.onSectionsToggled()
        assertEquals(201, vm.sheet.section?.picker?.rows?.size)
        vm.onSectionSearch("section 19")
        assertEquals(11, vm.sheet.section?.picker?.rows?.size)
        vm.onSectionPicked("19")
        assertEquals("Section 19", vm.sheet.section?.picked)
    }

    @Test
    fun `the choice is still there after Android closed the app`() = runMainTest {
        vm().pick("l")
        assertEquals("Lakes", vm().sheet.section?.picked)
        // Also one that was taken back: "+" on the page of the section must not choose it again.
        vm().pick(null)
        assertNull(vm(SaveInto("m", "Mountains", peaks)).sheet.section?.picked)
    }
}

class FileSizeTest {
    @Test
    fun `sizes are short and use the server's megabyte`() {
        assertEquals("1 KB", fileSize(3))
        assertEquals("640 KB", fileSize(640 * 1024))
        assertEquals("3.1 MB", fileSize(3_250_586))
        assertEquals("35 MB", fileSize(35 * MB))
        assertEquals("74.2 MB", fileSize(77_800_000))
        assertEquals("120 MB", fileSize(125_900_000))
    }
}
