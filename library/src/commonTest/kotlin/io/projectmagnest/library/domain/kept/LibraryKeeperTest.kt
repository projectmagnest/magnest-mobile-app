package io.projectmagnest.library.domain.kept

import kotlin.test.assertTrue
import kotlin.test.assertFalse
import io.projectmagnest.content.LibraryDoubt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.files.FileUrlResolver
import io.projectmagnest.files.FilesConfig
import io.projectmagnest.library.domain.Alex
import io.projectmagnest.library.domain.Bea
import io.projectmagnest.library.domain.FakeAuth
import io.projectmagnest.library.domain.FakeKeptImages
import io.projectmagnest.library.domain.FakeImageLists
import io.projectmagnest.library.domain.FakeLocalFiles
import io.projectmagnest.library.domain.FakeServers
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.library.domain.ended
import io.projectmagnest.library.domain.image
import io.projectmagnest.library.domain.signedIn
import io.projectmagnest.library.domain.signedOut
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-LIB-13: the newest 300 entries and their previews stay on the phone. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryKeeperTest {

    private val auth = FakeAuth()
    private val lists = FakeImageLists(total = 1000)
    private val images = FakeKeptImages()
    private val changes = ContentChanges()
    private val kept = KeptLibrary(FakeLocalFiles(), Json)
    private val doubt = LibraryDoubt(auth, changes, FakeLocalFiles(), Json)

    private fun TestScope.keeper() = LibraryKeeper(
        auth,
        lists,
        kept,
        images,
        changes,
        doubt,
        FileUrlResolver(FilesConfig("api/v1/items/"), FakeServers()),
        backgroundScope,
    ).also {
        it.start()
        runCurrent()
    }

    private suspend fun keptBy(owner: SessionOwner) = kept.images(owner).first()

    @Test
    fun `the newest 300 are kept with their previews`() = runTest {
        auth.authState.value = Alex.signedIn()
        val keeper = keeper()
        assertEquals(emptyList(), lists.cursors)

        keeper.renew()
        runCurrent()

        assertEquals(listOf(null, "100", "200"), lists.cursors)
        assertEquals(List(300, ::image), keptBy(Alex))
        assertEquals(300, images.kept.size)
        assertEquals("http://192.168.1.20/api/v1/items/i0/preview/small", images.kept.first())
    }

    @Test
    fun `an image that was deleted on the server is no longer kept`() = runTest {
        auth.authState.value = Alex.signedIn()
        kept.write(Alex, List(3, ::image))
        lists.total = 2

        keeper().renew()
        runCurrent()

        assertEquals(List(2, ::image), keptBy(Alex))
    }

    @Test
    fun `an image that a screen found deleted is no longer kept`() = runTest {
        auth.authState.value = Alex.signedIn()
        kept.write(Alex, List(3, ::image))
        keeper()

        changes.onGone("i1")
        runCurrent()

        assertEquals(listOf(image(0), image(2)), keptBy(Alex))
    }

    /** MOB-LIB-12. */
    @Test
    fun `an image in the trash leaves the phone with its previews and an older answer does not bring it back`() = runTest {
        auth.authState.value = Alex.signedIn()
        kept.write(Alex, List(3, ::image))
        val keeper = keeper()
        lists.total = 3
        changes.onRemoved(listOf("i1"))
        runCurrent()
        assertEquals(listOf("small", "medium").map { "http://192.168.1.20/api/v1/items/i1/preview/$it" }, images.removed)

        keeper.renew()
        runCurrent()
        assertEquals(listOf(image(0), image(2)), keptBy(Alex))
        assertEquals(2, images.kept.size)

        changes.onRestored(listOf("i1"))
        keeper.renew()
        runCurrent()
        assertEquals(List(3, ::image), keptBy(Alex))
    }

    @Test
    fun `a renewal that breaks off keeps the older list and the first one keeps what it has`() = runTest {
        auth.authState.value = Alex.signedIn()
        lists.failsAt = "100"
        val keeper = keeper()

        keeper.renew()
        runCurrent()
        assertEquals(List(100, ::image), keptBy(Alex))

        kept.write(Alex, List(300, ::image))
        keeper.renew()
        runCurrent()
        assertEquals(List(300, ::image), keptBy(Alex))
        assertEquals(emptyList(), images.kept)
    }

    @Test
    fun `a session that ended keeps the library`() = runTest {
        kept.write(Alex, listOf(image(0)))
        keeper()
        assertEquals(listOf(image(0)), keptBy(Alex))

        listOf(Alex.signedIn(), Alex.ended(), Alex.signedIn()).forEach {
            auth.authState.value = it
            runCurrent()
        }

        assertEquals(listOf(image(0)), keptBy(Alex))
        assertEquals(0, images.cleared)
    }

    @Test
    fun `signing out and another user delete the library and the images`() = runTest {
        keeper()
        listOf(Alex.signedOut(), Bea.signedIn()).forEachIndexed { index, state ->
            auth.authState.value = Alex.signedIn()
            runCurrent()
            kept.write(Alex, listOf(image(0)))

            auth.authState.value = state
            runCurrent()

            assertEquals(emptyList(), keptBy(Alex))
            assertEquals(index + 1, images.cleared)
        }
    }

    private suspend fun hide(meanwhile: suspend () -> Unit = {}) = doubt.during(isCertain = true, isUndone = { false }) { meanwhile() }

    /** MOB-LIB-15. */
    @Test
    fun `after hiding the first new page is kept at once and ends the doubt`() = runTest {
        auth.authState.value = Alex.signedIn()
        val keeper = keeper()
        kept.write(Alex, List(300, ::image))
        hide()
        lists.failsAt = "100"

        keeper.renew()
        runCurrent()

        assertEquals(List(100, ::image), keptBy(Alex))
        assertFalse(doubt.isOpen(Alex).first())
    }

    @Test
    fun `without an answer the doubt stays`() = runTest {
        auth.authState.value = Alex.signedIn()
        val keeper = keeper()
        kept.write(Alex, List(3, ::image))
        lists.failsAt = null
        hide {
            keeper.renew()
            runCurrent()
        }
        keeper.renew()
        runCurrent()

        assertTrue(doubt.isOpen(Alex).first())
    }

    @Test
    fun `signing out deletes the doubt as well`() = runTest {
        auth.authState.value = Alex.signedIn()
        keeper()
        hide()
        auth.authState.value = Alex.signedOut()
        runCurrent()
        assertFalse(doubt.isOpen(Alex).first())
    }
}
