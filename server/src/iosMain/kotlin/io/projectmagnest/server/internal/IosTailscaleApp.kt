package io.projectmagnest.server.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

/** Not available yet. Nobody asks: iOS does not say whether Tailscale is off (`LinkStatus.vpnAddresses`). */
@Inject
@ContributesBinding(AppScope::class)
class IosTailscaleApp internal constructor() : TailscaleApp {
    override fun isInstalled(): Boolean = false
    override fun turnOn() = Unit
    override fun open() = Unit
    override fun get() = Unit
}
