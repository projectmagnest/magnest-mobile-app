package io.projectmagnest.content.internal

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import io.projectmagnest.auth.owner
import io.projectmagnest.auth.AuthManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.client.HttpClient
import io.projectmagnest.apiclient.apis.SectionsApi
import io.projectmagnest.apiclient.models.Section as SectionDto
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.Section
import io.projectmagnest.content.SectionLists
import io.projectmagnest.content.SectionResult
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.network.ApiClient
import kotlinx.serialization.json.Json

/** `GET /api/v1/collections/{id}/sections`, page after page, and `/sections/{id}`. Refusals: see [refusal]. */
@Inject
@ContributesBinding(AppScope::class)
class ApiSectionLists internal constructor(
    private val api: ApiClient,
    private val changes: ContentChanges,
    private val auth: AuthManager,
    private val kept: KeptSections,
) : SectionLists {

    override suspend fun sections(collectionId: String): SectionsResult {
        val mark = changes.mark()
        val owner = auth.authState.value.owner
        return api.exchange(onFailure = { SectionsResult.Failed(ListFailure.Unavailable) }) { server ->
            sections(server.baseUrl, collectionId, api.json)
        }.also { result ->
            if (result is SectionsResult.Loaded) {
                changes.onListed(result.sections.map { it.id }, mark)
                if (owner != null) kept.write(owner, collectionId, result.sections)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun kept(collectionId: String): Flow<List<Section>?> = auth.authState.map { it.owner }.distinctUntilChanged()
        .flatMapLatest { owner -> owner?.let { kept.of(it, collectionId) } ?: flowOf(null) }

    override suspend fun section(collectionId: String, id: String): SectionResult {
        val mark = changes.mark()
        return api.exchange(onFailure = { SectionResult.Failed(ListFailure.Unavailable) }) { server ->
            section(server.baseUrl, collectionId, id, api.json)
        }.also { result -> if (result is SectionResult.Loaded) changes.onListed(listOf(result.section.id), mark) }
    }
}

/** Complete or not at all. When the order changed between two pages, a section may be listed twice: the first one counts. */
internal suspend fun HttpClient.sections(baseUrl: String, collectionId: String, json: Json): SectionsResult {
    val all = LinkedHashMap<String, Section>()
    var cursor: String? = null
    var restarts = 0
    while (true) {
        val answer = SectionsApi(baseUrl, this).listSections(collectionId, limit = PAGE, after = cursor)
        if (answer.success) {
            val page = answer.body()
            page.items.forEach { all.getOrPut(it.id) { it.toDomain() } }
            val next = page.nextCursor
            if (next == null || next == cursor || page.items.isEmpty()) return SectionsResult.Loaded(all.values.toList())
            cursor = next
        } else {
            val refusal = answer.refusal(cursor, json)
            if (refusal is ListPageResult.Failed) return SectionsResult.Failed(refusal.failure)
            if (restarts++ > 0) return SectionsResult.Failed(ListFailure.Unavailable)
            all.clear()
            cursor = null
        }
    }
}

internal suspend fun HttpClient.section(baseUrl: String, collectionId: String, id: String, json: Json): SectionResult {
    val answer = SectionsApi(baseUrl, this).getSection(collectionId, id)
    if (answer.success) return SectionResult.Loaded(answer.body().toDomain())
    val refusal = answer.refusal(null, json) as? ListPageResult.Failed
    return SectionResult.Failed(refusal?.failure ?: ListFailure.Unavailable)
}

internal fun SectionDto.toDomain() = Section(id, collectionId, name, imageCount, newestImage?.id)

/** The most the server gives. */
private const val PAGE = 100
