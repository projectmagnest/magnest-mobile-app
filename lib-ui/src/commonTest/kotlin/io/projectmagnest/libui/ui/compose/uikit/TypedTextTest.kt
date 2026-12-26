package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals

class TypedTextTest {

    private val reported = mutableListOf<String>()
    private val typed = TypedText("")

    private fun type(text: String) = typed.onTyped(TextFieldValue(text, TextRange(text.length)), reported::add)

    @Test
    fun `an older version of the own text does not overwrite what was typed since`() {
        listOf("F", "Fr", "Fro", "From").forEach(::type)
        typed.onValue("F")
        typed.onValue("Fro")

        assertEquals("From", typed.field.text)
        assertEquals(TextRange(4), typed.field.selection)
        assertEquals(listOf("F", "Fr", "Fro", "From"), reported)
    }

    @Test
    fun `a text somebody else set is shown`() {
        type("Mine")
        typed.onValue("Mine")
        typed.onValue("Theirs")
        assertEquals("Theirs", typed.field.text)

        typed.onValue("")
        assertEquals("", typed.field.text)
    }

    @Test
    fun `typing back to an earlier text is not taken for an echo later`() {
        listOf("a", "ab", "a").forEach(::type)
        typed.onValue("a")
        typed.onValue("ab")

        assertEquals("ab", typed.field.text, "nothing was underway any more")
    }

    @Test
    fun `what the owner did not take goes away`() {
        type("too much")
        typed.settle("")

        assertEquals("", typed.field.text)
    }

    @Test
    fun `moving the cursor is no change`() {
        type("From")
        typed.onTyped(TextFieldValue("From", TextRange(1)), reported::add)
        typed.onValue("From")

        assertEquals(1, reported.size)
        assertEquals(TextRange(1), typed.field.selection)
    }
}
