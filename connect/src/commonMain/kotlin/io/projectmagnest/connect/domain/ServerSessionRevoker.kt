package io.projectmagnest.connect.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.projectmagnest.apiclient.apis.AppTokenApi
import io.projectmagnest.auth.SessionRevoker
import io.projectmagnest.network.ApiClient

/** "Sign out" ends the access on the server too (MOB-CONN-10). */
@Inject
@ContributesIntoSet(AppScope::class)
class ServerSessionRevoker internal constructor(private val api: ApiClient) : SessionRevoker {

    override suspend fun revoke(): Boolean = api.exchange(onFailure = { false }) { server ->
        tokenHasEnded(AppTokenApi(server.baseUrl, this).revokeCurrentAppToken().status)
    }
}

/** Only a success, or 401 because it had ended before. Any other refusal leaves a token that still works. */
internal fun tokenHasEnded(status: Int): Boolean =
    HttpStatusCode.fromValue(status).isSuccess() || status == HttpStatusCode.Unauthorized.value
