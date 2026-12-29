package io.projectmagnest.content.internal

import io.projectmagnest.apiclient.models.ItemsInCollections
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.projectmagnest.apiclient.models.ItemDetail
import io.projectmagnest.apiclient.models.ItemDetailsUpdate
import io.projectmagnest.apiclient.models.ItemIds
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageTexts
import io.projectmagnest.content.ListFailure
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.network.ApiClient
import io.projectmagnest.network.HttpStatus
import io.projectmagnest.network.apiErrorCode
import io.projectmagnest.network.decode
import io.projectmagnest.network.endpoint
import kotlinx.serialization.json.Json

/** The answer to a request that changes something. */
sealed interface EditAnswer<out T> {
    data class Done<T>(val value: T) : EditAnswer<T>

    /** The server refused: nothing was changed. @param code its own word for the reason. */
    data class Refused(val failure: ListFailure, val code: String?) : EditAnswer<Nothing>

    /** No answer, or one that says nothing. The server may have done it or not. */
    data object Lost : EditAnswer<Nothing>
}

/** The requests that change images, one function each and no decisions: those are made by [DefaultImageEditor]. */
interface EditCalls {
    suspend fun putTexts(id: String, texts: ImageTexts): EditAnswer<ImageDetails>
    suspend fun trashImages(ids: List<String>): EditAnswer<Unit>
    suspend fun restoreImages(ids: List<String>): EditAnswer<Unit>
    suspend fun keepOriginal(id: String): EditAnswer<Unit>

    /** How many of these are in a collection. `null` when the server cannot be asked. */
    suspend fun countInCollections(ids: List<String>): Int?

    /** `null` when the server cannot be asked. */
    suspend fun isInTrash(id: String): Boolean?
}

/**
 * Written by hand like every request of the tag "Items" (PRJ-NET-01).
 *
 * 401 → SessionExpired · 403 `auth.scope-missing` → NotAllowed · 404 → Gone · other 4xx → Unavailable with the code ·
 * 5xx and no answer → Lost: a proxy may have given up while the server went on.
 */
@Inject
@ContributesBinding(AppScope::class)
class ApiEditCalls internal constructor(private val api: ApiClient) : EditCalls {

    override suspend fun putTexts(id: String, texts: ImageTexts) = edit(
        request = {
            method = HttpMethod.Put
            endpoint("api", "v1", "items", id, "details")
            contentType(ContentType.Application.Json)
            // Empty instead of null: null would not be sent at all.
            setBody(ItemDetailsUpdate(texts.title, texts.description))
        },
    ) { it.decode<ItemDetail>(api.json).toDomain() }

    override suspend fun trashImages(ids: List<String>) = post("trash", ids)

    override suspend fun restoreImages(ids: List<String>) = post("restore", ids)

    override suspend fun keepOriginal(id: String) = edit(
        request = {
            method = HttpMethod.Put
            endpoint("api", "v1", "items", id, "keep-original")
        },
    ) { }

    override suspend fun countInCollections(ids: List<String>): Int? = api.call(
        request = { postIds("collection-count", ids) },
        onFailure = { null },
    ) { if (it.status.isSuccess()) it.decode<ItemsInCollections>(api.json).count else null }

    private suspend fun post(what: String, ids: List<String>) = edit({ postIds(what, ids) }) { }

    private fun HttpRequestBuilder.postIds(what: String, ids: List<String>) {
        method = HttpMethod.Post
        endpoint("api", "v1", "items", what)
        contentType(ContentType.Application.Json)
        setBody(ItemIds(ids))
    }

    override suspend fun isInTrash(id: String): Boolean? = api.call(
        request = { endpoint("api", "v1", "trash", "items", id) },
        onFailure = { null },
    ) { answer ->
        when {
            answer.status.isSuccess() -> true
            answer.apiErrorCode(api.json) == ITEM_NOT_FOUND -> false
            else -> null
        }
    }

    private suspend fun <T> edit(request: HttpRequestBuilder.() -> Unit, read: suspend (HttpResponse) -> T): EditAnswer<T> =
        api.call(request, onFailure = { EditAnswer.Lost }) { it.toEditAnswer(api.json, read) }
}

internal suspend fun <T> HttpResponse.toEditAnswer(json: Json, read: suspend (HttpResponse) -> T): EditAnswer<T> {
    if (status.isSuccess()) return EditAnswer.Done(read(this))
    if (status.value == HttpStatus.UNAUTHORIZED) return EditAnswer.Refused(ListFailure.SessionExpired, null)
    val code = apiErrorCode(json)
    Reporter.debug("an edit was refused → ${status.value} $code", where = "Edits")
    return when {
        code == SCOPE_MISSING -> EditAnswer.Refused(ListFailure.NotAllowed, code)
        code == ITEM_NOT_FOUND || code == COLLECTION_NOT_FOUND -> EditAnswer.Refused(ListFailure.Gone, code)
        code == SECTION_NOT_FOUND -> EditAnswer.Refused(ListFailure.SectionGone, code)
        // Without a code of the server it was somebody else's answer, such as a proxy's.
        code == null || status.value >= SERVER_ERRORS -> EditAnswer.Lost
        else -> EditAnswer.Refused(ListFailure.Unavailable, code)
    }
}

private const val SERVER_ERRORS = 500
