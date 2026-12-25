package io.projectmagnest.connect.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the platform delivers the address the browser came back with. It may arrive before any screen exists. */
@Inject
@SingleIn(AppScope::class)
class SignInReturns {

    private val mPending = MutableStateFlow<String?>(null)
    internal val pending: StateFlow<String?> = mPending.asStateFlow()

    /** @param url from outside: any app can send one. Never log it, it holds the one-time code. */
    fun receive(url: String) {
        if (url.substringBefore('?') == AppClient.REDIRECT_URI) mPending.value = url
    }

    internal fun take(): String? = mPending.value.also { mPending.value = null }
}
