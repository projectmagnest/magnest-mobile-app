package io.projectmagnest.network.log

/**
 * Masks credentials in an HTTP log message (one line or many) **before** it reaches the Reporter (KERNEL-05): external reporters may
 * receive debug output, and a token in a breadcrumb is a token on a third party's server.
 *
 * Covers the example contract's secret-bearing JSON fields, the same names as URL or form parameters, and the
 * `Authorization` / `Cookie` headers. A value
 * keeps its first [VISIBLE_PREFIX] characters so two log lines can still be correlated ("is this the same
 * token?") without the value being usable. Add your backend's secret field names to [SECRET_FIELDS].
 *
 * Pure, so the masking contract is unit-tested.
 */
object HttpLogMasking {

    /** JSON field names whose string values are secrets. Matched case-insensitively. */
    val SECRET_FIELDS: Set<String> = setOf(
        "password",
        "accessToken",
        "refreshToken",
        "access_token",
        "refresh_token",
        "token",
        "secret",
        "otp",
        "codeVerifier",
        "code_verifier",
    )

    /**
     * JSON fields with what the user wrote or saved: titles, descriptions, names of collections, sources, and the user's own name. Nothing of
     * them is shown. The title of a problem goes as well; its code says the same.
     */
    private val PRIVATE_FIELDS =
        setOf("title", "description", "name", "fileName", "sourceUrl", "screenshotApp", "appName", "displayName", "username", "userName")

    /** Nobody signs in with these, but they say what the user saves: file names of other apps, and which app was on the screen. Nothing of them is shown. */
    private val PRIVATE_PARAMETERS = setOf("fileName", "screenshotApp")

    /**
     * A secret only as a URL or form parameter: the one-time code of a sign-in. In JSON the same name is the code of an error, which a
     * log must show, so the client that sends the one-time code logs no bodies.
     */
    private val SECRET_PARAMETERS: Set<String> = SECRET_FIELDS + "code"

    private const val VISIBLE_PREFIX = 4

    /** Below this length the prefix would give away too much of the secret, so nothing of it is shown. */
    private const val MIN_LENGTH_FOR_PREFIX = 12
    private const val MASK = "…(masked)"

    /** A JSON text with escaped quotes in it. Without its last quote too: a log may cut a long body. */
    private const val JSON_TEXT = "\"[^\"\\\\]*+(?:\\\\.[^\"\\\\]*+)*+\"?"

    private val jsonField = Regex(
        "\"(" + SECRET_FIELDS.joinToString("|") { Regex.escape(it) } + ")\"(\\s*:\\s*)\"([^\"]*)\"",
        RegexOption.IGNORE_CASE,
    )
    private val privateField = Regex(
        "\"(" + PRIVATE_FIELDS.joinToString("|") { Regex.escape(it) } + ")\"(\\s*:\\s*)$JSON_TEXT",
        RegexOption.IGNORE_CASE,
    )
    private val secretParameter = parameter(SECRET_PARAMETERS)
    private val privateParameter = parameter(PRIVATE_PARAMETERS)

    /** Anywhere at the start of a line, also behind the arrow some log formats put before a header. */
    private val header = Regex(
        "^((?:-> )?(?:Authorization|Proxy-Authorization|Cookie|Set-Cookie):[ \\t]*)(.+)$",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )

    fun mask(message: String): String = message
        .let { text -> header.replace(text) { m -> m.groupValues[1] + maskValue(m.groupValues[2]) } }
        .let { text -> secretParameter.replace(text) { m -> m.groupValues[1] + maskValue(m.groupValues[2]) } }
        .let { text -> privateParameter.replace(text) { m -> m.groupValues[1] + MASK } }
        .let { text ->
            jsonField.replace(text) { m -> "\"${m.groupValues[1]}\"${m.groupValues[2]}\"${maskValue(m.groupValues[3])}\"" }
        }
        .let { text -> privateField.replace(text) { m -> "\"${m.groupValues[1]}\"${m.groupValues[2]}\"$MASK\"" } }

    private fun parameter(names: Set<String>) = Regex(
        "([?&\\s](?:" + names.joinToString("|") { Regex.escape(it) } + ")=)([^&\\s\"]+)",
        RegexOption.IGNORE_CASE,
    )

    private fun maskValue(value: String): String {
        // Keep a scheme word ("Bearer ") readable; mask what follows it.
        val scheme = value.substringBefore(' ', missingDelimiterValue = "")
        val hasScheme = scheme.isNotEmpty() && scheme.none { it == '=' || it == ';' }
        val secret = if (hasScheme) value.substringAfter(' ') else value
        val prefix = if (hasScheme) "$scheme " else ""
        val visible = if (secret.length >= MIN_LENGTH_FOR_PREFIX) secret.take(VISIBLE_PREFIX) else ""
        return prefix + visible + MASK
    }
}
