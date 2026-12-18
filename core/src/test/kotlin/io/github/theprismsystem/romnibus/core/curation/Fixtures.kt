package io.github.theprismsystem.romnibus.core.curation

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.dat.sha256Of
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.identify.ArcadeMatch
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.identify.SetStatus
import io.github.theprismsystem.romnibus.core.jobs.Volumes
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.library.LibraryPools
import java.nio.file.Path
import java.util.Properties
import java.util.concurrent.atomic.AtomicLong

private val fileIds = AtomicLong()

/**
 * A candidate for the file [fileName] in [platform]. Given [datGame], it's matched to that DAT game through the ROM
 * [datRom], by hash unless [kind] says otherwise.
 */
internal fun candidate(
    fileName: String,
    datGame: String? = null,
    datRom: String? = datGame?.let { "$it.sfc" },
    platform: String = "snes",
    kind: MatchKind = if (datGame == null) MatchKind.UNKNOWN else MatchKind.HASH,
) = Candidate(
    fileId = fileIds.incrementAndGet(),
    pool = LibraryPools.poolOf(platform),
    folder = platform,
    platform = platform,
    relPath = fileName,
    kind = FileKind.ROM,
    size = 16,
    content = null,
    identity = Identity(kind, datGame, datRom),
)

/** A MAME candidate matched to the arcade set [match]. */
internal fun arcadeCandidate(match: ArcadeMatch) =
    candidate("${match.set}.zip", platform = "mame")
        .copy(identity = Identity(MatchKind.ARCADE, datGame = match.set, arcade = match))

/** A complete arcade [set] described as [description], a clone of [parent] when there is one. */
internal fun arcadeMatch(
    description: String,
    isBios: Boolean = false,
    set: String = "set",
    parent: String? = null,
) = ArcadeMatch(
    set = set,
    parent = parent,
    romof = parent,
    isBios = isBios,
    description = description,
    year = null,
    manufacturer = null,
    status = SetStatus.Complete,
    misnamed = false,
)

/** Curation data read from the Retool files a test installs under [root]. */
internal class TestCuration(
    root: Path,
) : AutoCloseable {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val files = CurationFiles(openDatabase(driver), TestClock())
    private val volumes = Volumes(root)
    private val dir = volumes.dir()
    val data = CurationData(volumes.storage, files)

    /** Installs [text] as the file of [kind] named [name], as a data pack's install step leaves it. */
    fun install(
        kind: String,
        name: String,
        text: String,
    ) {
        val sha256 = sha256Of(text.toByteArray())
        files.put(kind, name, sha256, volumes.write(dir, "curation-$sha256.json", text.toByteArray()))
    }

    override fun close() = driver.close()
}
