package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * What the user sees while typing. The ViewModel owns the text, but it comes back a moment later: whoever types faster than that would
 * have letters overwritten by an older version of their own text. So the field shows what was typed at once, and tells its own echo
 * from a text that somebody else set.
 */
@Stable
internal class TypedText(initial: String) {

    var field by mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
        private set

    /** Reported and not come back yet, the oldest first. */
    private val underway = ArrayDeque<String>()

    fun onTyped(typed: TextFieldValue, report: (String) -> Unit) {
        val isChanged = typed.text != field.text
        field = typed
        if (!isChanged) return
        underway.addLast(typed.text)
        report(typed.text)
    }

    /** The owner's text is [value] now. */
    fun onValue(value: String) {
        val echo = underway.indexOf(value)
        when {
            value == field.text -> underway.clear()
            echo >= 0 -> repeat(echo + 1) { underway.removeFirst() }
            else -> settle(value)
        }
    }

    /** Nothing is underway any more: the owner has the last word, also when it did not take what was typed. */
    fun settle(value: String) {
        underway.clear()
        if (value != field.text) field = TextFieldValue(value, TextRange(value.length))
    }

    companion object {
        /** After so much quiet nothing is underway any more. */
        const val QUIET_MILLIS = 1_000L
    }
}
