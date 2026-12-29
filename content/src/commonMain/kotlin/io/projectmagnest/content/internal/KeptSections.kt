package io.projectmagnest.content.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.auth.owner
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.KeptContent
import io.projectmagnest.content.Section
import io.projectmagnest.content.di.ContentScope
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.libcommon.startup.StartupTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The sections of the [MAX_COLLECTIONS] collections that were read last, so that they can be shown and chosen without a connection
 * (MOB-IMG-2, MOB-LIB-14). Nothing of anybody else, and nothing that is in the trash or gone.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class KeptSections internal constructor(
    private val auth: AuthManager,
    private val changes: ContentChanges,
    files: LocalFiles,
    json: Json,
    @param:ContentScope private val scope: CoroutineScope,
) : StartupTask {

    private val content = KeptContent("sections", ListSerializer(KeptSectionsDto.serializer()), files, json)

    /** Writing for an owner and deleting everything of that owner must not overlap. */
    private val guard = Mutex()

    override fun start() {
        scope.launch {
            auth.authState.filter { it != AuthState.Initializing }.map { it.owner }.distinctUntilChanged()
                .collect { owner -> guard.withLock { content.deleteAllBut(owner) } }
        }
        scope.launch { changes.leaving.collect(::remove) }
    }

    private suspend fun remove(ids: Set<String>) = guard.withLock {
        val owner = auth.authState.value.owner ?: return@withLock
        content.update(owner) { all ->
            all.filter { it.collectionId !in ids }.map { kept -> kept.copy(sections = kept.sections.mapNotNull { it.without(ids) }) }
        }
    }

    /** `null` while nothing is known about this collection. */
    internal fun of(owner: SessionOwner, collectionId: String): Flow<List<Section>?> =
        content.of(owner).map { all -> all?.find { it.collectionId == collectionId }?.toDomain() }.distinctUntilChanged()

    /** An answer for the previous owner may arrive late: it is not kept. */
    internal suspend fun write(owner: SessionOwner, collectionId: String, sections: List<Section>) = guard.withLock {
        if (auth.authState.value.owner != owner) return@withLock
        val new = KeptSectionsDto(collectionId, sections.map { KeptSectionDto(it.id, it.name, it.imageCount, it.newestImage) })
        content.update(owner, orElse = emptyList()) { all ->
            (listOf(new) + all.filter { it.collectionId != collectionId }).take(MAX_COLLECTIONS)
        }
    }

    internal companion object {
        const val MAX_COLLECTIONS = 100
    }
}

/** An update of the app reads what an older version wrote: new fields need a default. */
@Serializable
internal data class KeptSectionsDto(val collectionId: String, val sections: List<KeptSectionDto> = emptyList())

@Serializable
internal data class KeptSectionDto(val id: String, val name: String, val imageCount: Long = 0, val newestImage: String? = null)

private fun KeptSectionDto.without(ids: Set<String>): KeptSectionDto? = when {
    id in ids -> null
    newestImage in ids -> copy(newestImage = null)
    else -> this
}

private fun KeptSectionsDto.toDomain() = sections.map { Section(it.id, collectionId, it.name, it.imageCount, it.newestImage) }
