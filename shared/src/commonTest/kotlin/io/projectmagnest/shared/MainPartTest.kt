package io.projectmagnest.shared

import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.home.ui.api.HomeRoutes
import io.projectmagnest.library.ui.api.LibraryRoutes
import io.projectmagnest.saving.ui.api.SavingRoutes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MOB-LIB-1. */
class MainPartTest {

    @Test
    fun `the bar stays inside a collection and marks its part`() {
        assertEquals(MainPart.Home, MainPart.of(HomeRoutes.MAIN))
        assertEquals(MainPart.Library, MainPart.of(LibraryRoutes.MAIN))
        listOf(CollectionsRoutes.MAIN, CollectionsRoutes.COLLECTION, CollectionsRoutes.SECTION, CollectionsRoutes.UNSORTED).forEach {
            assertEquals(MainPart.Collections, MainPart.of(it))
        }
        assertNull(MainPart.of(SavingRoutes.QUEUE))
        assertNull(MainPart.of(null))
    }
}
