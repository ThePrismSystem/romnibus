package io.github.theprismsystem.romnibus

import android.content.Intent
import androidx.core.content.ContextCompat
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.library.LibraryScanner
import io.github.theprismsystem.romnibus.core.library.LibraryWalker
import io.github.theprismsystem.romnibus.core.pack.DataPackInstaller
import io.github.theprismsystem.romnibus.core.pack.DataPackSource
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.pack.PackCheck
import io.github.theprismsystem.romnibus.jobs.JobService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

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
        withContext(Dispatchers.IO) {
            DataPacks.check(source.latest(), app.dats.dats(), app.curationFiles.installed(), folders)
        }

    /** What the newest pack has for the platform folders in the library's roots, on disk or seen by a scan. */
    suspend fun checkLibrary(): PackCheck =
        check(
            withContext(Dispatchers.IO) {
                val walker = LibraryWalker(app.storage)
                app.library.roots.all().flatMapTo(mutableSetOf()) { root ->
                    val onDisk =
                        try {
                            walker.platformFolders(root.ref).folders.map { it.name }
                        } catch (_: IOException) {
                            emptyList()
                        } catch (_: SecurityException) {
                            // A picked folder whose grant is gone; its scanned folders still count.
                            emptyList()
                        }
                    onDisk + app.library.scans.folders(root.id)
                }
            },
        )

    /**
     * Queues the install, which ends by scanning the library so its games are identified with the new DATs, and starts
     * the job service, so call it while the app is in front.
     */
    suspend fun install(check: PackCheck.Available): JobId {
        val id =
            withContext(Dispatchers.IO) {
                val steps =
                    DataPackInstaller(app.packsDir).steps(check.release, check.files) +
                        LibraryScanner(app.storage, app.library).plan()
                app.engine.enqueue(JOB_KIND, BatchId.random(), steps)
            }
        ContextCompat.startForegroundService(app, Intent(app, JobService::class.java))
        return id
    }

    private companion object {
        const val JOB_KIND = "data-pack"
    }
}
