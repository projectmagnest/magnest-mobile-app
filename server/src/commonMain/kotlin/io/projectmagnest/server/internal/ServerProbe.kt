package io.projectmagnest.server.internal

import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import io.projectmagnest.apiclient.apis.ServerApi
import io.projectmagnest.apiclient.infrastructure.HttpResponse
import io.projectmagnest.apiclient.models.IdentityProofRequest
import io.projectmagnest.apiclient.models.ServerInfo
import io.projectmagnest.libcommon.security.secureRandomBytes
import io.projectmagnest.server.CertificateProblem
import io.projectmagnest.server.ServerAddress
import kotlin.io.encoding.Base64

internal sealed interface ProbeAnswer<out T> {
    data class Answer<T>(val value: T) : ProbeAnswer<T>
    data object NoAnswer : ProbeAnswer<Nothing>
    data object NotMagnest : ProbeAnswer<Nothing>
    data class BadCertificate(val problem: CertificateProblem) : ProbeAnswer<Nothing>
}

/**
 * The two public questions to an address nobody trusts yet.
 *
 * @param http a client of `ServerHttpClientFactory.createUntrusted`: it carries no token.
 */
internal class ServerProbe(
    private val http: HttpClient,
    private val signatures: SignatureVerifier,
    private val certificates: CertificateProblems,
) {

    suspend fun info(address: ServerAddress): ProbeAnswer<ServerInfo> = ask(address) { getServerInfo() }

    /** Whether the server at [address] holds the private key that belongs to [identityKey] (MOB-CONN-6). */
    suspend fun proves(address: ServerAddress, identityKey: String): ProbeAnswer<Boolean> {
        val nonce = base64.encode(secureRandomBytes(NONCE_BYTES))
        return when (val answer = ask(address) { proveServerIdentity(IdentityProofRequest(nonce)) }) {
            // Checked with the key the app knows. The key in the answer proves nothing and is not looked at.
            is ProbeAnswer.Answer -> ProbeAnswer.Answer(isSignedBy(identityKey, nonce, answer.value.signature))
            ProbeAnswer.NoAnswer -> ProbeAnswer.NoAnswer
            ProbeAnswer.NotMagnest -> ProbeAnswer.NotMagnest
            is ProbeAnswer.BadCertificate -> answer
        }
    }

    private fun isSignedBy(identityKey: String, nonce: String, signature: String): Boolean = try {
        signatures.verify(base64.decode(identityKey), (PROOF_PREFIX + nonce).encodeToByteArray(), base64.decode(signature))
    } catch (_: IllegalArgumentException) {
        false // not base64url
    }

    // Whatever the engine throws (each platform has its own types) means the same here: no answer.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T : Any> ask(address: ServerAddress, request: suspend ServerApi.() -> HttpResponse<T>): ProbeAnswer<T> = try {
        val response = ServerApi(address.baseUrl, http).request()
        when {
            response.success -> ProbeAnswer.Answer(response.body())
            // A proxy whose Magnest is down, or a Magnest that is asked too often.
            response.status in BUSY -> ProbeAnswer.NoAnswer
            else -> ProbeAnswer.NotMagnest
        }
    } catch (_: NoTransformationFoundException) {
        ProbeAnswer.NotMagnest
    } catch (_: ContentConvertException) {
        ProbeAnswer.NotMagnest
    } catch (_: SerializationException) {
        ProbeAnswer.NotMagnest
    } catch (e: Exception) {
        // Only our own cancellation is one; Ktor's timeout is a missing answer.
        currentCoroutineContext().ensureActive()
        certificates.of(e)?.let { ProbeAnswer.BadCertificate(it) } ?: ProbeAnswer.NoAnswer
    }

    private companion object {
        val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

        /** The server's key signs nothing without this prefix. */
        const val PROOF_PREFIX = "magnest-identity-v1\n"
        const val NONCE_BYTES = 32
        val BUSY = setOf(429, 502, 503, 504)
    }
}
