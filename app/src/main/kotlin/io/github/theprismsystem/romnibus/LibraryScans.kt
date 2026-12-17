package io.github.theprismsystem.romnibus

import android.content.Intent
import androidx.core.content.ContextCompat
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.library.LibraryRoot
import io.github.theprismsystem.romnibus.core.library.LibraryScanner
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.jobs.JobService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Adds library roots and scans them as jobs. */
@DeviceOnly
class LibraryScans(
    private val app: RomnibusApp,
) {
    /** Adds the folder at [ref] as a library root, or gives the root already there. */
    suspend fun addRoot(ref: Ref): LibraryRoot =
        withContext(Dispatchers.IO) { app.library.roots.add(ref, app.storage.volumeId(ref)) }

    /** Plans a scan of every root and queues it, then starts the job service, so call it while the app is in front. */
    suspend fun scan(): JobId {
        val id =
            withContext(Dispatchers.IO) {
                app.engine.enqueue(JOB_KIND, BatchId.random(), LibraryScanner(app.storage, app.library).plan())
            }
        ContextCompat.startForegroundService(app, Intent(app, JobService::class.java))
        return id
    }

    private companion object {
        const val JOB_KIND = "scan"
    }
}
