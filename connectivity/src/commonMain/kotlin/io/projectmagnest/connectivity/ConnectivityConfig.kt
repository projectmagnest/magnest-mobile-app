package io.projectmagnest.connectivity

/**
 * What the probe asks the current server for.
 *
 * @param healthPath relative to the server's base URL (`health`, `v1/health`). It must answer 2xx without credentials.
 */
data class ConnectivityConfig(val healthPath: String)
