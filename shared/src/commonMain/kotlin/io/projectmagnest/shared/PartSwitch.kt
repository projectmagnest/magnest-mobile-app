package io.projectmagnest.shared

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** @param toFirst also to the first screen of [part], not only to where the user left it. */
internal data class PartRequest(val part: MainPart, val toFirst: Boolean, val isSent: Boolean = false)

/**
 * What the user tapped in the bar and the `NavHost` has not shown yet. The bar marks the part at once, but the host only goes there when no
 * transition runs: a `NavHost` that is sent back to the screen it is just leaving can stop half-way (navigation 2.10.0), and the screen then
 * stays almost invisible. Of several quick taps only the last one counts.
 */
@Stable
internal class PartSwitch {
    var request: PartRequest? by mutableStateOf(null)
        private set

    /** What the bar shows while the user is in [current]. */
    fun shown(current: MainPart): MainPart = request?.part ?: current

    /** A tap on the part that is already marked leads to its first screen. */
    fun onTap(part: MainPart, current: MainPart) {
        request = PartRequest(part, toFirst = part == shown(current))
    }

    /** Nothing moves now and the user is in [current]. The answer is where to go, once, or `null` for nowhere. */
    fun next(current: MainPart): PartRequest? {
        val wanted = request ?: return null
        if (wanted.isSent) return null
        val isThere = wanted.part == current
        request = if (isThere) null else wanted.copy(isSent = true)
        return wanted.takeUnless { isThere && !wanted.toFirst }
    }

    /** The user is in [current] now. */
    fun onArrived(current: MainPart) {
        if (request?.isSent == true && request?.part == current) request = null
    }
}
