package io.github.theprismsystem.romnibus

import android.os.SystemClock
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.library.LibraryRoot
import io.github.theprismsystem.romnibus.core.library.LibraryScanner
import io.github.theprismsystem.romnibus.core.storage.Ref
import kotlinx.coroutines.runBlocking
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32

/**
 * A small generated library for instrumented tests: about 30 files across snes, sfc, gba and psx, among them a disc
 * sheet with two tracks, with DATs that match all but a few of them. No ROM bytes are real.
 */
object DemoLibrary {
    private const val ROM_BYTES = 1024
    private const val TRACK_BYTES = 2352
    private const val TIMEOUT_MILLIS = 60_000L
    private const val POLL_MILLIS = 100L
    private val TITLES =
        listOf(
            "Alpha Run",
            "Bravo Racer",
            "Charlie Golf",
            "Delta Wing",
            "Echo Valley",
            "Foxtrot Fighter",
            "Golf Pro",
            "Hotel Quest",
            "India Ink",
            "Juliet Moon",
        )
    private val DATS =
        mapOf(
            "snes" to "Nintendo - Super Nintendo Entertainment System",
            "gba" to "Nintendo - Game Boy Advance",
            "psx" to "Sony - PlayStation",
        )

    /** Writes the library under the app's files folder, imports its DATs, scans it and waits for the scan to finish. */
    fun seed(app: RomnibusApp): LibraryRoot {
        val dir = File(app.filesDir, "demo-${UUID.randomUUID()}")
        val games = mutableMapOf<String, MutableList<String>>()
        TITLES.forEachIndexed { i, title ->
            games.getOrPut("snes", ::mutableListOf) += rom(dir, "snes", "$title (USA).sfc", i)
        }
        TITLES.take(4).forEachIndexed { i, title ->
            games.getOrPut("snes", ::mutableListOf) += rom(dir, "sfc", "$title (Japan).sfc", i + TITLES.size)
        }
        TITLES.take(8).forEachIndexed { i, title ->
            games.getOrPut("gba", ::mutableListOf) +=
                rom(dir, "gba", "$title Advance (Europe).gba", i + 2 * TITLES.size)
        }
        listOf("Homebrew Demo.sfc", "zz unknown.sfc").forEachIndexed {
            i,
            name,
            ->
            write(dir, "snes", name, bytes(100 + i))
        }
        games.getOrPut("psx", ::mutableListOf) += disc(dir)
        DATS.forEach { (folder, name) -> importDat(app, name, games.getValue(folder)) }
        val root = runBlocking { LibraryScans(app).addRoot(Ref(dir.path)) }
        val id = app.engine.enqueue("scan", BatchId.random(), LibraryScanner(app.storage, app.library).plan())
        // Waiting for the queue to go idle as well keeps a test's own queued job from joining this pass.
        val idle = CountDownLatch(1)
        app.jobRunner.start(onIdle = { idle.countDown() })
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (app.journal.job(id)?.state != JobState.DONE) {
            check(app.journal.job(id)?.state != JobState.FAILED) { "the demo scan failed" }
            check(SystemClock.uptimeMillis() < deadline) { "the demo scan didn't finish" }
            SystemClock.sleep(POLL_MILLIS)
        }
        check(idle.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) { "the job queue didn't go idle" }
        app.libraryView.refresh()
        return root
    }

    /** Removes what [seed] added. */
    fun clear(
        app: RomnibusApp,
        root: LibraryRoot,
    ) {
        app.library.roots.remove(root.id)
        DATS.values.forEach { app.dats.remove(it) }
        File(root.ref.id).deleteRecursively()
        app.libraryView.refresh()
    }

    private fun bytes(seed: Int) = ByteArray(ROM_BYTES) { (it * 31 + seed * 17).toByte() }

    private fun write(
        dir: File,
        folder: String,
        name: String,
        content: ByteArray,
    ) = File(dir, folder).apply { mkdirs() }.resolve(name).writeBytes(content)

    /** Writes a ROM and gives its DAT game. */
    private fun rom(
        dir: File,
        folder: String,
        name: String,
        seed: Int,
    ): String {
        val content = bytes(seed)
        write(dir, folder, name, content)
        return game(name.substringBeforeLast('.'), entry(name, content))
    }

    /** Writes a disc sheet with two tracks and gives its DAT game. */
    private fun disc(dir: File): String {
        val title = "Kilo Drive (USA)"
        val tracks = (1..2).map { "$title (Track $it).bin" to ByteArray(TRACK_BYTES) { b -> (b * it).toByte() } }
        tracks.forEach { (name, content) -> write(dir, "psx", name, content) }
        val cue =
            tracks
                .mapIndexed { i, (name, _) ->
                    "FILE \"$name\" BINARY\n  TRACK 0${i + 1} ${if (i == 0) "MODE2/2352" else "AUDIO"}\n    INDEX 01 00:00:00\n"
                }.joinToString("")
                .toByteArray()
        write(dir, "psx", "$title.cue", cue)
        return game(
            title,
            entry("$title.cue", cue),
            *tracks
                .map { (name, content) ->
                    entry(name, content)
                }.toTypedArray(),
        )
    }

    private fun game(
        name: String,
        vararg roms: String,
    ) = """game ( name "$name" ${roms.joinToString(" ")} )"""

    private fun entry(
        name: String,
        content: ByteArray,
    ): String {
        val crc = CRC32().apply { update(content) }.value
        return """rom ( name "$name" size ${content.size} crc ${"%08x".format(crc)} md5 ${hex("MD5", content)} """ +
            """sha1 ${hex("SHA-1", content)} )"""
    }

    private fun hex(
        algorithm: String,
        content: ByteArray,
    ) = MessageDigest.getInstance(algorithm).digest(content).joinToString("") { "%02x".format(it) }

    private fun importDat(
        app: RomnibusApp,
        name: String,
        games: List<String>,
    ) {
        val text = """clrmamepro ( name "$name" ) ${games.joinToString(" ")}""".toByteArray()
        app.dats.import(text.inputStream(), DatSource.IMPORTED, hex("SHA-256", text), name)
    }
}
