package io.projectmagnest.saving.domain

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.owner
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
        val interactor = DefaultQueueInteractor(FakeQueue(), auth, remembered)
        val seen = mutableListOf<SaveRules?>()
        backgroundScope.launch { interactor.content.collect { seen += it.rules } }

        runCurrent()
        auth.authState.value = SignedOut
        runCurrent()

        assertEquals(Rules, seen.first())
        assertEquals(null, seen.last())
    }
}
