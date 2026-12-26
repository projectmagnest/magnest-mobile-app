package io.projectmagnest.files

import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.network.server.FixedServerProvider
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileUrlResolverTest {

    private fun resolver(config: FilesConfig = FilesConfig(), baseUrl: String = "https://h.test/") =
        FileUrlResolver(config, FixedServerProvider(Server(baseUrl)))

    @Test
    fun `joins the server's base path and the files path and the name`() {
        assertEquals("https://h.test/app/v1/files/u42-mini.jpg", resolver(baseUrl = "https://h.test/app/").fileUrl("u42-mini.jpg"))
    }

    @Test
    fun `tolerates missing or doubled slashes on every side`() {
        val expected = "https://cdn.test/media/a.jpg"
        assertEquals(expected, resolver(FilesConfig("media") { "https://cdn.test" }).fileUrl("a.jpg"))
        assertEquals(expected, resolver(FilesConfig("/media/") { "https://cdn.test/" }).fileUrl("/a.jpg"))
    }

    @Test
    fun `encodes characters that are not safe in a path but keeps nested folders`() {
        assertEquals("https://h.test/v1/files/team%20photos/a%2Bb.jpg", resolver().fileUrl("team photos/a+b.jpg"))
    }

    @Test
    fun `without a name or a server there is no address`() {
        assertNull(resolver().fileUrl(null))
        assertNull(resolver().fileUrl(""))
        assertNull(resolver().fileUrl("   "))
        val noServer = object : ServerProvider {
            override val current = MutableStateFlow<Server?>(null)
        }
        assertNull(FileUrlResolver(FilesConfig(), noServer).fileUrl("a.jpg"))
    }

    @Test
    fun `the address follows a server switch`() {
        val servers = object : ServerProvider {
            override val current = MutableStateFlow<Server?>(Server("https://old.test/"))
        }
        val resolver = FileUrlResolver(FilesConfig(), servers)

        servers.current.value = Server("https://new.test/")

        assertEquals("https://new.test/v1/files/a.jpg", resolver.fileUrl("a.jpg"))
    }

    @Test
    fun `other files lie below the same address`() {
        assertEquals("https://h.test/app/api/a%20b/c", resolver(baseUrl = "https://h.test/app/").serverUrl("api/a b/c"))
    }
}
