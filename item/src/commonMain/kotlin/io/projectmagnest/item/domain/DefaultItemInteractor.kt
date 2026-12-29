package io.projectmagnest.item.domain

import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.item.domain.export.ImageExport
import kotlinx.coroutines.flow.first
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.StoredImages
import io.projectmagnest.content.StoredImageResult
import io.projectmagnest.content.SectionEditor
import io.projectmagnest.content.SectionLists
import io.projectmagnest.content.StoredFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageDetailsSource
import io.projectmagnest.content.ImageEditor
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.OpenedGridHolder
import io.projectmagnest.content.mediumPreviewUrl
import io.projectmagnest.content.smallPreviewUrl
import io.projectmagnest.files.FileUrlResolver
import kotlinx.coroutines.flow.StateFlow

@Inject
@ContributesBinding(AppScope::class, binding = binding<ItemInteractor>())
class DefaultItemInteractor internal constructor(
    private val images: ImageDetailsSource,
    private val opened: OpenedGridHolder,
    private val storedImages: StoredImages,
    private val files: FileUrlResolver,
    private val contentChanges: ContentChanges,
    private val session: ContentSession,
    private val export: ImageExport,
    private val editor: ImageEditor,
    private val collectionEditor: CollectionEditor,
    sectionEditor: SectionEditor,
    private val sectionLists: SectionLists,
    actions: EditActions,
    compressing: CompressActions,
) : ItemInteractor,
    ContentSession by session,
    ImageExport by export,
    ImageEditor by editor,
    CollectionEditor by collectionEditor,
    SectionEditor by sectionEditor,
    EditActions by actions,
    CompressActions by compressing {

    override val changes: StateFlow<ChangedContent> = contentChanges.state

    override fun takeOpened(grid: ImageGrid, imageId: String) = opened.take(grid, imageId)

    override suspend fun details(imageId: String, grid: ImageGrid?) = images.details(imageId, grid)

    override suspend fun sections(collectionId: String) = sectionLists.sections(collectionId)

    override suspend fun stored(imageId: String, file: StoredFile?): StoredImageResult {
        val owner = session.source.first()?.owner ?: return StoredImageResult.Failed(ListFailure.Unavailable)
        val result = storedImages.get(owner, imageId, file)
        if (result == StoredImageResult.Failed(ListFailure.Gone)) contentChanges.onGone(imageId)
        return result
    }

    override fun smallUrl(imageId: String): String? = files.smallPreviewUrl(imageId)

    override fun mediumUrl(imageId: String): String? = files.mediumPreviewUrl(imageId)
}
