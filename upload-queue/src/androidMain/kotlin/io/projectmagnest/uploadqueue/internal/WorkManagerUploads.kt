package io.projectmagnest.uploadqueue.internal

import io.projectmagnest.uploadqueue.UploadSettings
import android.content.Context
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.withTimeoutOrNull
import io.projectmagnest.libcommon.startup.StartupTask
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Rounds of WorkManager: one job after another, never two. A job is without a foreground service, so it needs no notification and works
 * when the user refuses them; what does not fit into one job goes on in the next.
 *
 * Its condition is a network, not "internet": a home server is reachable in a Wi-Fi without internet and through a VPN.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<BackgroundUploads>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class WorkManagerUploads internal constructor(
    private val context: Context,
    private val settings: UploadSettings,
    // A function: the round is the engine, which needs this class.
    private val round: () -> UploadRound,
) : BackgroundUploads,
    StartupTask {

    /** Here and not by WorkManager's own start-up code, so that a job finds the app's objects. It runs before any job can. */
    override fun start() {
        val factory = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker? =
                when (workerClassName) {
                    UploadWorker::class.java.name -> UploadWorker(appContext, workerParameters, round(), ::continueLater)
                    else -> null
                }
        }
        WorkManager.initialize(context, Configuration.Builder().setWorkerFactory(factory).build())
    }

    override fun schedule(isNew: Boolean) =
        enqueue(if (isNew) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, tries = 0, after = Duration.ZERO)

    /** @param tries rounds in a row that found no way to the server. */
    private fun continueLater(tries: Int) {
        val longer = FIRST_PAUSE * (1 shl (tries - 1).coerceIn(0, MOST_DOUBLINGS))
        val pause = if (tries == 0) Duration.ZERO else longer.coerceAtMost(LONGEST_PAUSE)
        enqueue(ExistingWorkPolicy.APPEND_OR_REPLACE, tries, pause)
    }

    private fun enqueue(policy: ExistingWorkPolicy, tries: Int, after: Duration) {
        val request = OneTimeWorkRequest.Builder(UploadWorker::class.java)
            .setConstraints(Constraints.Builder().setRequiredNetworkRequest(network(), NetworkType.CONNECTED).build())
            .setInputData(workDataOf(UploadWorker.TRIES to tries))
            .apply {
                if (after > Duration.ZERO) {
                    setInitialDelay(after.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Before Android 12 this would be a foreground service, which needs a notification.
                    setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                }
            }
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
    }

    /** Not "with internet", and also a VPN. With "Wi-Fi only", one of the two transports is enough. */
    private fun network() = NetworkRequest.Builder().removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).apply {
        if (settings.wifiOnly.value == true) {
            addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
        }
    }.build()

    private companion object {
        const val NAME = "uploads"
        val FIRST_PAUSE = 30.seconds
        val LONGEST_PAUSE = 15.minutes
        const val MOST_DOUBLINGS = 5
    }
}

/** Keeps the process alive while the engine sends. */
internal class UploadWorker(
    context: Context,
    private val parameters: WorkerParameters,
    private val round: UploadRound,
    private val continueLater: (tries: Int) -> Unit,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        // Android stops a job after ten minutes; better to end before and go on in the next one.
        when (withTimeoutOrNull(LONGEST) { round.run() }) {
            null -> continueLater(0)
            true -> continueLater(parameters.inputData.getInt(TRIES, 0) + 1)
            false -> Unit
        }
        return Result.success()
    }

    companion object {
        const val TRIES = "tries"
        private val LONGEST = 8.minutes
    }
}
