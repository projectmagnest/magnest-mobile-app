package io.projectmagnest.server

import kotlinx.coroutines.flow.Flow

/** The version of the API that a server speaks. */
data class ApiVersion(val major: Int, val minor: Int) : Comparable<ApiVersion> {

    override fun compareTo(other: ApiVersion) = compareValuesBy(this, other, ApiVersion::major, ApiVersion::minor)

    companion object {
        /** `null` when it is not a version. The third number changes nothing for clients. */
        fun parse(text: String): ApiVersion? {
            val (major, minor) = text.split('.').map { it.toIntOrNull() }.let { it.getOrNull(0) to it.getOrNull(1) }
            return if (major == null || minor == null) null else ApiVersion(major, minor)
        }
    }
}

/** What the app's server can do. */
interface ServerVersion {

    /**
     * The version the server said last, also from before this start of the app. `null` as long as it is not known: then offer only what every
     * server has that this app connects to. The first value comes when what is stored has been read. A later major version stays compatible for the app, by the server's own promise.
     */
    val api: Flow<ApiVersion?>
}
