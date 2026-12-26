package io.projectmagnest.shared

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.projectmagnest.uploadqueue.AttentionNotice
import io.projectmagnest.uploadqueue.SendingNotice
import io.projectmagnest.uploadqueue.UploadNotifier

/** Nothing is uploaded in the background on iOS yet, so there is nothing to tell. */
@Inject
@ContributesBinding(AppScope::class)
internal class IosUploadNotifier : UploadNotifier {
    override suspend fun showSending(notice: SendingNotice?) = Unit
    override suspend fun showAttention(notice: AttentionNotice?) = false
}
