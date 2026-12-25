package io.projectmagnest.auth.session

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.di.AuthScope
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask

/**
 * The notice about a session that just ended, kept outside any screen and any activity. The host's session extension shows it.
 *
 * A [StartupTask], so it observes from app start: a session that dies while no activity exists still leaves its notice for the
 * next one. Features never react to a dead session themselves; they swallow their `SessionExpired` rung (DATA-18).
 */
@Inject
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class SessionShell internal constructor(
    private val authManager: AuthManager,
    @param:AuthScope private val scope: CoroutineScope,
) : StartupTask {

    private val logTag = logTag()

    val authState: StateFlow<AuthState> get() = authManager.authState

    private val mNotice = MutableStateFlow<SessionNotice?>(null)
    val notice: StateFlow<SessionNotice?> = mNotice.asStateFlow()

    override fun start() {
        scope.launch {
            var previous: AuthState? = null
            authManager.authState.collect { current ->
                // Any other change means a new session or another server: what the previous one left no longer applies.
                mNotice.value = SessionPolicy.noticeFor(previous, current)
                    ?.also { Reporter.info("session ended: $it", where = logTag) }
                previous = current
            }
        }
    }

    /** The user closed the notice, or it timed out. */
    fun dismissNotice() {
        mNotice.value = null
    }
}
