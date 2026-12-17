package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.fileDriver
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JobEngineTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val clock = TestClock()
    private val volumes by lazy { Volumes(tmp.root.resolve("volumes").toPath()) }
    private val driver by lazy { fileDriver(tmp.newFile("romnibus.db")) }
    private val journal by lazy { Journal(openDatabase(driver), clock) }

    private fun engine(storage: Storage = volumes.storage) = JobEngine(journal, FileSteps(storage, bufferSize = 4096))

    private class Move(
        val from: Ref,
        val to: Ref,
        val content: ByteArray,
        val steps: List<StepSpec>,
    )

    // A move between volumes: copy, then delete the source once the copy verifies.
    private fun moveAcrossVolumes(content: ByteArray = bytes(14_336)): Move {
        val from = volumes.dir()
        val to = volumes.dir("b")
        volumes.write(from, "a.bin", content)
        val size = content.size.toLong()
        val steps =
            listOf(
                CopyStep(from, "a.bin", size, sha1(content), to, "a.bin"),
                DeleteStep(from, "a.bin", size, sha1(content)),
            )
        return Move(from, to, content, steps)
    }

    private fun stepStates(id: JobId) = journal.steps(id).map { it.state }

    @Test
    fun runsStepsInOrderAndMarksTheJobDone() =
        runTest {
            val move = moveAcrossVolumes()
            val engine = engine()
            val id = engine.enqueue("move", BatchId.random(), move.steps)

            engine.runQueued()

            assertContentEquals(move.content, volumes.read(move.to, "a.bin"))
            assertNull(volumes.read(move.from, "a.bin"))
            assertEquals(JobState.DONE, journal.job(id)?.state)
            assertEquals(listOf(StepState.DONE, StepState.DONE), stepStates(id))
        }

    @Test
    fun aSecondRunOfTheSamePlanChangesNothing() =
        runTest {
            val move = moveAcrossVolumes()
            val engine = engine()
            engine.enqueue("move", BatchId.random(), move.steps)
            engine.runQueued()
            val target = Path.of(move.to.id, "a.bin")
            val modified = Files.getLastModifiedTime(target)

            val again = engine.enqueue("move", BatchId.random(), move.steps)
            engine.runQueued()

            assertEquals(JobState.DONE, journal.job(again)?.state)
            assertEquals(modified, Files.getLastModifiedTime(target))
            assertEquals(listOf("a.bin"), volumes.names(move.to))
        }

    @Test
    fun aFailedStepFailsTheJobAndStopsBeforeLaterSteps() =
        runTest {
            val move = moveAcrossVolumes()
            volumes.write(move.to, "a.bin", bytes(10, seed = 5))
            val engine = engine()
            val id = engine.enqueue("move", BatchId.random(), move.steps)

            engine.runQueued()

            assertEquals(JobState.FAILED, journal.job(id)?.state)
            assertEquals(listOf(StepState.FAILED, StepState.PLANNED), stepStates(id))
            assertTrue(
                journal
                    .steps(id)[0]
                    .error
                    .orEmpty()
                    .contains("a.bin"),
            )
            assertContentEquals(move.content, volumes.read(move.from, "a.bin"))
        }

    @Test
    fun aFailedWriteLeavesNoTempFileAndKeepsTheSource() =
        runTest {
            val move = moveAcrossVolumes()
            val diskFull = Fault(3) { throw IOException("No space left on device") }
            val engine = engine(FaultyStorage(volumes.storage, calls = never(), writes = diskFull))
            val id = engine.enqueue("move", BatchId.random(), move.steps)

            engine.runQueued()

            assertEquals(JobState.FAILED, journal.job(id)?.state)
            assertEquals("No space left on device", journal.steps(id)[0].error)
            assertEquals(emptyList(), volumes.names(move.to))
            assertContentEquals(move.content, volumes.read(move.from, "a.bin"))
        }

    @Test
    fun pausedJobsWaitUntilResumed() =
        runTest {
            val engine = engine()
            val first = engine.enqueue("move", BatchId.random(), moveAcrossVolumes().steps)
            clock.advance(Duration.ofSeconds(1))
            val second = engine.enqueue("move", BatchId.random(), moveAcrossVolumes().steps)
            engine.pause(first)

            engine.runQueued()
            assertEquals(JobState.PAUSED, journal.job(first)?.state)
            assertEquals(JobState.DONE, journal.job(second)?.state)

            engine.resume(first)
            engine.runQueued()
            assertEquals(JobState.DONE, journal.job(first)?.state)
        }

    @Test
    fun aPauseMadeAsTheJobStartsIsKept() =
        runTest {
            val move = moveAcrossVolumes()
            val id = engine().enqueue("move", BatchId.random(), move.steps)
            // The user's pause lands just before the engine's first write, which marks the job running.
            val pause = Fault(1) { journal.moveJob(id, setOf(JobState.QUEUED), JobState.PAUSED) }
            val racing =
                JobEngine(
                    Journal(openDatabase(FaultySqlDriver(driver, pause)), clock),
                    FileSteps(volumes.storage, 4096),
                )

            racing.runQueued()

            assertEquals(JobState.PAUSED, journal.job(id)?.state)
            assertEquals(listOf(StepState.PLANNED, StepState.PLANNED), stepStates(id))
            assertEquals(emptyList(), volumes.names(move.to))
        }

    @Test
    fun reconcileFinishesAStepWhoseOutputIsInPlace() {
        val move = moveAcrossVolumes()
        val engine = engine()
        val id = engine.enqueue("move", BatchId.random(), move.steps)
        journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)
        journal.startStep(id, 0)
        volumes.write(move.to, "a.bin", move.content)

        engine.reconcile()

        assertEquals(listOf(StepState.DONE, StepState.PLANNED), stepStates(id))
        assertEquals(JobState.QUEUED, journal.job(id)?.state)
    }

    @Test
    fun reconcileResetsAnInterruptedStepAndRemovesItsTempFile() =
        runTest {
            val move = moveAcrossVolumes()
            val engine = engine()
            val id = engine.enqueue("move", BatchId.random(), move.steps)
            journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)
            journal.startStep(id, 0)
            volumes.write(move.to, tempName(StepContext(id, 0)), bytes(100, seed = 8))

            engine.reconcile()

            assertEquals(listOf(StepState.PLANNED, StepState.PLANNED), stepStates(id))
            assertEquals(emptyList(), volumes.names(move.to))
            engine.runQueued()
            assertEquals(JobState.DONE, journal.job(id)?.state)
            assertContentEquals(move.content, volumes.read(move.to, "a.bin"))
        }

    @Test
    fun reconcileReturnsQueuedAndPausedJobsOldestFirst() {
        val engine = engine()
        val first = engine.enqueue("move", BatchId.random(), moveAcrossVolumes().steps)
        clock.advance(Duration.ofSeconds(1))
        val second = engine.enqueue("move", BatchId.random(), moveAcrossVolumes().steps)
        clock.advance(Duration.ofSeconds(1))
        val third = engine.enqueue("move", BatchId.random(), moveAcrossVolumes().steps)
        engine.pause(second)
        journal.moveJob(third, setOf(JobState.QUEUED), JobState.RUNNING)

        assertEquals(listOf(first, second, third), engine.reconcile().map { it.id })
    }

    @Test
    fun cancellingMidCopyLeavesTheStepForReconcile() =
        runTest {
            val move = moveAcrossVolumes()
            lateinit var running: Job
            val cancel = Fault(2) { running.cancel() }
            val engine = engine(FaultyStorage(volumes.storage, calls = never(), writes = cancel))
            val id = engine.enqueue("move", BatchId.random(), move.steps)

            running = launch(start = CoroutineStart.LAZY) { engine.runQueued() }
            running.join()

            assertEquals(JobState.RUNNING, journal.job(id)?.state)
            assertEquals(StepState.RUNNING, journal.steps(id)[0].state)
            assertEquals(listOf(tempName(StepContext(id, 0))), volumes.names(move.to))

            engine.reconcile()
            assertEquals(StepState.PLANNED, journal.steps(id)[0].state)
            assertEquals(emptyList(), volumes.names(move.to))
        }

    @Test
    fun aSpecThatCantBeReadFailsItsJobAndTheQueueGoesOn() =
        runTest {
            val engine = engine()
            val broken = journal.plan("move", BatchId.random(), listOf("""{"op":"teleport"}"""))
            clock.advance(Duration.ofSeconds(1))
            val move = moveAcrossVolumes()
            val next = engine.enqueue("move", BatchId.random(), move.steps)

            engine.runQueued()

            assertEquals(JobState.FAILED, journal.job(broken)?.state)
            assertTrue(
                journal
                    .steps(broken)[0]
                    .error
                    .orEmpty()
                    .isNotEmpty(),
            )
            assertEquals(JobState.DONE, journal.job(next)?.state)
        }

    @Test
    fun anErrorThatIsntIoFailsTheJob() =
        runTest {
            val move = moveAcrossVolumes()
            val gone = Fault(1) { throw IllegalStateException("the provider went away") }
            val engine = engine(FaultyStorage(volumes.storage, calls = gone))
            val id = engine.enqueue("move", BatchId.random(), move.steps)

            engine.runQueued()

            assertEquals(JobState.FAILED, journal.job(id)?.state)
            assertEquals("the provider went away", journal.steps(id)[0].error)
            assertContentEquals(move.content, volumes.read(move.from, "a.bin"))
        }

    @Test
    fun reconcileFailsAJobItCantSettleAndGoesOn() {
        val engine = engine()
        val broken = journal.plan("move", BatchId.random(), listOf("""{"op":"teleport"}"""))
        journal.moveJob(broken, setOf(JobState.QUEUED), JobState.RUNNING)
        journal.startStep(broken, 0)
        clock.advance(Duration.ofSeconds(1))
        val next = engine.enqueue("move", BatchId.random(), moveAcrossVolumes().steps)

        val queued = engine.reconcile()

        assertEquals(JobState.FAILED, journal.job(broken)?.state)
        assertEquals(StepState.FAILED, journal.steps(broken)[0].state)
        assertEquals(listOf(next), queued.map { it.id })
    }

    @Test
    fun cancellingStopsBeforeTheNextStep() =
        runTest {
            val dir = volumes.dir()
            listOf("a", "c", "e").forEach { volumes.write(dir, it, bytes(1)) }
            val renames = listOf(RenameStep(dir, "a", "b"), RenameStep(dir, "c", "d"), RenameStep(dir, "e", "f"))
            lateinit var running: Job
            // A rename never suspends, so only a check between steps can stop the job.
            val cancel = Fault(1) { running.cancel() }
            val engine = engine(FaultyStorage(volumes.storage, calls = cancel))
            val id = engine.enqueue("rename", BatchId.random(), renames)

            running = launch(start = CoroutineStart.LAZY) { engine.runQueued() }
            running.join()

            assertEquals(JobState.RUNNING, journal.job(id)?.state)
            assertEquals(listOf(StepState.DONE, StepState.PLANNED, StepState.PLANNED), stepStates(id))
        }

    @Test
    fun retryQueuesAFailedJobFromItsFailedStep() {
        val id = journal.plan("scan", BatchId.random(), listOf("{}", "{}", "{}"))
        journal.finishStep(id, 0)
        journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)
        journal.failJob(id, 1, "boom")
        engine().retry(id)
        assertEquals(JobState.QUEUED, journal.job(id)?.state)
        assertEquals(listOf(StepState.DONE, StepState.PLANNED, StepState.PLANNED), stepStates(id))
        assertEquals(listOf(null, null, null), journal.steps(id).map { it.error })
    }

    @Test
    fun retryLeavesOtherStatesAlone() {
        val id = journal.plan("scan", BatchId.random(), listOf("{}"))
        journal.moveJob(id, setOf(JobState.QUEUED), JobState.PAUSED)
        engine().retry(id)
        assertEquals(JobState.PAUSED, journal.job(id)?.state)
    }
}
