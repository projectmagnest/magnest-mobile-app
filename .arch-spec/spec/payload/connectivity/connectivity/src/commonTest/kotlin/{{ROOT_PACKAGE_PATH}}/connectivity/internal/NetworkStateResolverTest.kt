package {{ROOT_PACKAGE}}.connectivity.internal

import kotlin.test.Test
import kotlin.test.assertEquals
import {{ROOT_PACKAGE}}.connectivity.NetworkState

/** The full truth table: link × probe answer. */
class NetworkStateResolverTest {

    @Test
    fun `every combination resolves as specified`() {
        val table = listOf(
            Triple(false, null, NetworkState.OFFLINE),
            Triple(false, true, NetworkState.OFFLINE),
            Triple(false, false, NetworkState.OFFLINE),
            Triple(true, null, NetworkState.UNKNOWN),
            Triple(true, true, NetworkState.ONLINE),
            Triple(true, false, NetworkState.SERVER_UNREACHABLE),
        )
        table.forEach { (connected, reachable, expected) ->
            assertEquals(expected, NetworkStateResolver.resolve(connected, reachable), "$connected / $reachable")
        }
    }
}
