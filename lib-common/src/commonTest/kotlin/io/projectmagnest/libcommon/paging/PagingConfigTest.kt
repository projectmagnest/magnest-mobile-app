package io.projectmagnest.libcommon.paging

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PagingConfigTest {

    @Test
    fun `values that cannot work are rejected`() {
        assertFailsWith<IllegalArgumentException> { PagingConfig(pageSize = 0) }
        assertFailsWith<IllegalArgumentException> { PagingConfig(prefetchDistance = -1) }
    }

    @Test
    fun `a zero prefetch distance is legal - append only at the very last row`() {
        assertEquals(0, PagingConfig(prefetchDistance = 0).prefetchDistance)
    }
}
