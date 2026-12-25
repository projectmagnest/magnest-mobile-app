package io.projectmagnest.libui.base

import androidx.lifecycle.ViewModel
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag

/**
 * Base class for every ViewModel: a ready [logTag] for `Reporter` calls and a log line on teardown.
 *
 * Deliberately thin — no state or event machinery lives here. Each screen states its own surface in an
 * `XViewModelContract` (uiState + uiCallbacks + intents), which keeps the pattern visible at every call site
 * instead of hidden in a base class.
 */
open class BaseViewModel : ViewModel() {

    protected val logTag: String = logTag()

    // No `super.onCleared()`: ViewModel's is empty (lint EmptySuperCall). Subclasses that override this call super,
    // so the teardown line is still logged.
    override fun onCleared() {
        Reporter.debug("onCleared", where = logTag)
    }
}
