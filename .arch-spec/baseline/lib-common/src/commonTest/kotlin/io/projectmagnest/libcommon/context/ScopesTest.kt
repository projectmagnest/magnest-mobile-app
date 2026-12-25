package io.projectmagnest.libcommon.context

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScopesTest {

    private data class DraftScope(val text: String = "") : Scopes.Scope

    private object DraftKey : Scopes.ScopeKey<DraftScope> {
        override val id = "draft"
        override fun create() = DraftScope()
    }

    private val scopes = Scopes()

    @Test
    fun `peek never creates a scope`() {
        assertNull(scopes.peekScope(DraftKey))
        assertFalse(scopes.isOpen(DraftKey))
    }

    @Test
    fun `getOrOpen creates lazily and then returns the same scope`() {
        val first = scopes.getOrOpenScope(DraftKey)
        scopes.updateScope(DraftKey, first.copy(text = "hello"))

        assertEquals("hello", scopes.getOrOpenScope(DraftKey).text)
        assertTrue(scopes.isOpen(DraftKey))
    }

    @Test
    fun `consume hands the scope over exactly once`() {
        scopes.updateScope(DraftKey, DraftScope("handoff"))

        assertEquals("handoff", scopes.consumeScope(DraftKey)?.text)
        assertNull(scopes.consumeScope(DraftKey))
    }

    @Test
    fun `close and closeAll drop scopes`() {
        scopes.updateScope(DraftKey, DraftScope("x"))
        scopes.closeScope(DraftKey)
        assertFalse(scopes.isOpen(DraftKey))

        scopes.updateScope(DraftKey, DraftScope("y"))
        scopes.closeAll()
        assertFalse(scopes.isOpen(DraftKey))
    }

    @Test
    fun `parallel opens of one key all get the same scope`() = runTest {
        val opened = withContext(Dispatchers.Default) {
            List(PARALLEL) { async { scopes.getOrOpenScope(CountedKey) } }.awaitAll()
        }

        assertEquals(1, opened.toSet().size)
    }

    @Test
    fun `parallel consumers get a scope exactly once`() = runTest {
        scopes.updateScope(DraftKey, DraftScope("handoff"))

        val consumed = withContext(Dispatchers.Default) {
            List(PARALLEL) { async { scopes.consumeScope(DraftKey) } }.awaitAll()
        }

        assertEquals(1, consumed.count { it != null })
    }

    /** No `equals`: two instances are never equal, so the test sees whether callers got different ones. */
    private class CountedScope : Scopes.Scope

    private object CountedKey : Scopes.ScopeKey<CountedScope> {
        override val id = "counted"
        override fun create() = CountedScope()
    }

    private companion object {
        const val PARALLEL = 200
    }
}
