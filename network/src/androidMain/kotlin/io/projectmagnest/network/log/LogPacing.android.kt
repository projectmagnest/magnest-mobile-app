package io.projectmagnest.network.log

internal actual fun pauseForLogDaemon() {
    try {
        Thread.sleep(1)
    } catch (_: InterruptedException) {
        // A cancelled call must stay cancelled: restore the flag, never swallow it.
        Thread.currentThread().interrupt()
    }
}
