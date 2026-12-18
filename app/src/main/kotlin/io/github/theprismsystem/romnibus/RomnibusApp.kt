package io.github.theprismsystem.romnibus

import android.app.Application
import android.os.storage.StorageManager
import android.util.Log
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import io.github.theprismsystem.romnibus.core.curation.CurationData
import io.github.theprismsystem.romnibus.core.curation.CurationFiles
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
import io.github.theprismsystem.romnibus.core.pack.DataPackSource
import io.github.theprismsystem.romnibus.core.pack.PackSteps
import io.github.theprismsystem.romnibus.core.pack.UrlConnectionHttp
import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.view.JobsView
import io.github.theprismsystem.romnibus.core.view.LibraryRows
import io.github.theprismsystem.romnibus.core.view.LibraryView
import io.github.theprismsystem.romnibus.core.view.ViewStateStore
import io.github.theprismsystem.romnibus.roots.RootAccess
import io.github.theprismsystem.romnibus.roots.RootsFlow
import io.github.theprismsystem.romnibus.shell.DisplayScreens
import io.github.theprismsystem.romnibus.shell.ScreenSource
import io.github.theprismsystem.romnibus.shell.Shell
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

    val curationFiles: CurationFiles by lazy { CurationFiles(database, Clock.systemUTC()) }

    /** Retool's files as data packs installed them, read once per version. */
    val curationData: CurationData by lazy { CurationData(storage, curationFiles) }

    /**
     * Where data pack downloads wait for their import, and where Retool's files stay once installed. Both are kept out
     * of backups.
     */
    val packsDir: Ref by lazy { Ref(File(noBackupFilesDir, "packs").apply { mkdirs() }.path) }

    val engine: JobEngine by lazy {
        JobEngine(
            journal,
            RoutingSteps(
                FileSteps(storage),
                PackSteps(storage, UrlConnectionHttp(), dats, curationFiles),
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

    // Work for the screens that outlives any one activity: the library view and the shell.
    private val screensScope: CoroutineScope by lazy {
        CoroutineScope(
            SupervisorJob() + CoroutineExceptionHandler { _, error -> Log.e(TAG, "A screen task failed", error) },
        )
    }

    private var screenSource: ScreenSource? = null

    /** The displays; a test may set its own before starting an activity. */
    var screens: ScreenSource
        get() = screenSource ?: DisplayScreens(this).also { screenSource = it }
        set(value) {
            screenSource = value
        }

    /** Where the library view keeps its state between runs. */
    val viewStore: ViewStateStore by lazy { ViewStateStore(database) }

    private var view: LibraryView? = null

    /** The one library view both screens share. Tests replace it with one rebuilt from the store, as after a kill. */
    var libraryView: LibraryView
        get() =
            synchronized(this) {
                view
                    ?: LibraryView(LibraryRows(library), viewStore, screensScope).also { view = it }
            }
        set(value) = synchronized(this) { view = value }

    val jobs: JobsView by lazy { JobsView(journal) }

    val shell: Shell by lazy { Shell(this, screensScope) }

    /** Whether this process has asked about jobs a closed app left unfinished, or found none to ask about. */
    @Volatile
    var resumeAsked = false

    /** Whether this process has offered the library folders screen to a library with no folders. */
    @Volatile
    var rootsOffered = false

    val rootAccess: RootAccess by lazy { RootAccess(this) }

    val roots: RootsFlow by lazy { RootsFlow(this, screensScope) }

    private var packUpdates: DataPackUpdates? = null

    /** Where data packs come from; a test may set its own server. */
    var dataPacks: DataPackUpdates
        get() = packUpdates ?: DataPackUpdates(this, DataPackSource(UrlConnectionHttp())).also { packUpdates = it }
        set(value) {
            packUpdates = value
        }

    private companion object {
        const val TAG = "Romnibus"
    }

    // Paths for folders reached with all-files access, documents for folders granted through
    // the system picker.
    val storage: Storage by lazy {
        val storageManager = getSystemService(StorageManager::class.java)
        RoutingStorage(
            paths = PathStorage(volumeOf = { storageManager.getStorageVolume(it.toFile())?.uuid ?: "primary" }),
            documents = SafStorage(contentResolver),
        )
    }
}
