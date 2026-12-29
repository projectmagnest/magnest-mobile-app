package io.projectmagnest.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ContentChangesTest {

    private val changes = ContentChanges()
    private val now get() = changes.state.value

    private fun image(id: String, title: String? = null) = ServerImage(id, 4, 3, Instant.fromEpochSeconds(0), title)

    private fun shown(grid: ImageGrid, vararg ids: String) = now.applyTo(ids.map { image(it) }, grid).map { it.id }

    @Test
    fun `a removed image leaves every grid and one that left a collection only that one`() {
        val hills = ImageGrid.Collection("hills")
        changes.onRemoved(listOf("a"))
        changes.onLeft(hills, listOf("b"))

        assertEquals(listOf("c"), shown(hills, "a", "b", "c"))
        assertEquals(listOf("b", "c"), shown(ImageGrid.Library, "a", "b", "c"))
        changes.onEntered(hills, listOf("b"))
        changes.onRestored(listOf("a"))
        assertEquals(listOf("a", "b", "c"), shown(hills, "a", "b", "c"))
    }

    @Test
    fun `a late answer does not bring back what was removed and a newer one does`() {
        val before = changes.mark()
        changes.onRemoved(listOf("a", "hills"))

        changes.onListed(listOf(image("a")), ImageGrid.Library, before)
        changes.onListed(listOf("hills"), before)
        assertEquals(setOf("a", "hills"), now.gone)

        // Somebody took them out of the trash on the web.
        val after = changes.mark()
        changes.onListed(listOf(image("a")), ImageGrid.Library, after)
        changes.onListed(listOf("hills"), after)
        assertEquals(emptySet(), now.gone)
    }

    @Test
    fun `a late answer does not bring back an image into the collection it left`() {
        val hills = ImageGrid.Collection("hills")
        val before = changes.mark()
        changes.onLeft(hills, listOf("a"))

        changes.onListed(listOf(image("a")), hills, before)
        assertEquals(emptyList(), shown(hills, "a"))
        changes.onListed(listOf(image("a")), ImageGrid.Library, changes.mark())
        assertEquals(emptyList(), shown(hills, "a"), "the library says nothing about the collection")
        changes.onListed(listOf(image("a")), hills, changes.mark())
        assertEquals(listOf("a"), shown(hills, "a"))
    }

    @Test
    fun `a new title is shown until the server lists a newer one`() {
        val before = changes.mark()
        changes.onRetitled("a", "Hut")
        changes.onListed(listOf(image("a", "Old")), ImageGrid.Library, before)
        assertEquals("Hut", now.applyTo(image("a", "Old")).title)

        changes.onListed(listOf(image("a", "From the web")), ImageGrid.Library, changes.mark())
        assertEquals("From the web", now.applyTo(image("a", "Old")).title)

        changes.onRetitled("a", null)
        assertEquals(null, now.applyTo(image("a", "Old")).title)
    }

    @Test
    fun `lists are loaded again after a change of this phone and not when one screen noticed something`() {
        changes.onGone("a")
        assertEquals(0, now.times)

        changes.onRemoved(listOf("b"))
        changes.onChanged()

        assertEquals(2, now.times)
    }

    /** CORE-TRASH-3 and 4. */
    @Test
    fun `what left the trash stays out of its lists until it is thrown away again`() {
        val before = changes.mark()
        changes.onRemoved(listOf("a", "b"))
        changes.onRestored(listOf("a"))
        changes.onErased(listOf("b"))
        assertEquals(setOf("a", "b"), now.outOfTrash)
        assertEquals(setOf("b"), now.gone)

        // An answer from before knows nothing of it.
        changes.onListedInTrash(listOf("a", "b"), before)
        assertEquals(setOf("a", "b"), now.outOfTrash)

        // Thrown away on the web.
        changes.onListedInTrash(listOf("a"), changes.mark())
        assertEquals(setOf("b"), now.outOfTrash)
        changes.onRemoved(listOf("b"))
        assertEquals(emptySet(), now.outOfTrash)
    }

    /** MOB-LIB-14. */
    @Test
    fun `an image that was moved is shown in its new place only`() {
        val peaks = ImageGrid.Section("hills", "peaks")
        val lakes = ImageGrid.Section("hills", "lakes")
        val outside = ImageGrid.OutsideSections("hills")
        fun places() = listOf(peaks, lakes, outside).map { shown(it, "a") }

        changes.onPlaced("hills", mapOf("a" to "lakes"))
        assertEquals(listOf(emptyList(), listOf("a"), emptyList()), places())
        assertEquals(listOf("a"), shown(ImageGrid.Collection("hills"), "a"))
        assertEquals(listOf("a"), shown(ImageGrid.Section("other", "x"), "a"))

        changes.onPlaced("hills", mapOf("a" to null))
        assertEquals(listOf(emptyList(), emptyList(), listOf("a")), places())

        // Moved on the web since.
        changes.onListed(listOf(image("a")), peaks, changes.mark())
        assertEquals(listOf("a"), shown(peaks, "a"))
    }

    @Test
    fun `whoever leaves the collection leaves its sections`() {
        val peaks = ImageGrid.Section("hills", "peaks")
        changes.onTakenOut("hills", listOf("a"))
        assertEquals(emptyList(), shown(peaks, "a"))
        assertEquals(setOf("a"), now.missing(setOf("a", "b"), peaks))

        changes.onAdded("hills", listOf("a"))
        assertEquals(listOf("a"), shown(peaks, "a"))
    }
}
