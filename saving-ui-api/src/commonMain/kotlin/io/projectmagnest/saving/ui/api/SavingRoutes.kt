package io.projectmagnest.saving.ui.api

import io.projectmagnest.libcommon.text.UrlEncoder

/** Routes of the saving feature, namespaced `"saving/<screen>"`. */
object SavingRoutes {

    /** The sheet over the app that shares images. Only in the window that receives them, never in the app's own `NavHost`. */
    const val SHEET = "saving/sheet"

    const val ARG_ITEM = "item"

    /** The upload queue. */
    const val QUEUE = "saving/queue"

    /** The image a queued one is a duplicate of. */
    const val SAVED_IMAGE = "saving/saved-image/{$ARG_ITEM}"

    fun savedImage(itemId: String) = "saving/saved-image/${UrlEncoder.encode(itemId)}"
}
