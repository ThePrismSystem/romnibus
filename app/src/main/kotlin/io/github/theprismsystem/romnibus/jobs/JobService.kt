package io.github.theprismsystem.romnibus.jobs

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.core.jobs.JobState

/**
 * Keeps the process alive while the job queue runs, and stops once it's empty. Android 12 and
 * later refuse to start it from the background, so queued work resumes on the next open.
 */
@DeviceOnly
class JobService : LifecycleService() {
    private val app get() = application as RomnibusApp

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        super.onStartCommand(intent, flags, startId)
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        // stopSelf(startId) does nothing once the service has been started again, so the end of
        // an earlier pass can't stop the service a later start needs.
        app.jobRunner.start(onIdle = { stopSelf(startId) })
        return START_NOT_STICKY
    }

    // Android 15 stops a data sync service after six hours. The step in progress stays running
    // in the journal, and the next start reconciles it.
    override fun onTimeout(
        startId: Int,
        fgsType: Int,
    ) {
        app.jobRunner.stop()
        stopSelf()
    }

    private fun notification(): Notification {
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat
                .Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(getString(R.string.jobs_channel_name))
                .build(),
        )
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(getString(R.string.jobs_notification_title))
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "jobs"
        private const val NOTIFICATION_ID = 1

        /** Starts the service when there are jobs queued or left running. */
        fun startIfWork(context: Context) {
            val app = context.applicationContext as RomnibusApp
            if (app.journal.jobs(JobState.QUEUED, JobState.RUNNING).isNotEmpty()) {
                ContextCompat.startForegroundService(context, Intent(context, JobService::class.java))
            }
        }
    }
}
