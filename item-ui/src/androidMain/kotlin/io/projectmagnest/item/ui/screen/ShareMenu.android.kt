package io.projectmagnest.item.ui.screen

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import io.projectmagnest.item.domain.export.SharedImage
import java.io.File

@Composable
internal actual fun rememberShareMenu(): (SharedImage) -> Unit {
    val context = LocalContext.current
    return remember(context) { { image -> context.share(image) } }
}

private fun Context.share(image: SharedImage) {
    val uri = FileProvider.getUriForFile(this, "$packageName.shared-images", File(image.path.toString()))
    val send = Intent(Intent.ACTION_SEND).apply {
        type = image.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        // The clip carries the permission, and shows the image in the share menu.
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    // The image is in Magnest already.
    val own = packageManager.queryIntentActivities(Intent(send).setPackage(packageName), 0)
        .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
    startActivity(Intent.createChooser(send, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, own.toTypedArray()))
}
