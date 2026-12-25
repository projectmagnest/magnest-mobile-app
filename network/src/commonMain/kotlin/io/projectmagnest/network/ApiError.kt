package io.projectmagnest.network

import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import io.projectmagnest.network.dto.ApiErrorDetailsDto
import io.projectmagnest.network.dto.ApiErrorResponseDto

/**
 * The body as [T]. Throws `SerializationException` for an empty or foreign body, which [ApiClient] turns into the endpoint's
 * failure: a 2xx without a usable body is never a success with defaults (DATA-12).
 *
 * `response.body<T>()` works too, but it picks a converter by the content type and fails on a server that labels JSON wrongly.
 */
suspend inline fun <reified T> HttpResponse.decode(json: Json): T = json.decodeFromString(bodyAsText())

/**
 * The error envelope of this response, or `null` when the body is absent or is something else (an empty 401, the HTML page of
 * a proxy). Never throws.
 *
 * Call it **once** per response and keep the result in a local (DATA-14). In [ApiClient] error bodies are in memory and a
 * second read happens to work; on a streamed response it yields nothing and misclassifies the answer.
 */
suspend fun HttpResponse.apiError(json: Json): ApiErrorDetailsDto? =
    try {
        parseApiError(bodyAsText(), json)
    } catch (_: IOException) {
        null
    }

/** The raw wire code of the error, or `null`. Features map it to their own vocabulary (NET-09). See [apiError]. */
suspend fun HttpResponse.apiErrorCode(json: Json): String? = apiError(json)?.error

/** The example contract's error shape. A backend with another one (RFC 9457 `problem+json`, say) replaces this function. */
internal fun parseApiError(body: String, json: Json): ApiErrorDetailsDto? =
    try {
        body.takeIf { it.isNotBlank() }?.let { json.decodeFromString<ApiErrorResponseDto>(it).error }
    } catch (_: SerializationException) {
        null
    }
