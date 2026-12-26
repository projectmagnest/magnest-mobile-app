package io.projectmagnest.editing

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Selecting several images on a screen with a grid (MOB-LIB-4). */
interface SelectingContract {
    val state: StateFlow<SelectionState>

    /** "Select images" in a menu. */
    fun onStarted()
    fun onToggled(id: String)

    /** These are selected now, and nothing else. */
    fun onSelected(ids: Set<String>)

    /** The X, back, or the user left the screen. What is being changed goes on. */
    fun onEnded()
}

/** The one way to select images; what can be done with them comes from the ViewModel, through [work], or from [ImageSelecting]. */
open class Selecting(private val scope: CoroutineScope, private val savedState: SavedStateHandle) : SelectingContract {

    private val mState = MutableStateFlow(
        savedState.get<Array<String>>(IDS)?.let { SelectionState(it.toSet(), isActive = true) } ?: SelectionState(),
    )
    final override val state: StateFlow<SelectionState> = mState.asStateFlow()

    protected fun change(apply: SelectionState.() -> SelectionState) {
        mState.update(apply)
        val now = mState.value
        // Android has little room for this: a larger selection comes back smaller, and says so by its number.
        savedState[IDS] = if (now.isActive) now.ids.take(MAX_SAVED).toTypedArray() else null
        onChange(now)
    }

    /** To save more than the ids. */
    protected open fun onChange(now: SelectionState) = Unit

    open fun onCanEdit(canEdit: Boolean) = change { copy(canEdit = canEdit) }

    /** These are no longer in the grid. */
    fun drop(gone: Set<String>) {
        val ids = mState.value.ids
        val left = ids - gone
        if (left.size == ids.size) return
        if (left.isEmpty() && mState.value.progress == null) onEnded() else change { copy(ids = left) }
    }

    override fun onStarted() = change { copy(isActive = true) }

    override fun onToggled(id: String) = change {
        if (progress != null) this else copy(ids = if (id in ids) ids - id else ids + id, isActive = true)
    }

    override fun onSelected(ids: Set<String>) = change { if (progress != null) this else copy(ids = ids, isActive = true) }

    override fun onEnded() = change { SelectionState(canEdit = canEdit) }

    /** @param act changes the images and returns those it is done for. The others stay selected. */
    fun work(work: SelectionWork, act: suspend (ids: List<String>, onProgress: (Int) -> Unit) -> Set<String>) {
        if (!mState.value.canAct) return
        val ids = mState.value.ids.toList()
        // Another object for every piece of work: a selection that was begun meanwhile is not touched by an old one.
        var mine = SelectionProgress(work, 0, ids.size)
        change { copy(progress = mine, chooser = null) }
        scope.launch {
            val done = act(ids) { count ->
                val next = mine.copy(done = count)
                // Not from the main thread, and nothing of it is saved.
                mState.update { if (it.progress === mine) it.copy(progress = next) else it }
                mine = next
            }
            change {
                val rest = this.ids - done
                when {
                    progress !== mine -> this
                    done.isNotEmpty() && rest.isEmpty() -> SelectionState(canEdit = canEdit)
                    else -> copy(ids = rest, progress = null)
                }
            }
        }
    }

    private companion object {
        const val IDS = "selected"
        const val MAX_SAVED = 500
    }
}
