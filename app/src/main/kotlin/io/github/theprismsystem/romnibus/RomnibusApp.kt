package io.github.theprismsystem.romnibus

import android.app.Application
import android.os.storage.StorageManager
import android.util.Log
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.jobs.FileSteps
import io.github.theprismsystem.romnibus.core.jobs.JobEngine
import io.github.theprismsystem.romnibus.core.jobs.JobRunner
import io.github.theprismsystem.romnibus.core.jobs.Journal
import io.github.theprismsystem.romnibus.core.jobs.RoutingSteps
import io.github.theprismsystem.romnibus.core.library.LibraryStore
import io.github.theprismsystem.romnibus.core.library.ScanSteps
import io.github.theprismsystem.romnibus.core.pack.PackSteps
import io.github.theprismsystem.romnibus.core.pack.UrlConnectionHttp
import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.storage.RoutingStorage
import io.github.theprismsystem.romnibus.storage.SafStorage
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.time.Clock

/** Holds the app's single database, journal, DAT store, engine and runner, created on first use. */
@DeviceOnly
class RomnibusApp : Application() {
    private val database: RomnibusDatabase by lazy {
        openDatabase(AndroidSqliteDriver(RomnibusDatabase.Schema, this, "romnibus.db"))
    }

    val journal: Journal by lazy { Journal(database, Clock.systemUTC()) }

    val dats: DatStore by lazy { DatStore(database, Clock.systemUTC()) }

    val library: LibraryStore by lazy { LibraryStore(database, Clock.systemUTC()) }

    /** Where data pack downloads wait for their import. Downloads are kept out of backups. */
    val packsDir: Ref by lazy { Ref(File(noBackupFilesDir, "packs").apply { mkdirs() }.path) }

    val engine: JobEngine by lazy {
        JobEngine(
            journal,
            RoutingSteps(
                FileSteps(storage),
                PackSteps(storage, UrlConnectionHttp(), dats),
                ScanSteps(storage, library, dats),
            ),
        )
    }

    // A pass that fails outside a step, such as a journal write on a full disk, is logged rather
    // than crashing the app; the service stops, and the next open tries again.
    val jobRunner: JobRunner by lazy {
        val logFailure = CoroutineExceptionHandler { _, error -> Log.e(TAG, "The job queue stopped", error) }
        JobRunner(engine, CoroutineScope(SupervisorJob() + logFailure))
    }

    private companion object {
        const val TAG = "Romnibus"
    }

    // Paths for folders reached with all-files access, documents for folders granted through
    // the system picker.
    private val storage: Storage by lazy {
        val storageManager = getSystemService(StorageManager::class.java)
        RoutingStorage(
            paths = PathStorage(volumeOf = { storageManager.getStorageVolume(it.toFile())?.uuid ?: "primary" }),
            documents = SafStorage(contentResolver),
        )
    }
}
