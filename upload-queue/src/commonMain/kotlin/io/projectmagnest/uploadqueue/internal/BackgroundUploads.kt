package io.projectmagnest.uploadqueue.internal

/** Lets the platform keep the app running, or start it again, while something waits. The sending itself is [UploadEngine]'s. */
interface BackgroundUploads {

    /** @param isNew the user just saved something: begin at once, whatever was planned. Otherwise a plan that exists stays. */
    fun schedule(isNew: Boolean)
}

/** One stretch of work in the background. */
interface UploadRound {
    /** Ends when nothing more can be sent now. `true`: something is left that is worth another round later. */
    suspend fun run(): Boolean
}
