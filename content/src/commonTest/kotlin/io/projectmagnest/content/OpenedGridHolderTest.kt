package io.projectmagnest.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class OpenedGridHolderTest {

    private val holder = OpenedGridHolder()
    private val opened = OpenedGrid(ImageGrid.Unsorted, listOf(ServerImage("a", 3, 4, Instant.fromEpochSeconds(0))))

    @Test
    fun `it is handed over once`() {
        holder.open(opened)

        assertEquals(opened, holder.take(ImageGrid.Unsorted, "a"))
        assertNull(holder.take(ImageGrid.Unsorted, "a"))
    }

    @Test
    fun `another grid or another image gets nothing`() {
        holder.open(opened)
        assertNull(holder.take(ImageGrid.Library, "a"))

        holder.open(opened)
        assertNull(holder.take(ImageGrid.Unsorted, "b"))
    }
}
