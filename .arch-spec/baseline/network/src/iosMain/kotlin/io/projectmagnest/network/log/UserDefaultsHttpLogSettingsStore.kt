package io.projectmagnest.network.log

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext
import platform.Foundation.NSUserDefaults
import io.projectmagnest.libcommon.coroutines.DispatcherProvider

/** The iOS store: plain user defaults. See the Android one for why it is not cleared on sign-out. */
@Inject
@ContributesBinding(AppScope::class)
class UserDefaultsHttpLogSettingsStore internal constructor(
    private val dispatchers: DispatcherProvider,
) : HttpLogSettingsStore {

    private val defaults get() = NSUserDefaults.standardUserDefaults

    override suspend fun read(): HttpLogPolicy = withContext(dispatchers.io) {
        // A missing key reads as 0, which is not a limit: the defaults apply.
        HttpLogPolicy.fromStored(defaults.boolForKey(KEY_PRINT_FULL_BODIES), defaults.integerForKey(KEY_LIMIT_BYTES).toInt())
    }

    override suspend fun write(policy: HttpLogPolicy) = withContext(dispatchers.io) {
        defaults.setBool(policy.printFullBodies, forKey = KEY_PRINT_FULL_BODIES)
        defaults.setInteger(policy.limit.bytes.toLong(), forKey = KEY_LIMIT_BYTES)
    }

    private companion object {
        const val KEY_PRINT_FULL_BODIES = "http_log_print_full_bodies"
        const val KEY_LIMIT_BYTES = "http_log_full_body_limit_bytes"
    }
}
