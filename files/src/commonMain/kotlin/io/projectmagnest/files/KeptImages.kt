package io.projectmagnest.files

/**
 * Images that stay on the phone, so they can be seen without a connection. `:images` implements it; declared here, because domain
 * modules may not depend on `:images` (IMG-01).
 */
interface KeptImages {
    /** Loads what is not on the phone yet. Gives up quietly when the server is out of reach. */
    suspend fun keep(urls: List<String>)

    /** Removes these from the phone. */
    suspend fun remove(urls: List<String>)

    /** Removes every image from the phone. */
    suspend fun clear()
}
