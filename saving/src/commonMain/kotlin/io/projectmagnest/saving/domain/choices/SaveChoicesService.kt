package io.projectmagnest.saving.domain.choices

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.projectmagnest.apiclient.apis.CollectionsApi
import io.projectmagnest.apiclient.apis.ImagesApi
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.network.ApiClient

interface SaveChoicesService {
    /** `null` when the server gives no usable answer. */
    suspend fun collections(): List<SaveCollection>?
    suspend fun rules(): SaveRules?
}

/** `GET collection-names`, `GET images/save-options`. An ended session is noticed by `:auth`, not here. */
@Inject
@ContributesBinding(AppScope::class)
class ApiSaveChoicesService internal constructor(private val api: ApiClient) : SaveChoicesService {

    override suspend fun collections(): List<SaveCollection>? =
        api.exchange(onFailure = { null }) { server -> CollectionsApi(server.baseUrl, this).names() }

    override suspend fun rules(): SaveRules? = api.exchange(onFailure = { null }) { server -> ImagesApi(server.baseUrl, this).rules() }
}

internal suspend fun CollectionsApi.names(): List<SaveCollection>? {
    val answer = listCollectionNames()
    return if (answer.success) {
        answer.body().map {
            SaveCollection(it.id, it.name, it.hidden == true)
        }
    } else {
        refused("GET collection-names", answer.status)
    }
}

internal suspend fun ImagesApi.rules(): SaveRules? {
    val answer = getSaveOptions()
    if (!answer.success) return refused("GET images/save-options", answer.status)
    return with(answer.body()) {
        SaveRules(limits.maxFileSize, limits.maxPixels, compression.maxSide, compression.quality, originalsAllowed)
    }
}

private fun refused(request: String, status: Int): Nothing? {
    Reporter.warn("$request → $status", where = "SaveChoicesService")
    return null
}
