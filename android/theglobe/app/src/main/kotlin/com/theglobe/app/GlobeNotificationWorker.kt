package com.theglobe.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.SeerrRequestStatus
import com.theglobe.core.model.ServiceType
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class GlobeNotificationWorker(
    private val appContext: Context,
    params: WorkerParameters,
    private val repository: GlobeRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = repository.settingsFlow.first()
        val prefs = settings.notifications
        if (!prefs.enabled) return Result.success()

        ensureChannel(appContext)

        val notifications = mutableListOf<Pair<String, String>>()

        if (prefs.onHealthIssue) {
            val health = repository.observeHealthIssues().first()
                .filter { it.serviceType !in prefs.mutedServiceTypes }
            if (health.isNotEmpty()) {
                val first = health.first()
                notifications += "Health Warning · ${first.serviceType.displayName}" to first.message
            }
        }

        if (prefs.onFailedDownload || prefs.onImported || prefs.onGrabbed) {
            val history = repository.observeRecentHistory().first()
                .filter { it.serviceType !in prefs.mutedServiceTypes }
            history.firstOrNull { prefs.onFailedDownload && it.eventType.contains("Failed", true) }?.let {
                notifications += "Download Failed · ${it.serviceType.displayName}" to it.mediaTitle
            }
        }

        if (prefs.onNewRequest && ServiceType.SEERR !in prefs.mutedServiceTypes) {
            repository.getSeerrData().onSuccess { (_, reqs) ->
                val pending = reqs.count { it.status == SeerrRequestStatus.PENDING }
                if (pending > 0) {
                    notifications += "Seerr Requests" to "$pending pending request(s) awaiting approval"
                }
            }
        }

        if (canPostNotifications(appContext)) {
            notifications.forEachIndexed { idx, (title, text) ->
                val notif = NotificationCompat.Builder(appContext, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()
                try {
                    NotificationManagerCompat.from(appContext).notify(4000 + idx, notif)
                } catch (_: SecurityException) {
                    // User revoked POST_NOTIFICATIONS at runtime
                }
            }
        }
        return Result.success()
    }

    private fun canPostNotifications(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    companion object {
        const val CHANNEL_ID = "theglobe_alerts"
        const val WORK_NAME = "theglobe_periodic_alerts"

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Media Stack Alerts",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Grabbed releases, imports, failed downloads, health warnings, and Seerr requests."
            }
            nm.createNotificationChannel(channel)
        }
    }
}

object GlobeNotificationScheduler {
    fun ensureScheduled(context: Context, intervalMinutes: Long = 30L) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<GlobeNotificationWorker>(
            intervalMinutes.coerceAtLeast(15L),
            TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            GlobeNotificationWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
