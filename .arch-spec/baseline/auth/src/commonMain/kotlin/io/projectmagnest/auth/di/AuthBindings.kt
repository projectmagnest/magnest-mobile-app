package io.projectmagnest.auth.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Multibinds
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import io.projectmagnest.auth.SessionRevoker

/** App-lifetime scope of the session: it must outlive every screen. */
@Qualifier
annotation class AuthScope

@ContributesTo(AppScope::class)
interface AuthBindings {

    /** The app contributes at most one. Without it, sign-out is local only. */
    @Multibinds(allowEmpty = true)
    val sessionRevokers: Set<SessionRevoker>

    @Provides
    @SingleIn(AppScope::class)
    @AuthScope
    fun provideAuthScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
