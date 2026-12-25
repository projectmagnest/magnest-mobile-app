package io.projectmagnest.images

import io.projectmagnest.network.server.Server
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class ImageKeyTest {

    @Test
    fun `one server under two addresses shares its images`() {
        val home = imageKey(Server("http://192.0.2.7:8080/app/", id = "s1"), "http://192.0.2.7:8080/app/files/a.jpg?w=200")
        val remote = imageKey(Server("https://photos.test/", id = "s1"), "https://photos.test/files/a.jpg?w=200")

        assertEquals(home, remote)
    }

    @Test
    fun `two servers at the same address do not`() {
        val url = "https://photos.test/files/a.jpg"

        assertNotEquals(imageKey(Server("https://photos.test/", id = "s1"), url), imageKey(Server("https://photos.test/", id = "s2"), url))
    }

    @Test
    fun `an image from elsewhere keeps its own key`() {
        val server = Server("https://photos.test/")

        assertNull(imageKey(server, "https://cdn.test/a.jpg"))
        assertNull(imageKey(server, "https://photos.test.evil.test/a.jpg"))
    }
}
