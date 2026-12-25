package io.projectmagnest.files.local

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import io.projectmagnest.coretesting.TestDispatcherProvider
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class NoBackupFilesTest {

    private val folder = Path(SystemTemporaryDirectory, "magnest-test-${Random.nextLong()}")

    private fun TestScope.files() = NoBackupFiles(
        object : NoBackupFolder {
            override val path = folder
        },
        TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
    )

    @AfterTest
    fun cleanUp() {
        listOf("a.json", "b.json").forEach { SystemFileSystem.delete(Path(folder, "library", it), mustExist = false) }
        listOf(Path(folder, "library"), folder).forEach { SystemFileSystem.delete(it, mustExist = false) }
    }

    @Test
    fun `nothing is there at first`() = runTest {
        assertNull(files().read("library", "a.json"))
        assertEquals(emptyList(), files().names("library"))
        files().delete("library", "a.json")
    }

    @Test
    fun `a file is replaced as a whole and leaves no other file behind`() = runTest {
        files().write("library", "a.json", "a longer first text")
        files().write("library", "a.json", "short ✓")

        assertEquals("short ✓", files().read("library", "a.json"))
        assertEquals(listOf("a.json"), files().names("library"))
    }

    @Test
    fun `only the named file is deleted`() = runTest {
        files().write("library", "a.json", "a")
        files().write("library", "b.json", "b")

        files().delete("library", "a.json")

        assertEquals(listOf("b.json"), files().names("library"))
    }
}
