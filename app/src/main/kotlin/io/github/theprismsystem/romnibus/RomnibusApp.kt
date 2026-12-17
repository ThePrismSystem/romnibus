package io.github.theprismsystem.romnibus

import android.app.Application
import android.os.storage.StorageManager
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.jobs.FileSteps
import io.github.theprismsystem.romnibus.core.jobs.JobEngine
import io.github.theprismsystem.romnibus.core.jobs.JobRunner
import io.github.theprismsystem.romnibus.core.jobs.Journal
import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.storage.RoutingStorage
import io.github.theprismsystem.romnibus.storage.SafStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import java.time.Clock

/** Holds the app's single journal, engine and runner, created on first use. */
@DeviceOnly
class RomnibusApp : Application() {
    val journal: Journal by lazy {
        Journal(openDatabase(AndroidSqliteDriver(RomnibusDatabase.Schema, this, "romnibus.db")), Clock.systemUTC())
    }

    val engine: JobEngine by lazy { JobEngine(journal, FileSteps(storage)) }

    val jobRunner: JobRunner by lazy { JobRunner(engine, CoroutineScope(SupervisorJob())) }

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
