package io.projectmagnest.server.internal

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.DnsResolver
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.server.HomeNetworkAccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.InetAddress
import kotlin.coroutines.resume

/** The permission `ACCESS_LOCAL_NETWORK`. Taking it away in the settings ends the app, so only a "yes" can arrive while it runs. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class AndroidHomeNetworkAccess internal constructor(private val context: Context) : HomeNetworkAccess {

    private val mIsAllowed = MutableStateFlow(read())
    override val isAllowed: StateFlow<Boolean> = mIsAllowed.asStateFlow()

    override fun refresh() {
        mIsAllowed.value = read()
    }

    private fun read(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
        context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
}

/**
 * Through `DnsResolver`, because `InetAddress` cannot be cancelled and would hold up the time limit of a check. Older Android versions
 * have no permission for the home network, so nobody asks for a name there.
 */
@Inject
@ContributesBinding(AppScope::class)
class AndroidNameLookup internal constructor(private val context: Context) : NameLookup {

    override suspend fun ipsOf(host: String): List<String> =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) emptyList() else query(host)

    @RequiresApi(Build.VERSION_CODES.CINNAMON_BUN)
    private suspend fun query(host: String): List<String> = suspendCancellableCoroutine { continuation ->
        val cancellation = CancellationSignal()
        continuation.invokeOnCancellation { cancellation.cancel() }
        val callback = object : DnsResolver.Callback<List<InetAddress>> {
            override fun onAnswer(answer: List<InetAddress>, rcode: Int) = continuation.resume(answer.mapNotNull { it.hostAddress })
            override fun onError(error: DnsResolver.DnsException) = continuation.resume(emptyList())
        }
        DnsResolver(context, null).query(null, host, DnsResolver.FLAG_EMPTY, Runnable::run, cancellation, callback)
    }
}
