package io.projectmagnest.network.dto

import kotlinx.serialization.Serializable

/**
 * The body of every error of the Magnest server: RFC 9457 `application/problem+json` with a stable [code].
 *
 * Declared here and not taken from the generated client, because this module knows no endpoint.
 */
@Serializable
data class ProblemDto(
    /** `<context>.<error>`, the only part an app decides by. Features map it onto their own vocabulary (DATA-24). */
    val code: String,
    /** English, for logs. Never shown to the user. */
    val title: String? = null,
    val detail: String? = null,
    /** With status 429: when to try again. */
    val retryAfterSeconds: Int? = null,
)
