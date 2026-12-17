package io.github.theprismsystem.romnibus

import android.content.Intent
import androidx.core.content.ContextCompat
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.pack.DataPackInstaller
import io.github.theprismsystem.romnibus.core.pack.DataPackSource
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.pack.PackCheck
import io.github.theprismsystem.romnibus.jobs.JobService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Checks for a newer data pack and installs it as a job. */
@DeviceOnly
class DataPackUpdates(
    private val app: RomnibusApp,
    private val source: DataPackSource,
) {
    /**
     * What the newest pack has for the library's [folders], in ES-DE's or RomM's names. Throws a DataPackException
     * when the pack can't be fetched, such as offline or rate limited.
     */
    suspend fun check(folders: Collection<String>): PackCheck =
        withContext(Dispatchers.IO) { DataPacks.check(source.latest(), app.dats.dats(), folders) }

    /** Queues the install and starts the job service, so call it while the app is in front. */
    fun install(check: PackCheck.Available): JobId {
        val steps = DataPackInstaller(app.packsDir).steps(check.release, check.files)
        val id = app.engine.enqueue(JOB_KIND, BatchId.random(), steps)
        ContextCompat.startForegroundService(app, Intent(app, JobService::class.java))
        return id
    }

    private companion object {
        const val JOB_KIND = "data-pack"
    }
}
