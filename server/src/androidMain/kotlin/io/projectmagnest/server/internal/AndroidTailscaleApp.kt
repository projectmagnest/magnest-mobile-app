package io.projectmagnest.server.internal

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag

/**
 * Tailscale's own entry points for other apps, from its public source (`AutomationActivity`, `IPNReceiver`). The activity is invisible and
 * works although Android put Tailscale to sleep; versions without it have the receiver only. When Tailscale cannot connect by itself, the
 * activity opens the Tailscale app.
 */
@Inject
@ContributesBinding(AppScope::class)
class AndroidTailscaleApp internal constructor(private val context: Context) : TailscaleApp {

    private val logTag = logTag()

    override fun isInstalled(): Boolean = launchIntent() != null

    override fun turnOn() {
        if (start(Intent(ACTION_CONNECT).setPackage(PACKAGE))) return
        context.sendBroadcast(Intent(ACTION_CONNECT).setClassName(PACKAGE, "$PACKAGE.IPNReceiver"))
    }

    override fun open() {
        launchIntent()?.let(::start)
    }

    override fun get() {
        // The phone's store; without one, Tailscale's page, which names all sources.
        if (!start(view("market://details?id=$PACKAGE"))) start(view("https://tailscale.com/download/android"))
    }

    private fun launchIntent(): Intent? = context.packageManager.getLaunchIntentForPackage(PACKAGE)

    private fun view(address: String) = Intent(Intent.ACTION_VIEW, Uri.parse(address))

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        Reporter.debug("nobody handles ${intent.action}: ${e::class.simpleName}", where = logTag)
        false
    } catch (e: SecurityException) {
        Reporter.warn("not allowed to start ${intent.action}", e, where = logTag)
        false
    }

    private companion object {
        const val PACKAGE = "com.tailscale.ipn"
        const val ACTION_CONNECT = "com.tailscale.ipn.CONNECT_VPN"
    }
}
