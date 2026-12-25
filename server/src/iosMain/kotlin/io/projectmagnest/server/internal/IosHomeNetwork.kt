package io.projectmagnest.server.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.server.HomeNetworkAccess

/** iOS asks by itself at the first connection and does not tell the app the answer. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class IosHomeNetworkAccess internal constructor() : HomeNetworkAccess {
    override val isAllowed: StateFlow<Boolean> = MutableStateFlow(true)
    override fun refresh() = Unit
}

/** Never asked: access counts as allowed. */
@Inject
@ContributesBinding(AppScope::class)
class UnavailableNameLookup internal constructor() : NameLookup {
    override suspend fun ipsOf(host: String): List<String> = emptyList()
}
