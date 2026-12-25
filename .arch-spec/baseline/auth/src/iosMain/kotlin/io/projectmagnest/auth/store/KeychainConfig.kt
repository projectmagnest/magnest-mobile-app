package io.projectmagnest.auth.store

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides

/**
 * Who may read the stored session on iOS. With both values `null` it is the app alone.
 *
 * An app extension (a share extension) is a separate program: to read the session it needs the same [accessGroup] in its
 * entitlements, and the same [defaultsSuite] (an App Group), because the marker of [KeychainSecureStore] must be seen by both.
 */
class KeychainConfig(val accessGroup: String? = null, val defaultsSuite: String? = null)

@BindingContainer
@ContributesTo(AppScope::class)
object KeychainBindings {
    @Provides
    fun provideKeychainConfig(): KeychainConfig = KeychainConfig()
}
