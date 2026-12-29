package io.projectmagnest.content.internal

import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.Section
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MOB-IMG-2 without a connection: the sections that were read last. */
@OptIn(ExperimentalCoroutinesApi::class)
class KeptSectionsTest {

    private val alex = SessionOwner("key/1", "alex")
    private val auth = FakeAuth(AuthState.Authenticated("key/1", "alex"))
    private val files = FakeLocalFiles()
    private val changes = ContentChanges()

    /** Every call is a restart of the app: only the files stay. */
    private fun TestScope.kept() =
        KeptSections(auth, changes, files, Json { ignoreUnknownKeys = true }, backgroundScope).also {
            it.start()
            runCurrent()
        }

    private fun section(id: String, collection: String = "m") = Section(id, collection, "Section $id", 3, "i$id")

    @Test
    fun `they are there after a restart in the server's order`() = runTest {
        kept().write(alex, "m", listOf(section("p"), section("l")))
        val restarted = kept()
        assertEquals(listOf(section("p"), section("l")), restarted.of(alex, "m").first())
        assertNull(restarted.of(alex, "other").first(), "nothing is known, which is not the same as none")
    }

    @Test
    fun `a collection without sections is known as such`() = runTest {
        kept().write(alex, "m", emptyList())
        assertEquals(emptyList(), kept().of(alex, "m").first())
    }

    @Test
    fun `the hundred collections read last stay`() = runTest {
        val kept = kept()
        (1..100).forEach { kept.write(alex, "c$it", listOf(section("s", "c$it"))) }
        kept.write(alex, "c1", emptyList())
        kept.write(alex, "new", emptyList())
        assertEquals(emptyList(), kept.of(alex, "c1").first())
        assertNull(kept.of(alex, "c2").first())
    }

    @Test
    fun `what is gone or in the trash is not kept`() = runTest {
        val kept = kept()
        kept.write(alex, "m", listOf(section("p"), section("l")))
        kept.write(alex, "n", listOf(section("x", "n")))
        listOf("p", "il", "n").forEach(changes::onGone)
        runCurrent()
        assertEquals(listOf(section("l").copy(newestImage = null)), kept.of(alex, "m").first())
        assertNull(kept.of(alex, "n").first())
    }

    @Test
    fun `nothing of another user stays and their late answer is not kept`() = runTest {
        val kept = kept()
        kept.write(alex, "m", listOf(section("p")))
        auth.authState.value = AuthState.Authenticated("key/1", "bea")
        runCurrent()
        assertEquals(emptyMap(), files.texts)

        kept.write(alex, "m", listOf(section("p")))
        assertEquals(emptyMap(), files.texts)
    }
}
