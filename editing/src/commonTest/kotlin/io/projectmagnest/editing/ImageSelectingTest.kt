package io.projectmagnest.editing

import io.projectmagnest.content.HiddenTrash
import io.projectmagnest.content.PlaceInCollection
import kotlin.test.assertIs
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.content.EstimateResult
import io.projectmagnest.content.CompressionSettings
import io.projectmagnest.content.CompressionEstimate
import io.projectmagnest.content.CompressActions
import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.content.ShownNotice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-LIB-4: selecting several images. */
class ImageSelectingTest {

    private class FakeActions : EditActions {
        override suspend fun moveToSection(
            ids: List<String>,
            collection: NamedCollection,
            to: NamedSection?,
            from: String?,
            onProgress: (Int) -> Unit,
        ) = error("not used")
        override suspend fun removeSection(collectionId: String, section: NamedSection) = error("not used")
        val trashed = mutableListOf<Pair<List<String>, CompletableDeferred<Set<String>>>>()
        val added = mutableListOf<Pair<List<String>, List<NamedCollection>>>()
        var progress: (Int) -> Unit = {}
        override val editNotice = MutableStateFlow<ShownNotice?>(null)
        override suspend fun moveImagesToTrash(ids: List<String>, inCollections: Int?, onProgress: (Int) -> Unit): Set<String> {
            progress = onProgress
            return CompletableDeferred<Set<String>>().also { trashed += ids to it }.await()
        }
        override suspend fun addImages(ids: List<String>, collections: List<NamedCollection>, onProgress: (Int) -> Unit): Set<String> {
            added += ids to collections
            return ids.toSet()
        }
        override suspend fun takeOutImages(ids: List<String>, collection: NamedCollection, onProgress: (Int) -> Unit) = error("not used")
        override suspend fun setCollectionHidden(collection: NamedCollection, isHidden: Boolean, isEmpty: Boolean) = error("not used")
        override suspend fun moveCollectionToTrash(id: String, name: String, hidden: HiddenTrash?) = error("not used")
        override fun onNoticeAction(number: Long) = Unit
        override fun onNoticeSeen(number: Long) = Unit
    }

    private class FakeCompressing : CompressActions {
        var estimate = CompressionEstimate(2, 1, 0, 9, 0, CompressionSettings(1024, 95))
        val compressed = mutableListOf<Pair<List<String>, CompletableDeferred<Set<String>>>>()
        var originals: Int? = null
        override val running = MutableStateFlow<RunningCompression?>(null)
        override suspend fun estimateCompression(ids: List<String>) = EstimateResult.Loaded(estimate)
        override suspend fun compressImage(id: String) = error("not used")
        override suspend fun compressImages(ids: List<String>, originals: Int, onProgress: (Int) -> Unit) =
            CompletableDeferred<Set<String>>().also {
                compressed += ids to it
                this.originals = originals
            }.await()
    }

    private class FakeEditor : CollectionEditor {
        var names: List<NamedCollection>? = listOf(NamedCollection("m", "Mountains"), NamedCollection("n", "Night", isHidden = true))
        var refusal: NameProblem? = null
        override suspend fun collectionNames() = names
        override suspend fun createCollection(texts: CollectionTexts) = refusal?.let { SaveCollectionResult.BadName(it) }
            ?: SaveCollectionResult.Saved(CollectionEntry.Collection("new", texts.name, null, 0, emptyList()))
        override suspend fun saveCollection(id: String, base: CollectionTexts, mine: CollectionTexts) = error("not used")
        override suspend fun checkCollection(id: String?, mine: CollectionTexts) = error("not used")
        override suspend fun setHidden(id: String, isHidden: Boolean) = error("not used")
        override suspend fun checkTrash(id: String) = error("not used")
        override suspend fun trashCollection(id: String, withImages: Boolean) = error("not used")
        override suspend fun restoreCollection(id: String) = error("not used")
        override suspend fun addToCollection(id: String, images: Map<String, PlaceInCollection?>) = error("not used")
        override suspend fun addImages(id: String, images: Map<String, PlaceInCollection?>) = error("not used")
        override suspend fun removeFromCollection(id: String, images: List<String>) = error("not used")
    }

