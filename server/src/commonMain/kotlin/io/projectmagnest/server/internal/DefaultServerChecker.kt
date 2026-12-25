package io.projectmagnest.server.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withTimeoutOrNull
import io.projectmagnest.apiclient.models.ServerInfo
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerCheck
import io.projectmagnest.server.ServerChecker
import io.projectmagnest.server.TypedAddress

@Inject
@ContributesBinding(AppScope::class)
class DefaultServerChecker internal constructor(
    private val probe: ServerProbe,
    private val homeNetwork: HomeNetworkGuard,
) : ServerChecker {

    override suspend fun check(typed: String): ServerCheck = when (val address = TypedAddress.parse(typed)) {
        TypedAddress.Invalid -> ServerCheck.InvalidAddress
        TypedAddress.NeedsHttps -> ServerCheck.NeedsHttps
        is TypedAddress.Candidates -> checkAll(address.addresses)
    }

    override suspend fun proves(address: ServerAddress, identityKey: String): Boolean =
        withTimeoutOrNull(TIMEOUT_MILLIS) { probe.proves(address, identityKey) } == ProbeAnswer.Answer(true)

    private suspend fun checkAll(candidates: List<ServerAddress>): ServerCheck {
        // They differ only in the scheme, so one answer holds for all.
        val host = candidates.first()
        if (withTimeoutOrNull(TIMEOUT_MILLIS) { homeNetwork.blocks(host) } == true) return ServerCheck.HomeNetworkNotAllowed(host)
        var result: ServerCheck = ServerCheck.NoAnswer
        for (address in candidates) {
            when (val check = withTimeoutOrNull(TIMEOUT_MILLIS) { check(address) } ?: ServerCheck.NoAnswer) {
                ServerCheck.NoAnswer -> Unit
                // Another service may own the HTTPS port while Magnest uses the one of plain HTTP.
                ServerCheck.NotMagnest -> result = check
                // Also a bad certificate: falling back to plain HTTP would turn it into no protection at all (MOB-CONN-3).
                else -> return check
            }
        }
        return result
    }

    private suspend fun check(address: ServerAddress): ServerCheck = when (val info = probe.info(address)) {
        ProbeAnswer.NoAnswer -> ServerCheck.NoAnswer
        ProbeAnswer.NotMagnest -> ServerCheck.NotMagnest
        is ProbeAnswer.BadCertificate -> ServerCheck.BadCertificate(info.problem)
        is ProbeAnswer.Answer -> judge(address, info.value)
    }

    private suspend fun judge(address: ServerAddress, info: ServerInfo): ServerCheck {
        val identityKey = info.identity?.publicKey
        return when {
            identityKey == null || !knowsThisApp(info.apiVersion) -> ServerCheck.TooOld
            info.httpsRequired == true -> ServerCheck.UseHttpsAddress
            info.setupOpen == true -> ServerCheck.SetupNotFinished
            else -> when (val proof = probe.proves(address, identityKey)) {
                is ProbeAnswer.Answer -> if (proof.value) ServerCheck.Ready(address, identityKey) else ServerCheck.NotMagnest
                ProbeAnswer.NoAnswer -> ServerCheck.NoAnswer
                ProbeAnswer.NotMagnest -> ServerCheck.NotMagnest
                is ProbeAnswer.BadCertificate -> ServerCheck.BadCertificate(proof.problem)
            }
        }
    }

    internal companion object {
        /** Per scheme: a home server that drops requests to the HTTPS port must not keep the user waiting for long. */
        const val TIMEOUT_MILLIS = 5_000L

        /** The first API that lets this app sign in. A later major version stays compatible for the app, by the server's own promise. */
        private const val MIN_MAJOR = 1
        private const val MIN_MINOR = 4

        fun knowsThisApp(apiVersion: String): Boolean {
            val (major, minor) = apiVersion.split('.').map { it.toIntOrNull() }.let { it.getOrNull(0) to it.getOrNull(1) }
            if (major == null || minor == null) return false
            return major > MIN_MAJOR || (major == MIN_MAJOR && minor >= MIN_MINOR)
        }
    }
}
