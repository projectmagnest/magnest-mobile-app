package io.projectmagnest.content.internal

import io.projectmagnest.content.PlaceInCollection
import kotlin.test.assertTrue
import io.projectmagnest.content.AddImagesResult
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.CollectionField
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.RemoveImagesResult
import io.projectmagnest.content.RestoreCollectionResult
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.content.nameProblemOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

/** MOB-LIB-6, 9 and CORE-COL-2 to 7. */
class DefaultCollectionEditorTest {

    private val server = FakeCollections()
    private val changes = ContentChanges()
    private val editor = DefaultCollectionEditor(server, server, changes, CoroutineScope(Dispatchers.Unconfined))
    private val base = CollectionTexts("Mountains", "Ridges")
    private val unknown = EditFailure(ListFailure.Unavailable, isKnown = false)
    private val notDone = EditFailure(ListFailure.Unavailable)

    init {
        server.put("m", base, images = 2)
    }

    private fun assertSaved(result: SaveCollectionResult): CollectionEntry.Collection =
        assertIs<SaveCollectionResult.Saved>(result).collection

    // region create

    @Test
    fun `a new collection is created without the spaces around its name and every list loads again`() = runTest {
        val collection = assertSaved(editor.createCollection(CollectionTexts(" Dunes ", " Sand ")))

        assertEquals(CollectionTexts("Dunes", "Sand"), server.textsOf(collection.id))
        assertEquals(1, changes.state.value.times)
    }

    @Test
    fun `every problem with a name is told apart`() = runTest {
        assertEquals(SaveCollectionResult.BadName(NameProblem.TAKEN), editor.createCollection(CollectionTexts("mountains")))
        server.refusal = "content.collection-name-reserved"
        assertEquals(SaveCollectionResult.BadName(NameProblem.RESERVED), editor.createCollection(CollectionTexts("x")))
        server.refusal = "content.collection-name-invalid"
        assertEquals(SaveCollectionResult.BadName(NameProblem.TOO_LONG), editor.createCollection(CollectionTexts("x")))
        assertEquals(0, changes.state.value.times)
    }

    @Test
    fun `the phone knows the simple rules for names itself`() {
        assertEquals(NameProblem.EMPTY, nameProblemOf("  "))
        assertEquals(NameProblem.RESERVED, nameProblemOf(" unSorted "))
        assertEquals(NameProblem.RESERVED, nameProblemOf("Magpie"))
        assertEquals(NameProblem.TOO_LONG, nameProblemOf("x".repeat(101)))
        assertNull(nameProblemOf("  " + "🏔".repeat(100) + " "))
    }

    @Test
    fun `a collection whose creation got no answer is found by its name`() = runTest {
        server.loses = true
        assertEquals("Dunes", assertSaved(editor.createCollection(CollectionTexts("Dunes"))).name)

        server.doesIt = false
        assertEquals(SaveCollectionResult.Failed(notDone), editor.createCollection(CollectionTexts("Lakes")))
        assertEquals(SaveCollectionResult.BadName(NameProblem.TAKEN), editor.createCollection(base), "it was there before")
    }

    @Test
    fun `creating again after an unknown outcome finds the first one instead of a taken name`() = runTest {
        server.loses = true
        server.afterChange = { server.canRead = false }
        assertEquals(SaveCollectionResult.Failed(unknown), editor.createCollection(CollectionTexts("Dunes")))

        server.loses = false
        server.canRead = true
        assertSaved(editor.createCollection(CollectionTexts("Dunes")))
        assertEquals(2, server.count)
    }

    // endregion

    // region edit

    @Test
    fun `only what the user changed is saved`() = runTest {
        server.put("m", CollectionTexts("Mountains", "From the web"))
        editor.saveCollection("m", base, base.copy(name = "Hills"))

        assertEquals(CollectionTexts("Hills", "From the web"), server.textsOf("m"))
    }

    @Test
    fun `changing only upper and lower case is possible`() = runTest {
        assertEquals("MOUNTAINS", assertSaved(editor.saveCollection("m", base, base.copy(name = "MOUNTAINS"))).name)
    }

    @Test
    fun `a name changed on both sides is asked about`() = runTest {
        server.put("m", CollectionTexts("Theirs", "Ridges"))

        assertEquals(
            SaveCollectionResult.Conflict(setOf(CollectionField.NAME), CollectionTexts("Theirs", "Ridges")),
            editor.saveCollection("m", base, base.copy(name = "Mine")),
        )
        assertEquals("Theirs", server.textsOf("m")?.name)
    }

    @Test
    fun `a collection deleted meanwhile leaves every list`() = runTest {
        server.trashed += "m"

        assertEquals(SaveCollectionResult.Gone, editor.saveCollection("m", base, base.copy(name = "Mine")))
        assertEquals(setOf("m"), changes.state.value.gone)
    }

