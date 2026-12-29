package io.projectmagnest.content

data class NamedSection(val id: String, val name: String)

/** Where an image is in a grid. @param number counted from 1. */
data class GridPlace(val number: Int, val count: Int)

/**
 * The file as the server stores it.
 *
 * @param format its usual ending, such as `jpeg`.
 * @param size in bytes. Compressing an image replaces the file at the same address: another size is another file.
 */
data class StoredFile(val format: String, val size: Long)

/** @param app where it was taken, if that is known. */
data class ScreenshotOf(val app: String?)

/**
 * One image as the server knows it now.
 *
 * @param file what the server stores of it.
 * @param fileName the one it was uploaded with.
 * @param isCompressed the server stores a compressed file instead of the original.
 * @param compression only for a compressed image.
 * @param canCompress an original that does not move.
 * @param isCompressingSuggested a large original the user has not decided about yet (CORE-COMP-2).
 * @param sourceUrl the page it was saved from.
 * @param screenshot `null` for every other image.
 * @param collections the user's collections it is in, their names by their ids.
 * @param sections the section it is in, by the id of the collection. Without an entry it is in none of that collection's sections.
 * @param previousId the image before it in the grid that was asked about, and [nextId] the one after it. `null` at the ends of the grid.
 * @param place `null` when the image is not (or no longer) in that grid, or no grid was asked about.
 */
data class ImageDetails(
    val image: ServerImage,
    val file: StoredFile,
    val fileName: String? = null,
    val isCompressed: Boolean = false,
    val compression: CompressionDetails? = null,
    val canCompress: Boolean = false,
    val isCompressingSuggested: Boolean = false,
    val description: String? = null,
    val sourceUrl: String? = null,
    val screenshot: ScreenshotOf? = null,
    val collections: Map<String, String> = emptyMap(),
    val sections: Map<String, NamedSection> = emptyMap(),
    val previousId: String? = null,
    val nextId: String? = null,
    val place: GridPlace? = null,
)

sealed interface ImageDetailsResult {
    data class Loaded(val details: ImageDetails) : ImageDetailsResult

    /** [ListFailure.Gone]: deleted, or in the trash. */
    data class Failed(val failure: ListFailure) : ImageDetailsResult
}

interface ImageDetailsSource {
    /** @param grid where the user came from; `null` when that does not matter. A collection or section that was deleted meanwhile counts as `null`. */
    suspend fun details(id: String, grid: ImageGrid?): ImageDetailsResult
}
