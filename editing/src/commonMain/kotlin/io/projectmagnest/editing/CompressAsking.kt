package io.projectmagnest.editing

import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.CompressionEstimate
import io.projectmagnest.content.EstimateResult
import io.projectmagnest.content.ListFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The question before compressing (CORE-COMP-3). It opens at once and waits for the server's estimate. */
sealed interface CompressQuestion {
    data object Checking : CompressQuestion
    data class Failed(val failure: ListFailure) : CompressQuestion

    /** Without an original among the images there is nothing to confirm. */
    data class Ready(val estimate: CompressionEstimate) : CompressQuestion
}

/** One per ViewModel that offers "Compress". */
class CompressAsking(private val scope: CoroutineScope, private val actions: CompressActions) {

    private val mQuestion = MutableStateFlow<CompressQuestion?>(null)
    val question: StateFlow<CompressQuestion?> = mQuestion.asStateFlow()

    private var ids = emptyList<String>()
    private var checking: Job? = null

    fun ask(ids: List<String>) {
        this.ids = ids
        checking?.cancel()
        mQuestion.value = CompressQuestion.Checking
        checking = scope.launch {
            mQuestion.value = when (val result = actions.estimateCompression(ids)) {
                is EstimateResult.Loaded -> CompressQuestion.Ready(result.estimate)
                is EstimateResult.Failed -> CompressQuestion.Failed(result.failure)
            }
        }
    }

    fun onRetry() {
        if (mQuestion.value is CompressQuestion.Failed) ask(ids)
    }

    fun onDismissed() {
        checking?.cancel()
        mQuestion.value = null
    }

    /** The user agreed. Returns the images to compress, once; `null` when there is nothing to agree to. */
    fun onConfirmed(): List<String>? {
        val ready = mQuestion.value as? CompressQuestion.Ready ?: return null
        mQuestion.value = null
        return ids.takeIf { ready.estimate.toCompress > 0 }
    }
}
