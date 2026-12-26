package io.projectmagnest.saving.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.projectmagnest.images.ui.ImageArea
import io.projectmagnest.images.ui.MagnestLocalImage
import io.projectmagnest.images.ui.MagnestLocalImagePart
import io.projectmagnest.localimages.CropRect

/** An image as it will be saved. @param area `null`: all of it. */
@Composable
internal fun SharedPicture(path: String, area: ImageArea?, contentDescription: String?, modifier: Modifier = Modifier) =
    if (area == null) {
        MagnestLocalImage(path, contentDescription, modifier)
    } else {
        MagnestLocalImagePart(path, area, contentDescription, modifier)
    }

/** @param width of the whole image. */
internal fun imageArea(width: Int?, height: Int?, crop: CropRect?): ImageArea? =
    if (crop == null || width == null || height == null) null else ImageArea(width, height, crop.left, crop.top, crop.width, crop.height)
