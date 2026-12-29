package io.projectmagnest.library.domain

import kotlinx.coroutines.flow.combine
import io.projectmagnest.content.LibraryDoubt
import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.OpenedGridHolder
import io.projectmagnest.content.OpenedGrid
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageLists
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.smallPreviewUrl
import io.projectmagnest.files.FileUrlResolver
import io.projectmagnest.library.domain.kept.KeptLibrary
import io.projectmagnest.library.domain.kept.LibraryKeeper
import io.projectmagnest.uploadqueue.UploadQueue
import io.projectmagnest.uploadqueue.UploadState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Inject
@ContributesBinding(AppScope::class, binding = binding<LibraryInteractor>())
class DefaultLibraryInteractor internal constructor(
    private val lists: ImageLists,
    private val keptLibrary: KeptLibrary,
    private val keeper: LibraryKeeper,
    private val doubt: LibraryDoubt,
    private val files: FileUrlResolver,
    private val opened: OpenedGridHolder,
    session: ContentSession,
    uploads: UploadQueue,
    contentChanges: ContentChanges,
    editor: CollectionEditor,
    actions: EditActions,
    compressing: CompressActions,
) : LibraryInteractor, ContentSession by session, CollectionEditor by editor, EditActions by actions, CompressActions by compressing {

    override val changes: StateFlow<ChangedContent> = contentChanges.state

    override val openUploads: Flow<Int> =
        uploads.uploads.map { queue -> queue.count { it.state !is UploadState.Finished } }.distinctUntilChanged()

    override fun kept(owner: SessionOwner): Flow<KeptImagesOfLibrary> =
        combine(keptLibrary.images(owner), doubt.isOpen(owner)) { images, isInDoubt ->
            if (isInDoubt) KeptImagesOfLibrary(isInDoubt = true) else KeptImagesOfLibrary(images)
        }.distinctUntilChanged()

    override suspend fun loadPage(cursor: String?, size: Int): ListPageResult<ServerImage> {
        val result = lists.page(ImageGrid.Library, cursor, size)
        if (cursor == null && result is ListPageResult.Loaded) keeper.renew()
        return result
    }

    override fun previewUrl(imageId: String): String? = files.smallPreviewUrl(imageId)

    override fun onOpen(images: List<ServerImage>) = opened.open(OpenedGrid(ImageGrid.Library, images))
}
