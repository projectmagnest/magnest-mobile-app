package io.projectmagnest.uploadqueue

/**
 * Images are being sent.
 *
 * @param total of this batch: everything that waited since the queue was empty the last time.
 * @param percent of the whole batch, the running image included.
 */
data class SendingNotice(val sent: Int, val total: Int, val percent: Int)

/** Images that go on only after the user decided. @param areAllSaved they are in the library already; nothing went wrong. */
data class AttentionNotice(val count: Int, val areAllSaved: Boolean)

/**
 * The phone's notifications about uploads (MOB-IMG-13). What is told and when is decided here in the module; the host implements how it
 * looks. If the user does not allow notifications, both do nothing.
 */
interface UploadNotifier {

    /** Quiet. `null` takes it away. */
    suspend fun showSending(notice: SendingNotice?)

    /** Every call but the one with `null` may make a sound. `false`: the user does not allow notifications, or was not asked yet. */
    suspend fun showAttention(notice: AttentionNotice?): Boolean
}
