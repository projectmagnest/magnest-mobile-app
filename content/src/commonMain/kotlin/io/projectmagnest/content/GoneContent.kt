package io.projectmagnest.content

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Images and collections that the server no longer has, although a list on the phone still shows them: they were deleted elsewhere, and one
 * screen noticed. Every list leaves them out, without loading again.
 */
@Inject
@SingleIn(AppScope::class)
class GoneContent {
    private val mIds = MutableStateFlow(emptySet<String>())
    val ids: StateFlow<Set<String>> = mIds.asStateFlow()

    fun report(id: String) = mIds.update { it + id }

    /** The server lists them (again): they may have been taken out of the trash. */
    fun onListed(ids: Collection<String>) = mIds.update { it - ids.toSet() }
}
