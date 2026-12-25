package io.projectmagnest.connect.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import io.projectmagnest.auth.store.SecureStore
import io.projectmagnest.server.HomeNetworkAccess
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-CONN-4: the app asks for the home network only once. */
class DefaultHomeNetworkInteractorTest {

    private val phone = object : HomeNetworkAccess {
        /** What the settings say; the app sees it after a refresh. */
        var setting = false
        override val isAllowed = MutableStateFlow(false)
        override fun refresh() {
            isAllowed.value = setting
        }
    }

    private val disk = object : SecureStore {
        val entries = mutableMapOf<String, String>()
        override suspend fun read(key: String) = entries[key]
        override suspend fun write(key: String, value: String) {
            entries[key] = value
        }
        override suspend fun delete(key: String) {
            entries.remove(key)
        }
    }

    private fun interactor() = DefaultHomeNetworkInteractor(phone, disk)

    @Test
    fun `an answer is remembered over a restart`() = runTest {
        assertEquals(HomeNetworkState.NotAsked, interactor().state())

        interactor().onAnswered()

        assertEquals(HomeNetworkState.Refused, interactor().state())
    }

    @Test
    fun `a change in the settings counts`() = runTest {
        interactor().onAnswered()
        phone.setting = true

        assertEquals(HomeNetworkState.Allowed, interactor().state())
    }
}
