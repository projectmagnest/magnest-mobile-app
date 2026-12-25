package io.projectmagnest.coretesting

import io.projectmagnest.libcommon.logging.Reporter

/**
 * Captures what code under test sends to [Reporter], for tests that assert something was (or was not) reported. Use it
 * through [recordReports], which detaches it again.
 */
class RecordingReporter : Reporter.ExternalReporter {

    private val _lines = mutableListOf<String>()
    private val _exceptions = mutableListOf<Throwable>()

    val lines: List<String> get() = _lines.toList()
    val exceptions: List<Throwable> get() = _exceptions.toList()

    override fun logReport(message: String) {
        _lines += message
    }

    override fun recordException(exception: Throwable) {
        _exceptions += exception
    }
}

/**
 * Runs [block] with a [RecordingReporter] installed and removes it afterwards, also when the block fails: `Reporter` is
 * global, and a reporter left behind would record the next test too.
 *
 * ```
 * recordReports { reporter -> store.read(); assertTrue(reporter.exceptions.isNotEmpty()) }
 * ```
 *
 * For code that logs on the test's own dispatchers; it does not guard against logging from other threads.
 */
inline fun <T> recordReports(block: (RecordingReporter) -> T): T {
    val reporter = RecordingReporter()
    Reporter.addExternalReporter(reporter)
    try {
        return block(reporter)
    } finally {
        Reporter.removeExternalReporter(reporter)
    }
}
