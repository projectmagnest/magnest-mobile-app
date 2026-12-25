package io.projectmagnest.saving.domain.choices

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.serialization.json.Json
import io.projectmagnest.apiclient.apis.CollectionsApi
import io.projectmagnest.apiclient.apis.ImagesApi
import io.projectmagnest.apiclient.models.CollectionDetails
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.network.ApiClient
import io.projectmagnest.network.apiErrorCode

interface SaveChoicesService {
    /** `null` when the server gives no usable answer. */
    suspend fun collections(): List<SaveCollection>?
    suspend fun rules(): SaveRules?
    suspend fun create(name: String): NewCollectionResult
}

/** `GET collection-names`, `GET images/save-options`, `POST collections`. An ended session is noticed by `:auth`, not here. */
@Inject
@ContributesBinding(AppScope::class)
class ApiSaveChoicesService internal constructor(private val api: ApiClient) : SaveChoicesService {

    override suspend fun collections(): List<SaveCollection>? =
        api.exchange(onFailure = { null }) { server -> CollectionsApi(server.baseUrl, this).names() }

    override suspend fun rules(): SaveRules? = api.exchange(onFailure = { null }) { server -> ImagesApi(server.baseUrl, this).rules() }

    override suspend fun create(name: String): NewCollectionResult = api.exchange(onFailure = {
        NewCollectionResult.Unavailable
    }) { server ->
        CollectionsApi(server.baseUrl, this).create(name, api.json)
    }
}

internal suspend fun CollectionsApi.names(): List<SaveCollection>? {
    val answer = listCollectionNames()
    return if (answer.success) answer.body().map { SaveCollection(it.id, it.name) } else refused("GET collection-names", answer.status)
}

internal suspend fun ImagesApi.rules(): SaveRules? {
    val answer = getSaveOptions()
    if (!answer.success) return refused("GET images/save-options", answer.status)
    return with(answer.body()) {
        SaveRules(limits.maxFileSize, limits.maxPixels, compression.maxSide, compression.quality, originalsAllowed)
    }
}

internal suspend fun CollectionsApi.create(name: String, json: Json): NewCollectionResult {
    val answer = createCollection(CollectionDetails(name))
    if (answer.success) return NewCollectionResult.Created(answer.body().let { SaveCollection(it.id, it.name) })
    return when (answer.response.apiErrorCode(json)) {
        "content.collection-name-taken" -> NewCollectionResult.Refused(NameProblem.TAKEN)
        "content.collection-name-reserved" -> NewCollectionResult.Refused(NameProblem.RESERVED)
        // The app never sends an empty name, so the server found it too long.
        "content.collection-name-invalid" -> NewCollectionResult.Refused(NameProblem.TOO_LONG)
        else -> refused("POST collections", answer.status) ?: NewCollectionResult.Unavailable
    }
}

private fun refused(request: String, status: Int): Nothing? {
    Reporter.warn("$request → $status", where = "SaveChoicesService")
    return null
}
