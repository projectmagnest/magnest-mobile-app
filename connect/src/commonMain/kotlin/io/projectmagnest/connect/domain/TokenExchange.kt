package io.projectmagnest.connect.domain

import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.serialization.ContentConvertException
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import io.projectmagnest.apiclient.apis.AppTokenApi
import io.projectmagnest.apiclient.models.AppTokenRequest
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag

/** What the server gives for the one-time code. */
internal class TokenGrant(val token: String, val userId: String, val userName: String, val identityKey: String)

/** Exchanges the one-time code for the token. */
internal interface TokenExchange {
    /** `null` when the server cannot be reached or refuses. A code works once, so there is no second try. */
    suspend fun exchange(attempt: SignInAttempt, code: String): TokenGrant?
}

/** @param http a client that carries no token and **logs no bodies**: both directions hold secrets. */
internal class KtorTokenExchange(private val http: HttpClient) : TokenExchange {

    private val logTag = logTag()

    override suspend fun exchange(attempt: SignInAttempt, code: String): TokenGrant? = try {
        val request = AppTokenRequest(
            grantType = "authorization_code",
            code = code,
            redirectUri = AppClient.REDIRECT_URI,
            clientId = AppClient.ID,
            codeVerifier = attempt.verifier,
        )
        val response = AppTokenApi(attempt.baseUrl, http).createAppToken(request)
        if (response.success) {
            // Mapped at once: the generated class prints the token.
            response.body().let { TokenGrant(it.accessToken, it.user.userId, it.user.displayName, it.serverIdentity.publicKey) }
        } else {
            null.also { Reporter.warn("the server refused the sign-in: ${response.status}", where = logTag) }
        }
    } catch (_: IOException) {
        failed()
    } catch (_: SerializationException) {
        failed()
    } catch (_: ContentConvertException) {
        failed()
    } catch (_: NoTransformationFoundException) {
        failed()
    }

    /** Without the exception: the message of one that could not read the answer quotes it. */
    private fun failed(): TokenGrant? = null.also { Reporter.warn("the sign-in got no usable answer", where = logTag) }
}
