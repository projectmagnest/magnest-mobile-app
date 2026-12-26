package io.projectmagnest.shared

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import io.projectmagnest.shared.resources.Res
import io.projectmagnest.shared.resources.uploads_attention_failed
import io.projectmagnest.shared.resources.uploads_attention_open
import io.projectmagnest.shared.resources.uploads_attention_saved
import io.projectmagnest.shared.resources.uploads_attention_title
import io.projectmagnest.shared.resources.uploads_channel_attention
import io.projectmagnest.shared.resources.uploads_channel_sending
import io.projectmagnest.shared.resources.uploads_sending_text
import io.projectmagnest.shared.resources.uploads_sending_title
import io.projectmagnest.uploadqueue.AttentionNotice
import io.projectmagnest.uploadqueue.SendingNotice
import io.projectmagnest.uploadqueue.UploadNotifier
import kotlin.time.Duration.Companion.minutes

/** What the notifications need from the app module. @param openUploads opens the app with the upload queue. */
public class UploadNotifications(@param:DrawableRes public val icon: Int, public val openUploads: Intent)

@Inject
@ContributesBinding(AppScope::class)
internal class AndroidUploadNotifier(private val context: Context, private val look: UploadNotifications) : UploadNotifier {

    private val manager by lazy { NotificationManagerCompat.from(context) }

    override suspend fun showSending(notice: SendingNotice?) {
        if (notice == null) return manager.cancel(SENDING)
        val channel = channel(SENDING_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW, getString(Res.string.uploads_channel_sending))
        show(
            SENDING,
            builder(channel)
                .setContentTitle(getPluralString(Res.plurals.uploads_sending_title, notice.total, notice.total))
                .setContentText(getString(Res.string.uploads_sending_text, notice.sent, notice.total))
                .setProgress(FULL, notice.percent, false)
                .setOngoing(true)
                .setSilent(true)
                // If Android ends the app, nobody is left to take it away.
                .setTimeoutAfter(OUTDATED.inWholeMilliseconds)
                .build(),
        )
    }

    override suspend fun showAttention(notice: AttentionNotice?): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        if (notice == null) {
            manager.cancel(ATTENTION)
            return true
        }
        val name = getString(Res.string.uploads_channel_attention)
        val channel = channel(ATTENTION_CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT, name)
        val text = if (notice.areAllSaved) Res.plurals.uploads_attention_saved else Res.plurals.uploads_attention_failed
        val message = getPluralString(text, notice.count)
        show(
            ATTENTION,
            builder(channel)
                .setContentTitle(getPluralString(Res.plurals.uploads_attention_title, notice.count, notice.count))
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setAutoCancel(true)
                .addAction(0, getString(Res.string.uploads_attention_open), openUploads())
                .build(),
        )
        return true
    }

    private fun builder(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(look.icon)
        .setContentIntent(openUploads())

    /** An existing one only gets the name again: the phone's language may have changed. */
    private fun channel(id: String, importance: Int, name: String): String {
        manager.createNotificationChannel(NotificationChannelCompat.Builder(id, importance).setName(name).build())
        return id
    }

    private fun openUploads() = PendingIntent.getActivity(context, 0, look.openUploads, PendingIntent.FLAG_IMMUTABLE)

    // Without the permission Android drops it, which is what the user decided.
    @SuppressLint("MissingPermission")
    private fun show(id: Int, notification: Notification) = manager.notify(id, notification)

    private companion object {
        const val SENDING = 1
        const val ATTENTION = 2
        const val SENDING_CHANNEL = "uploads-sending"
        const val ATTENTION_CHANNEL = "uploads-attention"
        const val FULL = 100
        val OUTDATED = 3.minutes
    }
}
