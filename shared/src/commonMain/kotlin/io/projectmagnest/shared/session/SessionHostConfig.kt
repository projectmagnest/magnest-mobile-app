package io.projectmagnest.shared.session

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import io.projectmagnest.auth.session.EndedSessionBehavior
import io.projectmagnest.connect.ui.api.ConnectRoutes

/**
 * How this app reacts to its session.
 *
 * @param signInRoute the app's own sign-in screen. It is any destination: a form, or a screen that opens the browser.
 * @param onEnded what happens to the screens when the server ends the session.
 * @param launchRoutes destinations that decide themselves where to go next, such as a launch screen. The session never takes the
 *   user away from them.
 */
internal class SessionHostConfig(
    val signInRoute: String,
    val onEnded: EndedSessionBehavior,
    val launchRoutes: Set<String> = emptySet(),
)

/** The app's choice: the library stays, and `HostBanner` offers to sign in again (MOB-CONN-9). The connect screen leaves by itself: after signing in it shows the server and the user first. */
@BindingContainer
@ContributesTo(AppScope::class)
internal object SessionHostBindings {
    @Provides
    fun provideSessionHostConfig(): SessionHostConfig = SessionHostConfig(
        signInRoute = ConnectRoutes.MAIN,
        onEnded = EndedSessionBehavior.KeepContent,
        launchRoutes = setOf(ConnectRoutes.LAUNCH, ConnectRoutes.MAIN, ConnectRoutes.SIGN_IN_AGAIN, ConnectRoutes.HOME_NETWORK),
    )
}
