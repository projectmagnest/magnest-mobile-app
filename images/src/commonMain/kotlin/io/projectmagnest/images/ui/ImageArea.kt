package io.projectmagnest.images.ui

/** A part of an image, in pixels of the image as it is shown. @param imageWidth of the whole image. */
data class ImageArea(val imageWidth: Int, val imageHeight: Int, val left: Int, val top: Int, val width: Int, val height: Int)
