package io.projectmagnest.trash.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.TrashActions
import io.projectmagnest.content.TrashLists
import io.projectmagnest.content.smallPreviewUrl
import io.projectmagnest.content.trashedMediumPreviewUrl
import io.projectmagnest.content.trashedSmallPreviewUrl
import io.projectmagnest.files.FileUrlResolver
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Clock
import kotlin.time.Instant

@Inject
@ContributesBinding(AppScope::class, binding = binding<TrashInteractor>())
class DefaultTrashInteractor internal constructor(
    private val files: FileUrlResolver,
    session: ContentSession,
    lists: TrashLists,
    actions: TrashActions,
    contentChanges: ContentChanges,
) : TrashInteractor, ContentSession by session, TrashLists by lists, TrashActions by actions {

    override val changes: StateFlow<ChangedContent> = contentChanges.state

    override fun now(): Instant = Clock.System.now()

    override fun smallPreviewUrl(imageId: String): String? = files.trashedSmallPreviewUrl(imageId)
    override fun mediumPreviewUrl(imageId: String): String? = files.trashedMediumPreviewUrl(imageId)
    override fun libraryPreviewUrl(imageId: String): String? = files.smallPreviewUrl(imageId)
}
