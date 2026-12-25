package io.projectmagnest.network.log

import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.logging.LoggingFormat
import io.projectmagnest.libcommon.logging.Reporter

/**
 * Ktor's HTTP logging with its output sent through the [Reporter] (tagged [where]), so HTTP traffic obeys the app's single
 * logging seam (KERNEL-01). Every client logs this way, so they all mask and split alike.
 *
 * Install it in **debug builds only**: at body level it buffers bodies, which release builds must neither pay for nor risk
 * logging. `ServerHttpClientFactory` does that check.
 */
internal fun HttpClientConfig<*>.installReporterLogging(where: String, logLevel: LogLevel, settings: HttpLogSettingsRepository) {
    install(Logging) {
        format = LoggingFormat.OkHttp
        level = logLevel
        logger = object : Logger {
            override fun log(message: String) = reportHttpMessage(message, where, settings.policy.value)
        }
    }
}

/**
 * Masks **before** splitting: a split must not cut a secret in two and hide it from the mask. The policy is read per message, so
 * a toggle applies to the next request and not to the next launch.
 */
internal fun reportHttpMessage(message: String, where: String, policy: HttpLogPolicy) {
    val entries = HttpLogChunker.chunk(HttpLogMasking.mask(message), policy)
    entries.forEachIndexed { index, entry ->
        Reporter.debug(entry, where = where)
        if (index < entries.lastIndex) pauseForLogDaemon()
    }
}

/**
 * Lets the system log keep up between the parts of one split body. Android drops parts of a long burst even when its buffer has
 * room, so there it waits a millisecond; iOS needs no pause.
 *
 * `expect`, not an injected interface (KMP-01): a one-line platform call inside a debug-only function that has no graph.
 */
internal expect fun pauseForLogDaemon()
