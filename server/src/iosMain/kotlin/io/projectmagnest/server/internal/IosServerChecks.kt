package io.projectmagnest.server.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.projectmagnest.server.CertificateProblem

/** Not available yet on iOS. It refuses every signature, so the app connects to no server there instead of to an unchecked one. */
@Inject
@ContributesBinding(AppScope::class)
class UnavailableSignatureVerifier internal constructor() : SignatureVerifier {
    override fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean = false
}

/** Not available yet on iOS: a refused certificate counts as "nothing answers". */
@Inject
@ContributesBinding(AppScope::class)
class UnavailableCertificateProblems internal constructor() : CertificateProblems {
    override fun of(failure: Throwable): CertificateProblem? = null
}
