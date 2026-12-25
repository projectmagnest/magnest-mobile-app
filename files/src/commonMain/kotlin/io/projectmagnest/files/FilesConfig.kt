package io.projectmagnest.files

import io.projectmagnest.network.server.Server

/**
 * Where server-stored files (avatars, attachments, photos) are fetched from. Provided by the host (`FilesBindings` in `:shared`),
 * this module never assumes a host (MOD-15).
 *
 * @param filesPath the path files are served under, relative to the base URL. `v1/files/` is the example contract's: adapt it.
 * @param baseUrl the files host of a server. The API's own by default; files that move to a CDN change only this. Credentials are
 *   attached to the **server's** origin only, so a CDN gets none.
 */
class FilesConfig(
    val filesPath: String = "v1/files/",
    val baseUrl: (Server) -> String = Server::baseUrl,
)
