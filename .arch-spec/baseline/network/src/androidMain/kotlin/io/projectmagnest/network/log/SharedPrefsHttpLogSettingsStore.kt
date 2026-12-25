package io.projectmagnest.network.log

import android.content.Context
import androidx.core.content.edit
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext
import io.projectmagnest.libcommon.coroutines.DispatcherProvider

/**
 * The Android store: one plain SharedPreferences file. Nothing here is a secret, and it is deliberately **not** cleared on
 * sign-out: a developer who turned full logging on to chase a bug expects it to still be on after signing in again.
 */
@Inject
@ContributesBinding(AppScope::class)
class SharedPrefsHttpLogSettingsStore internal constructor(
    private val context: Context,
    private val dispatchers: DispatcherProvider,
) : HttpLogSettingsStore {

    override suspend fun read(): HttpLogPolicy = withContext(dispatchers.io) {
        val prefs = prefs()
        HttpLogPolicy.fromStored(prefs.getBoolean(KEY_PRINT_FULL_BODIES, false), prefs.getInt(KEY_LIMIT_BYTES, 0))
    }

    override suspend fun write(policy: HttpLogPolicy) = withContext(dispatchers.io) {
        prefs().edit {
            putBoolean(KEY_PRINT_FULL_BODIES, policy.printFullBodies)
            putInt(KEY_LIMIT_BYTES, policy.limit.bytes)
        }
    }

    private fun prefs() = context.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)

    private companion object {
        const val PREFS_FILE_NAME = "http_log_prefs"
        const val KEY_PRINT_FULL_BODIES = "print_full_bodies"
        const val KEY_LIMIT_BYTES = "full_body_limit_bytes"
    }
}
