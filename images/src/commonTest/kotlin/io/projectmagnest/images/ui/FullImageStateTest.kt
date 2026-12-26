package io.projectmagnest.images.ui

import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-LIB-7 and 13: never an endless loader. */
class FullImageStateTest {

    @Test
    fun `what is shown follows from what could be loaded`() {
        assertEquals(FullImageState.Loading, fullImageState(small = null, large = null))
        assertEquals(FullImageState.Loading, fullImageState(small = false, large = null))
        assertEquals(FullImageState.Loading, fullImageState(small = null, large = false))
        assertEquals(FullImageState.Small, fullImageState(small = true, large = null))
        assertEquals(FullImageState.OnlySmall, fullImageState(small = true, large = false))
        assertEquals(FullImageState.Large, fullImageState(small = null, large = true))
        assertEquals(FullImageState.Large, fullImageState(small = false, large = true))
        assertEquals(FullImageState.Failed, fullImageState(small = false, large = false))
    }
}
