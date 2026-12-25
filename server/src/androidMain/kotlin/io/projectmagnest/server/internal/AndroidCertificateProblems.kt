package io.projectmagnest.server.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.projectmagnest.server.CertificateProblem
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateNotYetValidException
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * Reads the causes of a failed TLS handshake. Android wraps what the certificate check says in several layers, and a server that does
 * not speak TLS at all also fails with an `SSLException`: only the causes tell them apart.
 */
@Inject
@ContributesBinding(AppScope::class)
class AndroidCertificateProblems internal constructor() : CertificateProblems {

    override fun of(failure: Throwable): CertificateProblem? {
        // A chain can contain itself.
        val causes = generateSequence(failure) { it.cause }.take(MAX_DEPTH).toList()
        return when {
            causes.any { it is SSLPeerUnverifiedException } -> CertificateProblem.OTHER_NAME
            // "Not yet valid" is usually a wrong clock, on the phone or the server; to the user both are about dates.
            causes.any { it is CertificateExpiredException || it is CertificateNotYetValidException || it.isExpiry() } ->
                CertificateProblem.EXPIRED
            causes.any { it is CertificateException || it is CertPathValidatorException } -> CertificateProblem.NOT_TRUSTED
            else -> null
        }
    }

    private fun Throwable.isExpiry(): Boolean = this is CertPathValidatorException &&
        (reason == CertPathValidatorException.BasicReason.EXPIRED || reason == CertPathValidatorException.BasicReason.NOT_YET_VALID)

    private companion object {
        const val MAX_DEPTH = 10
    }
}
