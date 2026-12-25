package io.projectmagnest.libcommon.logging

import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * The app's single logging and telemetry seam. Nothing else calls `android.util.Log`, `NSLog` or `println`.
 *
 * - **Local output is debug-only.** Lines go to the platform log only after the host called [setLocalLogs] with `true`,
 *   which it does in debug builds: `[D][LoginViewModel] submit`. Off by default, because a shared module has no build
 *   type of its own and a forgotten call must not leak logs from a release build.
 * - **External reporters receive everything, in every build type.** Crash/telemetry back-ends plug in via
 *   [addExternalReporter]. Because release logs leave the device through them, anything secret (tokens,
 *   credentials, personal data) MUST be masked before it reaches a `Reporter` call.
 * - Every call names its origin: `Reporter.debug("loaded", where = logTag)` (see [logTag]).
 *
 * A global object rather than an injected service on purpose: logging must be reachable from anywhere,
 * including code that is not DI-constructed. Tests observe it by installing a recording
 * [ExternalReporter] and removing it afterwards.
 */
@OptIn(ExperimentalAtomicApi::class)
object Reporter {

    /** A sink for log lines and exceptions — e.g. a crash-reporting SDK. */
    interface ExternalReporter {
        fun logReport(message: String)
        fun recordException(exception: Throwable)
    }

    /** Copy-on-write: reporters may be added while another thread is logging. */
    private val externalReporters = AtomicReference(emptyList<ExternalReporter>())

    @Volatile
    private var localLogs = false

    /** Turns the platform log on or off. Called once by the app's startup with "is this a debug build". */
    fun setLocalLogs(enabled: Boolean) {
        localLogs = enabled
    }

    fun addExternalReporter(reporter: ExternalReporter) {
        change { if (reporter in it) it else it + reporter }
    }

    fun removeExternalReporter(reporter: ExternalReporter) {
        change { it - reporter }
    }

    fun removeAllExternalReporters() {
        change { emptyList() }
    }

    fun debug(message: String, where: String) = log(LogLevel.DEBUG, "[D][$where] $message")

    fun info(message: String, where: String) = log(LogLevel.INFO, "[I][$where] $message")

    /** Something unexpected but survivable. Recorded as a non-fatal by external reporters. */
    fun warn(message: String, exception: Throwable? = null, where: String) =
        record(LogLevel.WARN, "[W][$where] $message", exception)

    /** A failure. Recorded as a non-fatal by external reporters. */
    fun error(message: String, exception: Throwable? = null, where: String) =
        record(LogLevel.ERROR, "[E][$where] $message", exception)

    private fun log(level: LogLevel, line: String) {
        if (localLogs) writePlatformLog(level, line, exception = null)
        forEachReporter { it.logReport(line) }
    }

    private fun record(level: LogLevel, line: String, exception: Throwable?) {
        if (localLogs) writePlatformLog(level, line, exception)
        val label = if (level == LogLevel.WARN) "Warning" else "Error"
        forEachReporter { it.recordException(ReportedException("$label ($line)", exception)) }
    }

    /** A reporter that throws must not stop the others, nor the code that only wanted to log. */
    private inline fun forEachReporter(action: (ExternalReporter) -> Unit) {
        externalReporters.load().forEach { reporter ->
            try {
                action(reporter)
            } catch (e: Exception) {
                if (localLogs) writePlatformLog(LogLevel.ERROR, "[E][Reporter] an external reporter failed", e)
            }
        }
    }

    private inline fun change(block: (List<ExternalReporter>) -> List<ExternalReporter>) {
        while (true) {
            val current = externalReporters.load()
            if (externalReporters.compareAndSet(current, block(current))) return
        }
    }
}

/** Wraps a reported problem so external reporters always get a throwable that carries the log line. */
class ReportedException(message: String, cause: Throwable?) : Exception(message, cause)
