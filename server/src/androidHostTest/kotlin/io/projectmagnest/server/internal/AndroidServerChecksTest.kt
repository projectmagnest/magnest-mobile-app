package io.projectmagnest.server.internal

import io.projectmagnest.server.CertificateProblem
import java.net.ConnectException
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateNotYetValidException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MOB-CONN-3: which certificate problem it is, from the exceptions Android throws. */
class AndroidServerChecksTest {

    private val problems = AndroidCertificateProblems()

    private fun handshake(cause: Throwable) = SSLHandshakeException("handshake").apply { initCause(cause) }

    @Test
    fun `the three problems are told apart`() {
        val untrusted = CertificateException(CertPathValidatorException("Trust anchor for certification path not found."))

        assertEquals(CertificateProblem.NOT_TRUSTED, problems.of(handshake(untrusted)))
        assertEquals(CertificateProblem.EXPIRED, problems.of(handshake(CertificateException(CertificateExpiredException()))))
        assertEquals(CertificateProblem.EXPIRED, problems.of(handshake(CertificateNotYetValidException())))
        assertEquals(CertificateProblem.OTHER_NAME, problems.of(SSLPeerUnverifiedException("Hostname nas not verified")))
    }

    @Test
    fun `a server without tls and a refused connection are no certificate problems`() {
        assertNull(problems.of(SSLException("Unsupported or unrecognized SSL message")))
        assertNull(problems.of(SSLHandshakeException("wrong version number")))
        assertNull(problems.of(ConnectException("refused")))
    }
}
