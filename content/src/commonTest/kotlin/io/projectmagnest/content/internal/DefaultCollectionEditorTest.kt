package io.projectmagnest.content.internal

import io.projectmagnest.content.TrashCheckResult
import io.projectmagnest.content.TrashCheck
import kotlin.test.assertFalse
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import io.projectmagnest.content.SetHiddenResult
import io.projectmagnest.content.LibraryDoubt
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
    private val doubt = LibraryDoubt(FakeAuth(Alex.signedIn()), changes, FakeLocalFiles(), Json)
    private val editor = DefaultCollectionEditor(server, server, changes, doubt, CoroutineScope(Dispatchers.Unconfined))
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

    // region hiding (CORE-HID-1, 2)

    private suspend fun isInDoubt() = doubt.isOpen(Alex).first()

    @Test
    fun `hiding tells how many images left and what is kept of the library is in doubt`() = runTest {
        server.onlyHere = 2
        assertEquals(SetHiddenResult.Done(2), editor.setHidden("m", true))

        assertEquals(setOf("m"), server.hidden)
        assertEquals(1, changes.state.value.times)
        assertEquals(1, changes.state.value.libraryTurns)
        assertTrue(isInDoubt())
    }

    @Test
    fun `the doubt is there before the server is asked`() = runTest {
        var before: Boolean? = null
        server.gate = CompletableDeferred()
        val hiding = async { editor.setHidden("m", true) }
        runCurrent()
        before = isInDoubt()
        server.gate?.complete(Unit)
        hiding.await()

        assertEquals(true, before)
    }

    @Test
    fun `showing leaves nothing in doubt`() = runTest {
        server.hidden += "m"
        server.onlyHere = 2
        assertEquals(SetHiddenResult.Done(2), editor.setHidden("m", false))

        assertEquals(emptySet(), server.hidden)
        assertEquals(1, changes.state.value.libraryTurns)
        assertFalse(isInDoubt())
    }

    @Test
    fun `after a lost answer the collection itself tells whether it is hidden`() = runTest {
        server.losesOnce = true
        assertEquals(SetHiddenResult.Done(null), editor.setHidden("m", true))

        server.hidden.clear()
        server.losesOnce = true
        server.doesIt = false
        assertEquals(SetHiddenResult.Failed(notDone), editor.setHidden("m", true))
        assertEquals(1, changes.state.value.times)
    }

    @Test
    fun `what is not known stays in doubt and what was refused does not`() = runTest {
        server.refusal = "auth.scope-missing"
        assertIs<SetHiddenResult.Failed>(editor.setHidden("m", true))
        assertFalse(isInDoubt())

        server.refusal = null
        server.loses = true
        server.canRead = false
        assertEquals(SetHiddenResult.Failed(unknown), editor.setHidden("m", true))
        assertTrue(isInDoubt())
    }

    @Test
    fun `a collection that is gone cannot be hidden and every screen learns of it`() = runTest {
        server.trashed += "m"
        assertEquals(SetHiddenResult.Failed(EditFailure(ListFailure.Gone)), editor.setHidden("m", true))
        assertEquals(setOf("m"), changes.state.value.gone)
        assertFalse(isInDoubt())
    }

    /** An image leaves the library when its last collection that is shown does not hold it any more. */
    @Test
    fun `other changes raise a doubt only for a user with hidden collections`() = runTest {
        suspend fun changeAll() {
            editor.addImages("m", mapOf("a" to null))
            editor.removeFromCollection("m", listOf("a"))
            editor.trashCollection("m")
        }
        changeAll()
        assertFalse(isInDoubt())
        assertEquals(0, changes.state.value.libraryTurns)

        server.trashed.clear()
        doubt.onListed(hasHidden = true)
        changeAll()
        assertTrue(isInDoubt())
        assertEquals(3, changes.state.value.libraryTurns)
    }

    // endregion

    // region a hidden collection and the trash (CORE-HID-6)

    @Test
    fun `the server says what would happen to the images`() = runTest {
        server.put("m", CollectionTexts("Memes"), images = 23)
        server.onlyHere = 21
        assertEquals(TrashCheckResult.Loaded(TrashCheck(images = 23, onlyHere = 21)), editor.checkTrash("m"))

        server.canRead = false
        assertEquals(TrashCheckResult.Failed(ListFailure.Unavailable), editor.checkTrash("m"))
        assertEquals(emptySet(), changes.state.value.gone)

        server.canRead = true
        assertEquals(TrashCheckResult.Failed(ListFailure.Gone), editor.checkTrash("x"))
        assertEquals(setOf("x"), changes.state.value.gone)
    }

    /** Which images these are, only the server knows, so no file of any image stays. */
    @Test
    fun `images that go with it do not stay readable on the phone`() = runTest {
        val outdated = mutableListOf<Set<String>?>()
        backgroundScope.launch(Dispatchers.Unconfined) { changes.outdatedFiles.collect { outdated += it } }

        editor.trashCollection("m")
        assertEquals(emptySet(), server.trashedWithImages)
        assertEquals(emptyList(), outdated.toList())
        editor.restoreCollection("m")

        assertNull(editor.trashCollection("m", withImages = true))
        assertEquals(setOf("m"), server.trashedWithImages)
        assertEquals(listOf<Set<String>?>(null), outdated.toList())
    }

    @Test
    fun `images that did not go with it keep their files`() = runTest {
        val outdated = mutableListOf<Set<String>?>()
        backgroundScope.launch(Dispatchers.Unconfined) { changes.outdatedFiles.collect { outdated += it } }
        server.loses = true
        server.doesIt = false

        assertEquals(notDone, editor.trashCollection("m", withImages = true))
        assertEquals(emptyList(), outdated.toList())
    }

    // endregion
}
