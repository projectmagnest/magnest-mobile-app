package io.projectmagnest.shared

import io.projectmagnest.shared.MainPart.Collections
import io.projectmagnest.shared.MainPart.Library
import io.projectmagnest.shared.MainPart.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MOB-LIB-1. */
class PartSwitchTest {

    private val switch = PartSwitch()

    @Test
    fun `a tapped part is marked at once and opened once`() {
        switch.onTap(Collections, current = Library)
        assertEquals(Collections, switch.shown(Library))

        assertEquals(PartRequest(Collections, toFirst = false), switch.next(Library))
        assertNull(switch.next(Library))
        assertEquals(Collections, switch.shown(Library))

        switch.onArrived(Collections)
        assertNull(switch.request)
        assertEquals(Collections, switch.shown(Collections))
    }

    @Test
    fun `of quick taps only the last one counts`() {
        switch.onTap(Collections, current = Library)
        switch.onTap(Settings, current = Library)
        assertEquals(Settings, switch.next(Library)?.part)
    }

    @Test
    fun `going back to the current part while waiting leads nowhere`() {
        switch.onTap(Collections, current = Library)
        switch.onTap(Library, current = Library)
        assertNull(switch.next(Library))
        assertNull(switch.request)
        assertEquals(Library, switch.shown(Library))
    }

    @Test
    fun `a tap on the marked part leads to its first screen`() {
        switch.onTap(Collections, current = Collections)
        assertEquals(PartRequest(Collections, toFirst = true), switch.next(Collections))
        assertNull(switch.request)

        switch.onTap(Collections, current = Library)
        switch.onTap(Collections, current = Library)
        assertEquals(PartRequest(Collections, toFirst = true), switch.next(Library))
    }

    @Test
    fun `a tap during a change that was already sent waits for the next screen`() {
        switch.onTap(Collections, current = Library)
        switch.next(Library)
        switch.onTap(Library, current = Library)
        switch.onArrived(Collections)
        assertEquals(Library, switch.shown(Collections))
        assertEquals(PartRequest(Library, toFirst = false), switch.next(Collections))
    }
}
