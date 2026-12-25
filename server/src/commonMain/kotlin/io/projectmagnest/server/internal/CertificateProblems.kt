package io.projectmagnest.server.internal

import io.projectmagnest.server.CertificateProblem

/** Tells a refused certificate from every other failed connection. Each platform reports it with exceptions of its own. */
interface CertificateProblems {
    /** `null` when [failure] is not about a certificate. */
    fun of(failure: Throwable): CertificateProblem?
}
