package io.projectmagnest.shared

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** Android's own picker: the app gets the chosen images only and needs no permission. */
@Composable
internal actual fun rememberAddImages(): (() -> Unit)? {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { images ->
        if (images.isNotEmpty()) context.shareWithItself(images)
    }
    return { picker.launch(PickVisualMediaRequest(ImageOnly)) }
}

/** The window for shared images cannot tell the difference, so there is one way in for both. */
private fun Context.shareWithItself(images: List<Uri>) = startActivity(
    Intent(Intent.ACTION_SEND_MULTIPLE)
        .setPackage(packageName)
        .setType("image/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(images)),
)
