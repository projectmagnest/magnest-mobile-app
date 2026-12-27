package io.projectmagnest.content

/** How this user's images are compressed (CORE-IMG-14). @param maxSide the longest side in pixels. @param quality in percent. */
data class CompressionSettings(val maxSide: Int, val quality: Int)

/** What a compressed image was before. The size of an image from long ago may be missing. */
data class CompressionDetails(
    val settings: CompressionSettings?,
    val originalWidth: Int? = null,
    val originalHeight: Int? = null,
    val originalSize: Long? = null,
)

/**
 * What compressing some images would do.
 *
 * @param toCompress how many of them are originals.
 * @param freedBytes about how much space that frees, without the [sharedFiles].
 * @param sharedFiles how many files another image uses too, so that no space is freed yet.
 */
data class CompressionEstimate(
    val toCompress: Int,
    val alreadyCompressed: Int,
    val animated: Int,
    val freedBytes: Long,
    val sharedFiles: Int,
    val settings: CompressionSettings,
)

sealed interface EstimateResult {
    data class Loaded(val estimate: CompressionEstimate) : EstimateResult
    data class Failed(val failure: ListFailure) : EstimateResult
}

/** Why the server left the original as it is. */
enum class NotCompressed { NotSmaller, Animated, AlreadyCompressed }

/**
 * Compressing deletes the original for good, so the screen asks first, with the estimate (CORE-COMP-3). Like [EditActions], whose notices
 * tell how it went: it goes on when the screen is closed.
 */
interface CompressActions {
    /** Any number of images. */
    suspend fun estimateCompression(ids: List<String>): EstimateResult

    /** It can take the server minutes. Returns whether it is done. */
    suspend fun compressImage(id: String): Boolean
}