    private val actions = FakeActions()
    private val editor = FakeEditor()
    private val compressing = FakeCompressing()
    private val saved = SavedStateHandle()

    private fun selecting(savedState: SavedStateHandle = saved, canEdit: Boolean = true) =
        ImageSelecting(CoroutineScope(Dispatchers.Unconfined), savedState, editor, actions, compressing).also { it.onCanEdit(canEdit) }

    private val ImageSelecting.now get() = state.value
    private val ImageSelecting.chooser get() = assertNotNull(now.chooser)

    @Test
    fun `a long press or the menu begins and the X ends it`() {
        val selecting = selecting()
        selecting.onToggled("a")
        selecting.onToggled("b")
        selecting.onToggled("a")
        assertEquals(setOf("b"), selecting.now.ids)
        selecting.onEnded()
        assertFalse(selecting.now.isActive)

        selecting.onStarted()
        assertTrue(selecting.now.isActive)
        assertFalse(selecting.now.canAct)
    }

    @Test
    fun `it comes back after Android closed the app and a very large one comes back smaller`() {
        selecting().onSelected(setOf("a", "b"))
        assertEquals(setOf("a", "b"), selecting(saved).now.ids)

        selecting().onSelected(List(1200) { "$it" }.toSet())
        assertEquals(500, selecting(saved).now.ids.size)
    }

    @Test
    fun `without the server nothing can be changed`() {
        val selecting = selecting(canEdit = false)
        selecting.onToggled("a")
        selecting.onMoveToTrash()
        selecting.onChoose()

        assertEquals(0, actions.trashed.size)
        assertNull(selecting.now.chooser)
        assertEquals(setOf("a"), selecting.now.ids)
    }

    @Test
    fun `what is not done stays selected`() {
        val selecting = selecting()
        selecting.onSelected(setOf("a", "b", "c"))
        selecting.onMoveToTrash()
        actions.progress(2)
        assertEquals(SelectionProgress(SelectionWork.Trash, 2, 3), selecting.now.progress)
        selecting.onToggled("a")
        selecting.onMoveToTrash()
        assertEquals(1, actions.trashed.size)

        actions.trashed.single().second.complete(setOf("a", "b"))
        assertEquals(SelectionState(setOf("c"), isActive = true, canEdit = true), selecting.now)
    }

    @Test
    fun `an old change does not touch a selection that was begun after it`() {
        val selecting = selecting()
        selecting.onSelected(setOf("a", "b"))
        selecting.onMoveToTrash()
        selecting.onEnded()
        selecting.onSelected(setOf("a", "x"))

        actions.trashed.single().second.complete(setOf("a", "b"))

        assertEquals(setOf("a", "x"), selecting.now.ids)
        assertTrue(selecting.now.isActive)
    }

    @Test
    fun `an image that is deleted elsewhere is no longer selected`() {
        val selecting = selecting()
        selecting.onSelected(setOf("a", "b", "c"))
        selecting.onContentChanged(
            ChangedContent(gone = setOf("a"), left = mapOf(ImageGrid.Unsorted to setOf("b"))),
            ImageGrid.Unsorted,
        )
        assertEquals(setOf("c"), selecting.now.ids)

        selecting.onContentChanged(ChangedContent(gone = setOf("a", "c")), ImageGrid.Unsorted)
        assertFalse(selecting.now.isActive)
    }

