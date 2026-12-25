package io.projectmagnest.libcommon.lifecycle

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import io.projectmagnest.libcommon.startup.StartupTask

/**
 * Backed by [ProcessLifecycleOwner] (`ON_START` / `ON_STOP` of the whole process, debounced by the system
 * across rotations and activity hand-offs — a rotation is not a background trip).
 *
 * A [StartupTask], so it observes from process start; no screen is ever what first creates it.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<AppForegroundWatch>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class AndroidAppForegroundWatch internal constructor() :
    AppForegroundWatch,
    StartupTask,
    DefaultLifecycleObserver {

    private val state = MutableStateFlow(false)
    override val isForeground: StateFlow<Boolean> = state.asStateFlow()

    override fun start() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        state.value = true
    }

    override fun onStop(owner: LifecycleOwner) {
        state.value = false
    }
}
