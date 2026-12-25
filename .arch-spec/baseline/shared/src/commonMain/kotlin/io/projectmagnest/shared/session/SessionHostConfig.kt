package io.projectmagnest.shared.session

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import io.projectmagnest.auth.session.EndedSessionBehavior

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

/** The app's choice. Replace [PlaceholderSignInFeature] by the real sign-in feature here and in `registerFeatures`. */
@BindingContainer
@ContributesTo(AppScope::class)
internal object SessionHostBindings {
    @Provides
    fun provideSessionHostConfig(): SessionHostConfig = SessionHostConfig(
        signInRoute = PlaceholderSignInFeature.ROUTE,
        onEnded = EndedSessionBehavior.GoToSignIn,
    )
}
