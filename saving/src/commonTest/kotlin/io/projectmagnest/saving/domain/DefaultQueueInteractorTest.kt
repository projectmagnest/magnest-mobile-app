package io.projectmagnest.saving.domain

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.owner
import io.projectmagnest.files.FileUrlResolver
import io.projectmagnest.files.FilesConfig
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.saving.domain.choices.RememberedChoices
import io.projectmagnest.saving.domain.choices.SaveRules
import io.projectmagnest.saving.domain.queue.DefaultQueueInteractor
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-IMG-12. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultQueueInteractorTest {

    @Test
    fun `the rules that explain a refusal are those of the current user`() = runTest {
        val auth = FakeAuth()
        val remembered = RememberedChoices(auth, FakeLocalFiles(), Json, backgroundScope)
        remembered.update(requireNotNull(SignedIn.owner)) { copy(rules = Rules) }
        val servers = object : ServerProvider {
            override val current = MutableStateFlow<Server?>(Server("http://192.168.1.20/", "key/1"))
            override suspend fun awaitLoaded() = Unit
        }
        val interactor = DefaultQueueInteractor(FakeQueue(), FileUrlResolver(FilesConfig("api/v1/items/"), servers), auth, remembered)
        val seen = mutableListOf<SaveRules?>()
        backgroundScope.launch { interactor.content.collect { seen += it.rules } }

        runCurrent()
        auth.authState.value = SignedOut
        runCurrent()

        assertEquals(Rules, seen.first())
        assertEquals(null, seen.last())
        assertEquals("http://192.168.1.20/api/v1/items/i1/preview/medium", interactor.previewUrl("i1"))
    }
}
