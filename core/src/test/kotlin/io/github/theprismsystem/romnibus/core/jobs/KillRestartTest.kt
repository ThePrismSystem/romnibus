package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.fileDriver
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Path
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Kills the engine at every storage call and every journal write, restarts it on the same
 * database and directories, and checks the result is what an uninterrupted run leaves: no
 * duplicate, missing or partial file, and every job done.
 */
class KillRestartTest {
    // The kills here stop the engine, not the machine, so nothing needs to reach the disk. On a
    // tmpfs the file and journal flushes cost nothing, which makes these tests about 30 times
    // faster; elsewhere they fall back to the normal temp folder.
    @get:Rule
    val tmp = TemporaryFolder(File("/dev/shm").takeIf { it.isDirectory })

    private val expected by lazy {
        val scenario = Scenario(tmp.newFolder().toPath())
        check(!scenario.run(fault = null))
        scenario.volumes.tree()
    }

    @Test
    fun everySingleKillPointRecovers() {
        var point = 1
        while (true) {
            val scenario = Scenario(tmp.newFolder().toPath())
            if (!scenario.run(killAt(point))) break
            check(!scenario.run(fault = null)) { "the recovery run was killed" }
            scenario.assertFinished("killed at operation $point")
            point++
        }
        assertTrue(point > MIN_OPERATIONS, "only $point operations; the scenario isn't exercising the engine")
    }

    // Every pair of kill points passed once, in 16 minutes on disk. To keep the suite fast, the second
    // kill now lands on the first ten operations of recovery, where reconcile does its work, and
    // on every fifth operation after that.
    @Test
    fun aSecondKillDuringRecoveryAlsoRecovers() {
        var first = 1
        while (true) {
            if (!Scenario(tmp.newFolder().toPath()).run(killAt(first))) break
            var second = 1
            while (true) {
                val scenario = Scenario(tmp.newFolder().toPath())
                check(scenario.run(killAt(first)))
                if (!scenario.run(killAt(second))) break
                check(!scenario.run(fault = null)) { "the third run was killed" }
                scenario.assertFinished("killed at operation $first, then at $second of recovery")
                second += if (second < EVERY_RECOVERY_KILL_UNTIL) 1 else RECOVERY_KILL_STRIDE
            }
            first++
        }
    }

    private fun killAt(operation: Int) = Fault(operation) { throw SimulatedKill() }

    private fun Scenario.assertFinished(where: String) {
        val tree = volumes.tree()
        val partial = tree.keys.filter { it.endsWith(".part") }
        if (partial.isNotEmpty()) fail("$where: partial files left: $partial")
        assertEquals(expected, tree, where)
        assertEquals(List(JOBS) { JobState.DONE }, jobStates(), where)
    }

    /**
     * One batch over volume A (src/, dst2/) and volume B (dst/): move a.bin to the other volume
     * as a copy and a delete, rename b.bin and move it within its volume, and copy the empty
     * c.bin. Planned with a clean journal before any fault is armed.
     */
    private class Scenario(
        root: Path,
    ) {
        val volumes = Volumes(root.resolve("volumes"))
        private val database: File = root.resolve("romnibus.db").toFile()
        private val clock = TestClock()

        init {
            val src = volumes.dir("a", "src")
            val dst2 = volumes.dir("a", "dst2")
            val dst = volumes.dir("b", "dst")
            val a = bytes(A_SIZE)
            val b = bytes(1, seed = 1)
            val c = ByteArray(0)
            volumes.write(src, "a.bin", a)
            volumes.write(src, "b.bin", b)
            volumes.write(src, "c.bin", c)
            fileDriver(database).use { driver ->
                val engine = JobEngine(Journal(openDatabase(driver), clock), FileSteps(volumes.storage, BUFFER))
                val batch = BatchId.random()
                engine.enqueue(
                    "move",
                    batch,
                    listOf(
                        CopyStep(src, "a.bin", A_SIZE.toLong(), sha1(a), dst, "a.bin"),
                        DeleteStep(
                            src,
                            "a.bin",
                            A_SIZE.toLong(),
                            sha1(a),
                            FileCheck(dst, "a.bin", A_SIZE.toLong(), sha1(a)),
                        ),
                    ),
                )
                clock.advance(Duration.ofSeconds(1))
                engine.enqueue(
                    "rename",
                    batch,
                    listOf(RenameStep(src, "b.bin", "b2.bin"), MoveStep(src, "b2.bin", dst2)),
                )
                clock.advance(Duration.ofSeconds(1))
                engine.enqueue("copy", batch, listOf(CopyStep(src, "c.bin", 0, sha1(c), dst2, "c.bin")))
            }
        }

        /** Reconciles and runs the queue as a fresh process would. Returns true when killed. */
        fun run(fault: Fault?): Boolean {
            val driver = fileDriver(database)
            try {
                val journal = Journal(openDatabase(fault?.let { FaultySqlDriver(driver, it) } ?: driver), clock)
                val storage = fault?.let { FaultyStorage(volumes.storage, it) } ?: volumes.storage
                val engine = JobEngine(journal, FileSteps(storage, BUFFER))
                runBlocking {
                    engine.reconcile()
                    engine.runQueued()
                }
                return false
            } catch (_: SimulatedKill) {
                return true
            } finally {
                driver.close()
            }
        }

        fun jobStates(): List<JobState> =
            fileDriver(database).use { driver ->
                Journal(openDatabase(driver), clock).jobs(*JobState.entries.toTypedArray()).map { it.state }
            }
    }

    private companion object {
        const val BUFFER = 4096
        const val A_SIZE = BUFFER * 3 + BUFFER / 2
        const val JOBS = 3
        const val MIN_OPERATIONS = 40
        const val EVERY_RECOVERY_KILL_UNTIL = 10
        const val RECOVERY_KILL_STRIDE = 5
    }
}
