package io.projectmagnest.connect.domain

import dev.zacsweers.metro.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.projectmagnest.auth.store.SecureStore
import io.projectmagnest.libcommon.security.secureRandomBytes
import io.projectmagnest.libcommon.security.sha256
import kotlin.io.encoding.Base64

/**
 * One sign-in on the server's page (OAuth authorization code with PKCE, RFC 7636). The [verifier] never leaves the app before the code
 * is exchanged, so a code that another app catches is useless.
 */
@Serializable
internal data class SignInAttempt(val baseUrl: String, val identityKey: String, val verifier: String, val state: String) {

    fun pageUrl(): String = URLBuilder(baseUrl).apply {
        appendPathSegments("connect")
        parameters.append("response_type", "code")
        parameters.append("client_id", AppClient.ID)
        parameters.append("platform", AppClient.PLATFORM)
        parameters.append("redirect_uri", AppClient.REDIRECT_URI)
        parameters.append("scope", AppClient.SCOPES)
        parameters.append("code_challenge", base64.encode(sha256(verifier.encodeToByteArray())))
        parameters.append("code_challenge_method", "S256")
        parameters.append("state", state)
    }.buildString()

    /** Never the verifier. */
    override fun toString(): String = "SignInAttempt($baseUrl)"

    companion object {
        private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        private const val SECRET_BYTES = 32

        fun create(baseUrl: String, identityKey: String) = SignInAttempt(baseUrl, identityKey, verifier = secret(), state = secret())

        private fun secret(): String = base64.encode(secureRandomBytes(SECRET_BYTES))
    }
}

/** Keeps the running sign-in on the phone, encrypted: Android may end the app while the browser is in front. */
@Inject
class SignInAttemptStore internal constructor(private val store: SecureStore, private val json: Json) {

    internal suspend fun write(attempt: SignInAttempt) = store.write(KEY, json.encodeToString(attempt))

    internal suspend fun read(): SignInAttempt? = store.read(KEY)?.let {
        try {
            json.decodeFromString<SignInAttempt>(it)
        } catch (_: SerializationException) {
            null
        }
    }

    internal suspend fun delete() = store.delete(KEY)

    private companion object {
        const val KEY = "sign-in"
    }
}