    @Test
    fun `images are added to all chosen collections and to a new one`() {
        val selecting = selecting()
        selecting.onSelected(setOf("a", "b"))
        selecting.onChoose()
        // MOB-LIB-15.
        assertEquals(listOf("Night"), selecting.now.chooser?.toPicker()?.rows?.filter { it.isHidden }?.map { it.name })
        selecting.onPicked("n")
        selecting.onNewCollection()
        selecting.onNameChange("Lakes")
        selecting.onChosen()

        val (ids, collections) = actions.added.single()
        assertEquals(listOf("a", "b"), ids)
        assertEquals(setOf("Lakes", "Night"), collections.map { it.name }.toSet())
        assertFalse(selecting.now.isActive)
    }

    @Test
    fun `a refused name adds nothing and the name stays`() {
        editor.refusal = NameProblem.TAKEN
        val selecting = selecting()
        selecting.onToggled("a")
        selecting.onChoose()
        selecting.onNewCollection()
        selecting.onNameChange("Night")
        selecting.onChosen()

        val field = NewCollectionField("Night", NewCollectionProblem.Name(NameProblem.TAKEN))
        assertEquals(field, selecting.chooser.newCollection)
        assertEquals(0, actions.added.size)
    }

    @Test
    fun `a typed name and the choice survive and leaving asks first`() {
        val first = selecting()
        first.onToggled("a")
        first.onChoose()
        first.onPicked("m")
        first.onNewCollection()
        first.onNameChange("Lakes")

        val second = selecting(saved)
        assertEquals(setOf("m"), second.chooser.picked)
        assertEquals("Lakes", second.chooser.newCollection?.name)
        second.onChooserDismissed()
        assertTrue(second.chooser.isLeaving)
        second.onChooserDiscarded()
        assertNull(second.now.chooser)
        assertEquals(setOf("a"), second.now.ids)
    }

    @Test
    fun `collections that could not be loaded are loaded when the server is back`() {
        editor.names = null
        val selecting = selecting()
        selecting.onToggled("a")
        selecting.onChoose()
        assertTrue(selecting.chooser.hasFailed)

        editor.names = listOf(NamedCollection("m", "Mountains"))
        selecting.onCanEdit(false)
        selecting.onCanEdit(true)

        assertEquals(1, selecting.chooser.names?.size)
        assertFalse(selecting.chooser.hasFailed)
    }

    /** MOB-LIB-4 and 11. */
    @Test
    fun `compressing asks first and ends selecting when the server has it`() {
        val selecting = selecting()
        selecting.onSelected(setOf("a", "b", "c"))
        selecting.onCompress()
        assertIs<CompressQuestion.Ready>(selecting.now.question)
        assertEquals(0, compressing.compressed.size)

        selecting.onCompressConfirmed()
        selecting.onCompressConfirmed()
        assertNull(selecting.now.question)
        assertEquals(SelectionWork.Compress, selecting.now.progress?.work)
        assertEquals(listOf(listOf("a", "b", "c")), compressing.compressed.map { it.first })
        assertEquals(2, compressing.originals, "the number of the question, not of the selection")

        compressing.compressed.single().second.complete(setOf("a", "b", "c"))
        assertFalse(selecting.now.isActive)
    }

    @Test
    fun `without an original or without a connection nothing is compressed`() {
        val selecting = selecting()
        selecting.onSelected(setOf("a"))
        selecting.onCompress()
        selecting.onCanEdit(false)
        selecting.onCompressConfirmed()
        assertIs<CompressQuestion.Ready>(selecting.now.question, "it can be confirmed when the server is back")

        selecting.onCompressDismissed()
        selecting.onCanEdit(true)
        compressing.estimate = compressing.estimate.copy(toCompress = 0)
        selecting.onCompress()
        selecting.onCompressConfirmed()
        assertEquals(0, compressing.compressed.size)
        assertEquals(setOf("a"), selecting.now.ids)
    }

    @Test
    fun `the question goes with the selection`() {
        val selecting = selecting()
        selecting.onSelected(setOf("a"))
        selecting.onCompress()
        selecting.onEnded()

        assertNull(selecting.now.question)
    }
}
