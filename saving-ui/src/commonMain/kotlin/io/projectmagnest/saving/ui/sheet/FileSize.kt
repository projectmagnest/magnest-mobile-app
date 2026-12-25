package io.projectmagnest.saving.ui.sheet

/** As the server's pages show it: "640 KB", "3.1 MB", "74 MB". One megabyte is 1024 × 1024 bytes, like the server's limit. */
internal fun fileSize(bytes: Long): String {
    if (bytes < MB) return "${(bytes + KB - 1) / KB} KB"
    val tenths = (bytes * 10 + MB / 2) / MB
    return if (tenths % 10 == 0L || tenths >= 1000) "${tenths / 10} MB" else "${tenths / 10}.${tenths % 10} MB"
}

private const val KB = 1024L
private const val MB = KB * 1024
