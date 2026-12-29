package io.projectmagnest.saving.domain

import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.launch
import io.projectmagnest.saving.domain.choices.SaveSections
import io.projectmagnest.saving.domain.choices.SaveSection
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.Section
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.saving.domain.choices.RememberedChoices
import io.projectmagnest.saving.domain.choices.SaveChoices
import io.projectmagnest.saving.domain.choices.SaveCollection
import io.projectmagnest.saving.domain.choices.SaveServer
import io.projectmagnest.saving.domain.draft.DraftImage
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.uploadqueue.NewBatch
import io.projectmagnest.uploadqueue.NewUpload
import io.projectmagnest.uploadqueue.SaveQuality
import io.projectmagnest.uploadqueue.UploadTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** MOB-IMG-1, 2, 3, 8 and 10. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSavingInteractorTest {

    private val auth = FakeAuth()
    private val files = FakeLocalFiles()
    private val service = FakeChoicesService()
    private val editor = FakeCollectionEditor()
    private val sections = FakeSectionLists()
    private val session = FakeSession()
    private val queue = FakeQueue()
    private val server = FakeServerManager()
    private val image = LocalImage(ImageFormat.PNG, 5, 4, 3, isAnimated = false)

    /** Every call is a restart of the app: only the files stay. */
    private fun TestScope.interactor(): DefaultSavingInteractor {
        val remembered = RememberedChoices(auth, files, Json { ignoreUnknownKeys = true }, backgroundScope).apply { start() }
        return DefaultSavingInteractor(
            auth, FakeDrafts(), remembered, service, editor, sections, session, queue,
            NotificationQuestion(
                files,
            ),
            server,
        )
    }

    // region connected

    @Test
    fun `without a server or a user there is nobody to save for`() = runTest {
        listOf(null, "key/1").forEach { id ->
            auth.authState.value = AuthState.Unauthenticated(id, AuthState.Reason.NO_SESSION)
            assertFalse(interactor().isConnected())
        }
        auth.authState.value = SignedOut
        assertFalse(interactor().isConnected())
    }

    @Test
    fun `a signed-in user and one whose session ended can save`() = runTest {
        assertTrue(interactor().isConnected())
        auth.authState.value = Ended
        assertTrue(interactor().isConnected())
    }

    @Test
    fun `it waits until the stored session is read`() = runTest {
        auth.authState.value = AuthState.Initializing
        val answer = async { interactor().isConnected() }
        runCurrent()
        assertFalse(answer.isCompleted)

        auth.authState.value = SignedIn

        assertTrue(answer.await())
    }

    @Test
    fun `an ended session counts more than a server that answers`() = runTest {
        val interactor = interactor()
        assertEquals(SaveServer.UNKNOWN, interactor.server.first())
        server.connection.value = ServerConnection.Unreachable(offline = true, attempts = emptyList())
        assertEquals(SaveServer.UNREACHABLE, interactor.server.first())
        auth.authState.value = Ended
        assertEquals(SaveServer.SIGNED_OUT, interactor.server.first())
    }

    // endregion

    // region choices

    @Test
    fun `without a connection the remembered collections are there`() = runTest {
        assertTrue(interactor().refresh())
        service.collections = null
        service.rules = null

        val restarted = interactor()
        assertFalse(restarted.refresh())

        assertEquals(SaveChoices(listOf(Mountains, Skies), Rules), restarted.choices.first())
    }

    @Test
    fun `the very first time it is unsorted and compressed`() = runTest {
        val choices = interactor().choices.first()

        assertEquals(null, choices.lastCollectionId)
        assertEquals(SaveQuality.COMPRESSED, choices.lastQuality)
    }

    @Test
    fun `the last choice is remembered`() = runTest {
        interactor().save("d", listOf(DraftImage(Path("/drafts/d/0"), null, image)), Skies, null, SaveQuality.ORIGINAL)

        val choices = interactor().choices.first()

        assertEquals("s", choices.lastCollectionId)
        assertEquals(SaveQuality.ORIGINAL, choices.lastQuality)
    }

    @Test
    fun `another user finds nothing and what was kept is deleted`() = runTest {
        interactor().refresh()
        assertEquals(1, files.files.size)

        auth.authState.value = AuthState.Authenticated("key/1", "bea")
        val interactor = interactor()
        runCurrent()

        assertEquals(emptyMap(), files.files)
        assertEquals(SaveChoices(), interactor.choices.first())
    }

    @Test
    fun `signing out deletes the names of the collections but an ended session keeps them`() = runTest {
        interactor().refresh()
        auth.authState.value = Ended
        runCurrent()
        assertEquals(1, files.files.size)

        auth.authState.value = SignedOut
        runCurrent()

        assertEquals(emptyMap(), files.files)
    }

    @Test
    fun `a new collection is in the list at once`() = runTest {
        val interactor = interactor()
        interactor.refresh()
        val new = SaveCollection("n", "New")
        editor.created = SaveCollectionResult.Saved(CollectionEntry.Collection(new.id, new.name, null, 0, emptyList()))

        interactor.createCollection("  New ")

        assertEquals(listOf("  New "), editor.names)
        assertEquals(listOf(new, Mountains, Skies), interactor.choices.first().collections)
    }

    @Test
    fun `a name that is taken changes nothing`() = runTest {
        val interactor = interactor()
        interactor.refresh()
        editor.created = SaveCollectionResult.BadName(NameProblem.TAKEN)

        interactor.createCollection("mountains")

        assertEquals(listOf(Mountains, Skies), interactor.choices.first().collections)
    }

    private fun peaks(name: String = "Peaks") = Section("p", "m", name, 3, null)

    @Test
    fun `sections are remembered first and then as the server says`() = runTest {
        server.connection.value = Reached
        sections.kept.value = listOf(peaks("Peak"))
        sections.answer = SectionsResult.Loaded(listOf(peaks()))

        val seen = mutableListOf<SaveSections>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { interactor().sections("m").collect { seen += it } }

        assertEquals(
            listOf(
                SaveSections(listOf(SaveSection("p", "Peak")), isCurrent = false),
                SaveSections(listOf(SaveSection("p", "Peaks")), isCurrent = true),
            ),
            seen,
        )
    }

    @Test
    fun `without a connection the remembered sections are there and nobody is asked`() = runTest {
        server.connection.value = ServerConnection.Unreachable(offline = true, attempts = emptyList())
        sections.kept.value = listOf(peaks())

        assertEquals(SaveSections(listOf(SaveSection("p", "Peaks")), isCurrent = false), interactor().sections("m").first())
        assertEquals(0, sections.requests)
    }

    @Test
    fun `an older server is not asked for sections`() = runTest {
        session.knowsSections.value = false
        server.connection.value = Reached

        assertEquals(SaveSections(emptyList(), isCurrent = true), interactor().sections("m").first())
        assertEquals(0, sections.requests)
    }

    // endregion

    // region save

    @Test
    fun `the section goes along and is not remembered`() = runTest {
        val interactor = interactor()
        val images = listOf(DraftImage(Path("/drafts/d/0"), null, image))

        interactor.save("d", images, Mountains, SaveSection("p", "Peaks"), SaveQuality.COMPRESSED)

        assertEquals(UploadTarget("m", "Mountains", "p", "Peaks"), queue.added.single().second.target)
        assertFalse(files.files.values.any { "Peaks" in it })
    }

    @Test
    fun `save hands everything to the queue for the current user`() = runTest {
        val draft = DraftImage(Path("/drafts/d/2"), "Shot.png", image, Screenshot("Instagram"), crop = CropRect(1, 0, 2, 2))

        assertTrue(interactor().save("d", listOf(draft), Mountains, null, SaveQuality.COMPRESSED))

        val expected = NewBatch(
            SessionOwner("key/1", "alex"),
            UploadTarget("m", "Mountains"),
            SaveQuality.COMPRESSED,
            listOf(NewUpload("2", image, "Shot.png", Screenshot("Instagram"), CropRect(1, 0, 2, 2))),
        )
        assertEquals(listOf("/drafts/d" to expected), queue.added)
    }

    @Test
    fun `without room on the phone nothing is saved or remembered`() = runTest {
        queue.hasRoom = false
        val interactor = interactor()

        assertFalse(interactor.save("d", listOf(DraftImage(Path("/drafts/d/0"), null, image)), Mountains, null, SaveQuality.ORIGINAL))

        assertEquals(null, interactor.choices.first().lastCollectionId)
    }

    @Test
    fun `after signing out nothing can be saved`() = runTest {
        auth.authState.value = SignedOut

        assertFalse(interactor().save("d", listOf(DraftImage(Path("/drafts/d/0"), null, image)), null, null, SaveQuality.ORIGINAL))
        assertEquals(emptyList(), queue.added)
    }

    // endregion

    /** MOB-IMG-13: the phone's question comes once, whatever the answer was. */
    @Test
    fun `the user is asked about notifications only once`() = runTest {
        assertEquals(true, interactor().shouldAskForNotifications())
        assertEquals(false, interactor().shouldAskForNotifications())
    }
}
