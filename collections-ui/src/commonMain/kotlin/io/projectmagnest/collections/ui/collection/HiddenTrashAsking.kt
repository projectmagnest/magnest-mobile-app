package io.projectmagnest.collections.ui.collection

import io.projectmagnest.content.HiddenTrash
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.TrashCheck
import io.projectmagnest.content.TrashCheckResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is known about the images of a hidden collection. */
sealed interface HiddenTrashCheck {
    data object Checking : HiddenTrashCheck

    /** @param isAllowed `false`: this phone was connected without the permission. */
    data class Failed(val isAllowed: Boolean = true) : HiddenTrashCheck
    data class Ready(val numbers: TrashCheck) : HiddenTrashCheck
}

/** @param withImages the images that are only in this collection go to the trash, too. */
data class HiddenTrashQuestion(
    val collection: NamedCollection,
    val check: HiddenTrashCheck = HiddenTrashCheck.Checking,
    val withImages: Boolean = false,
)

/** What the user can do with the open question. */
interface HiddenTrashIntents {
    fun onTrashWithImages(withImages: Boolean)
    fun onTrashCheckRetry()
    fun onTrashConfirmed()
    fun onTrashDismissed()
}

/**
 * The question before a hidden collection goes to the trash (CORE-HID-6): images that are only in it would appear in the library. It opens at
 * once and waits for the server's numbers; without them nothing can be confirmed.
 */
class HiddenTrashAsking(
    private val scope: CoroutineScope,
    private val check: suspend (id: String) -> TrashCheckResult,
    private val onConfirmed: (NamedCollection, HiddenTrash) -> Unit,
) : HiddenTrashIntents {

    private val mQuestion = MutableStateFlow<HiddenTrashQuestion?>(null)
    val question: StateFlow<HiddenTrashQuestion?> = mQuestion.asStateFlow()

    private var checking: Job? = null

    fun ask(collection: NamedCollection) {
        checking?.cancel()
        mQuestion.value = HiddenTrashQuestion(collection)
        checking = scope.launch {
            when (val result = check(collection.id)) {
                is TrashCheckResult.Loaded -> mQuestion.update { it?.copy(check = HiddenTrashCheck.Ready(result.check)) }
                is TrashCheckResult.Failed -> when (result.failure) {
                    // The page says that it does not exist any more, and the host leads away from an ended session.
                    ListFailure.Gone, ListFailure.SessionExpired -> mQuestion.value = null
                    else -> {
                        val failed = HiddenTrashCheck.Failed(isAllowed = result.failure != ListFailure.NotAllowed)
                        mQuestion.update { it?.copy(check = failed) }
                    }
                }
            }
        }
    }

    override fun onTrashWithImages(withImages: Boolean) = mQuestion.update { it?.copy(withImages = withImages) }

    override fun onTrashCheckRetry() {
        val question = mQuestion.value ?: return
        if (question.check is HiddenTrashCheck.Failed) ask(question.collection)
    }

    override fun onTrashConfirmed() {
        val question = mQuestion.value ?: return
        val numbers = (question.check as? HiddenTrashCheck.Ready)?.numbers ?: return
        mQuestion.value = null
        onConfirmed(question.collection, HiddenTrash(numbers, question.withImages && numbers.onlyHere > 0))
    }

    override fun onTrashDismissed() {
        checking?.cancel()
        mQuestion.value = null
    }
}
