package io.projectmagnest.auth

/**
 * The precise reason the **backend** gives for ending a session. In the example contract it is `error.details.reason` of the 401,
 * the lower-case constant name. An unknown value maps to `null` and the coarse [AuthState.Reason] is shown: a new server reason
 * must never crash the app (DATA-21).
 */
enum class SessionEndReason {
    /** Ended by inactivity. */
    IDLE_TIMEOUT,

    /** The token's maximum lifetime was reached. */
    MAX_LIFETIME,

    /** An administrator changed the user's access, or the password was reset. */
    ACCESS_CHANGED,

    /** The user signed in on another device. */
    NEW_LOGIN,

    /** The user removed this device's session from another one: no notice. */
    LOGOUT,
    ;

    companion object {
        fun fromWire(reason: String?): SessionEndReason? = entries.firstOrNull { it.name.lowercase() == reason }
    }
}
