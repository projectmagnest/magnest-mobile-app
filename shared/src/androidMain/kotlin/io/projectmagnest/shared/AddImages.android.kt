package io.projectmagnest.shared

import io.projectmagnest.saving.domain.choices.SaveSection
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import io.projectmagnest.saving.ui.SaveInto

/** Android's own picker: the app gets the chosen images only and needs no permission. */
@Composable
internal actual fun rememberAddImages(into: SaveInto?): (() -> Unit)? {
    val context = LocalContext.current
    val currentInto by rememberUpdatedState(into)
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { images ->
        if (images.isNotEmpty()) context.shareWithItself(images, currentInto)
    }
    return { picker.launch(PickVisualMediaRequest(ImageOnly)) }
}

/** The manifest gives this action to an entry that no other app can start, so what the intent says about the collection is the app's own. */
private const val ACTION_ADD = "io.projectmagnest.action.ADD_IMAGES"
private const val EXTRA_HAS_PLACE = "io.projectmagnest.extra.HAS_PLACE"
private const val EXTRA_COLLECTION_ID = "io.projectmagnest.extra.COLLECTION_ID"
private const val EXTRA_COLLECTION_NAME = "io.projectmagnest.extra.COLLECTION_NAME"
private const val EXTRA_SECTION_ID = "io.projectmagnest.extra.SECTION_ID"
private const val EXTRA_SECTION_NAME = "io.projectmagnest.extra.SECTION_NAME"

/** From here on, images of the picker and shared ones go the same way. */
private fun Context.shareWithItself(images: List<Uri>, into: SaveInto?) = startActivity(
    Intent(ACTION_ADD)
        .setPackage(packageName)
        .setType("image/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(images))
        .putExtra(EXTRA_HAS_PLACE, into != null)
        .putExtra(EXTRA_COLLECTION_ID, into?.collectionId)
        .putExtra(EXTRA_COLLECTION_NAME, into?.name)
        .putExtra(EXTRA_SECTION_ID, into?.section?.id)
        .putExtra(EXTRA_SECTION_NAME, into?.section?.name),
)

internal fun Intent.saveInto(): SaveInto? {
    if (!getBooleanExtra(EXTRA_HAS_PLACE, false)) return null
    val sectionId = getStringExtra(EXTRA_SECTION_ID)
    val sectionName = getStringExtra(EXTRA_SECTION_NAME)
    val section = if (sectionId != null && sectionName != null) SaveSection(sectionId, sectionName) else null
    return SaveInto(getStringExtra(EXTRA_COLLECTION_ID), getStringExtra(EXTRA_COLLECTION_NAME), section)
}
