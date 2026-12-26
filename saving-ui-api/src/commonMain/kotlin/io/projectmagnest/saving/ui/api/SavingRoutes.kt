package io.projectmagnest.saving.ui.api

/** Routes of the saving feature, namespaced `"saving/<screen>"`. */
object SavingRoutes {

    /** The sheet over the app that shares images. Only in the window that receives them, never in the app's own `NavHost`. */
    const val SHEET = "saving/sheet"

    /** The upload queue. */
    const val QUEUE = "saving/queue"
}
