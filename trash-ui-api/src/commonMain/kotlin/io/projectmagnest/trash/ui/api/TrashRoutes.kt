package io.projectmagnest.trash.ui.api

import io.projectmagnest.libcommon.text.UrlEncoder

/** Route strings of the trash feature, namespaced `"trash/<screen>"`. Navigate to builders, never to templates. */
object TrashRoutes {
    /** Everything in the trash. */
    const val MAIN = "trash/main"

    const val ARG_ID = "id"

    /** One image in the trash. */
    const val IMAGE = "trash/image/{$ARG_ID}"

    fun image(id: String) = "trash/image/${UrlEncoder.encode(id)}"
}
