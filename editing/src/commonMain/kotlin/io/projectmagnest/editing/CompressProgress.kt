package io.projectmagnest.editing

import androidx.compose.runtime.Composable
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.editing.resources.Res
import io.projectmagnest.editing.resources.editing_compress_progress
import org.jetbrains.compose.resources.pluralStringResource

/** One line about what the server compresses in the background; `null` while it does not. */
@Composable
fun compressingText(running: RunningCompression?): String? =
    running?.let { pluralStringResource(Res.plurals.editing_compress_progress, it.total, it.done, it.total) }