    @Test
    fun `after a lost answer the collection is read`() = runTest {
        server.loses = true
        assertEquals("Hills", assertSaved(editor.saveCollection("m", base, base.copy(name = "Hills"))).name)

        server.afterChange = { server.canRead = false }
        val lakes = CollectionTexts("Lakes", "Ridges")
        assertEquals(SaveCollectionResult.Failed(unknown), editor.saveCollection("m", CollectionTexts("Hills", "Ridges"), lakes))
        server.canRead = true
        assertSaved(editor.checkCollection("m", lakes))
    }

    @Test
    fun `a change is finished when the screen that asked for it is closed`() = runTest {
        val gate = CompletableDeferred<Unit>()
        server.gate = gate
        val screen = launch(Dispatchers.Unconfined) { editor.saveCollection("m", base, base.copy(name = "Hills")) }
        screen.cancel()
        gate.complete(Unit)

        assertEquals("Hills", server.textsOf("m")?.name)
        assertEquals(1, changes.state.value.times)
    }

    // endregion

    // region trash

    @Test
    fun `a collection goes to the trash and comes back`() = runTest {
        assertNull(editor.trashCollection("m"))
        assertEquals(setOf("m"), changes.state.value.gone)

        val restored = assertIs<RestoreCollectionResult.Restored>(editor.restoreCollection("m"))
        assertEquals("Mountains", restored.collection.name)
        assertEquals(emptySet(), changes.state.value.gone)
    }

    @Test
    fun `lost answers about the trash are cleared up`() = runTest {
        server.loses = true
        assertNull(editor.trashCollection("m"))
        assertIs<RestoreCollectionResult.Restored>(editor.restoreCollection("m"))

        server.doesIt = false
        assertEquals(notDone, editor.trashCollection("m"))
        server.canRead = false
        assertEquals(unknown, editor.trashCollection("m"))
        assertEquals(RestoreCollectionResult.Failed(unknown), editor.restoreCollection("m"))
    }

    @Test
    fun `restoring twice does no harm and one deleted for good says so`() = runTest {
        assertIs<RestoreCollectionResult.Restored>(editor.restoreCollection("m"))
        assertEquals(RestoreCollectionResult.Failed(EditFailure(ListFailure.Gone)), editor.restoreCollection("x"))
    }

    // endregion

    // region images

    @Test
    fun `an added image leaves Unsorted and a removed one its collection`() = runTest {
        assertNull(editor.addToCollection("m", mapOf("a" to null)))
        assertEquals(setOf("a"), changes.state.value.left[ImageGrid.Unsorted])

        val removed = assertIs<RemoveImagesResult.Removed>(editor.removeFromCollection("m", listOf("a")))
        assertEquals(mapOf<String, PlaceInCollection?>("a" to FakeCollections.Added), removed.places)
        assertEquals(setOf("a"), changes.state.value.left[ImageGrid.Collection("m")])

        editor.addToCollection("m", removed.places)
        assertEquals(FakeCollections.Added, server.images.getValue("m")["a"])
        assertEquals(emptySet(), changes.state.value.left[ImageGrid.Collection("m")])
    }

    @Test
    fun `adding and removing are sent again after a lost answer`() = runTest {
        server.losesOnce = true
        assertNull(editor.addToCollection("m", mapOf("a" to null)))
        server.losesOnce = true
        assertEquals(RemoveImagesResult.Removed(mapOf("a" to null)), editor.removeFromCollection("m", listOf("a")))

        server.loses = true
        assertEquals(unknown, editor.addToCollection("m", mapOf("a" to null)))
        assertEquals(RemoveImagesResult.Failed(unknown), editor.removeFromCollection("m", listOf("a")))
    }

    // endregion

    @Test
    fun `a collection is read only as long as the server answers`() = runTest {
        server.canRead = false
        assertEquals(SaveCollectionResult.Failed(notDone), editor.saveCollection("m", base, base.copy(name = "Hills")))
        assertEquals(CollectionEntryResult.Failed(ListFailure.Unavailable), server.entry("m"))
    }

    /** MOB-LIB-4: the server refuses all of them because of one. */
    @Test
    fun `images that were deleted meanwhile do not hold up the others`() = runTest {
        server.put("m", CollectionTexts("Mountains"))
        server.deletedImages = setOf("i7", "i300")
        val images = List(500) { "i$it" }

        val result = editor.addImages("m", images.associateWith { null })

        assertEquals(AddImagesResult.Added(setOf("i7", "i300")), result)
        assertEquals(images.toSet() - setOf("i7", "i300"), server.images.getValue("m").keys)
        assertTrue(server.adds.size < 40)
        assertEquals(setOf("i7", "i300"), changes.state.value.gone)
    }
}
