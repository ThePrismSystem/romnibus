package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.fileDriver
import io.github.theprismsystem.romnibus.core.storage.Ref
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JobRunnerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val clock = TestClock()
    private val volumes by lazy { Volumes(tmp.root.resolve("volumes").toPath()) }
    private val journal by lazy { Journal(openDatabase(fileDriver(tmp.newFile("romnibus.db"))), clock) }

    /** Steps that wait at [gate] each time one runs, and count how many ran. */
    private class GatedSteps : StepExecutor {
        val gate = CompletableDeferred<Unit>()
        var runs = 0

        override fun isDone(spec: StepSpec) = false

        override fun cleanUp(
            context: StepContext,
            spec: StepSpec,
        ) = Unit

        override suspend fun run(
            context: StepContext,
            spec: StepSpec,
        ) {
            runs++
            gate.await()
        }
    }

    private val anyStep = listOf(RenameStep(Ref("/d"), "a", "b"))

    // The runner's scope is backgroundScope, whose work runCurrent runs and advanceUntilIdle doesn't.
    private fun TestScope.runner(executor: StepExecutor) =
        JobRunner(JobEngine(journal, executor), backgroundScope, StandardTestDispatcher(testScheduler))

    @Test
    fun startReconcilesThenRunsQueuedJobsAndCallsOnIdleOnce() =
        runTest {
            val from = volumes.dir()
            val to = volumes.dir("b")
            val content = bytes(10_000)
            volumes.write(from, "a.bin", content)
            val size = content.size.toLong()
            val steps =
                listOf(
                    CopyStep(from, "a.bin", size, sha1(content), to, "a.bin"),
                    DeleteStep(from, "a.bin", size, sha1(content)),
                )
            val engine = JobEngine(journal, FileSteps(volumes.storage, bufferSize = 4096))
            val id = engine.enqueue("move", BatchId.random(), steps)
            // As a kill would leave it: the copy started and wrote part of its temp file.
            journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)
            journal.startStep(id, 0)
            volumes.write(to, tempName(StepContext(id, 0)), bytes(100, seed = 3))
            var idle = 0
            val runner = JobRunner(engine, backgroundScope, StandardTestDispatcher(testScheduler))

            runner.start(onIdle = { idle++ })
            assertTrue(runner.isRunning.value)
            testScheduler.runCurrent()

            assertEquals(JobState.DONE, journal.job(id)?.state)
            assertContentEquals(content, volumes.read(to, "a.bin"))
            assertEquals(listOf("a.bin"), volumes.names(to))
            assertNull(volumes.read(from, "a.bin"))
            assertEquals(1, idle)
            assertFalse(runner.isRunning.value)
        }

    @Test
    fun startWhileRunningDoesNotRunStepsTwice() =
        runTest {
            val steps = GatedSteps()
            val runner = runner(steps)
            val id = JobEngine(journal, steps).enqueue("rename", BatchId.random(), anyStep)
            var idle = 0

            runner.start(onIdle = { idle++ })
            testScheduler.runCurrent()
            runner.start(onIdle = { idle++ })
            testScheduler.runCurrent()
            assertEquals(1, steps.runs)

            steps.gate.complete(Unit)
            testScheduler.runCurrent()
            assertEquals(1, steps.runs)
            assertEquals(JobState.DONE, journal.job(id)?.state)
            assertEquals(1, idle)
        }

    @Test
    fun jobsEnqueuedDuringARunAreRunToo() =
        runTest {
            val steps = GatedSteps()
            val engine = JobEngine(journal, steps)
            val runner = runner(steps)
            val first = engine.enqueue("rename", BatchId.random(), anyStep)
            var idle = 0
            runner.start(onIdle = { idle++ })
            testScheduler.runCurrent()

            val second = engine.enqueue("rename", BatchId.random(), anyStep)
            steps.gate.complete(Unit)
            testScheduler.runCurrent()

            assertEquals(JobState.DONE, journal.job(first)?.state)
            assertEquals(JobState.DONE, journal.job(second)?.state)
            assertEquals(1, idle)
        }

    @Test
    fun stopLeavesTheCurrentStepRunningForReconcile() =
        runTest {
            val steps = GatedSteps()
            val runner = runner(steps)
            val id = JobEngine(journal, steps).enqueue("rename", BatchId.random(), anyStep)
            var idle = 0
            runner.start(onIdle = { idle++ })
            testScheduler.runCurrent()

            runner.stop()
            testScheduler.runCurrent()

            assertFalse(runner.isRunning.value)
            assertEquals(0, idle)
            assertEquals(JobState.RUNNING, journal.job(id)?.state)
            assertEquals(StepState.RUNNING, journal.steps(id).single().state)
        }

    @Test
    fun onlyTheLatestStartsOnIdleIsCalled() =
        runTest {
            val steps = GatedSteps()
            val runner = runner(steps)
            JobEngine(journal, steps).enqueue("rename", BatchId.random(), anyStep)
            var first = 0
            var second = 0
            runner.start(onIdle = { first++ })
            testScheduler.runCurrent()

            runner.start(onIdle = { second++ })
            steps.gate.complete(Unit)
            testScheduler.runCurrent()

            assertEquals(0, first)
            assertEquals(1, second)
            assertFalse(runner.isRunning.value)
        }

    @Test
    fun startAfterStopRunsTheInterruptedStepAgain() =
        runTest {
            val steps = GatedSteps()
            val runner = runner(steps)
            val id = JobEngine(journal, steps).enqueue("rename", BatchId.random(), anyStep)
            var idle = 0
            runner.start(onIdle = { idle++ })
            testScheduler.runCurrent()
            runner.stop()
            testScheduler.runCurrent()

            steps.gate.complete(Unit)
            runner.start(onIdle = { idle++ })
            testScheduler.runCurrent()

            assertEquals(2, steps.runs)
            assertEquals(JobState.DONE, journal.job(id)?.state)
            assertEquals(1, idle)
        }

    @Test
    fun aPassStoppedDuringWorkItCantInterruptEndsWithoutOnIdle() =
        runTest {
            lateinit var runner: JobRunner
            // Stops the runner from inside a step that never suspends, as blocking I/O would.
            val stopping =
                object : StepExecutor {
                    override fun isDone(spec: StepSpec) = false

                    override fun cleanUp(
                        context: StepContext,
                        spec: StepSpec,
                    ) = Unit

                    override suspend fun run(
                        context: StepContext,
                        spec: StepSpec,
                    ) = runner.stop()
                }
            runner = runner(stopping)
            JobEngine(journal, stopping).enqueue("rename", BatchId.random(), anyStep)
            var idle = 0

            runner.start(onIdle = { idle++ })
            testScheduler.runCurrent()

            assertEquals(0, idle)
            assertFalse(runner.isRunning.value)
        }

    @Test
    fun aStartAfterStopWaitsForTheStoppedPassToEnd() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            var inStep = false
            var cleanedUpDuringStep = false
            // A step that can't be interrupted, as blocking I/O on another thread can't.
            val stubborn =
                object : StepExecutor {
                    override fun isDone(spec: StepSpec) = false

                    override fun cleanUp(
                        context: StepContext,
                        spec: StepSpec,
                    ) {
                        cleanedUpDuringStep = cleanedUpDuringStep || inStep
                    }

                    override suspend fun run(
                        context: StepContext,
                        spec: StepSpec,
                    ) {
                        inStep = true
                        withContext(NonCancellable) { gate.await() }
                        inStep = false
                    }
                }
            val runner = runner(stubborn)
            val id = JobEngine(journal, stubborn).enqueue("rename", BatchId.random(), anyStep)
            runner.start(onIdle = {})
            testScheduler.runCurrent()

            runner.stop()
            runner.start(onIdle = {})
            testScheduler.runCurrent()
            assertFalse(cleanedUpDuringStep, "the new pass reconciled while the stopped one was still in its step")

            gate.complete(Unit)
            testScheduler.runCurrent()
            assertEquals(JobState.DONE, journal.job(id)?.state)
        }

    /** Stands in for anything that escapes a step, such as a journal write failing on a full disk. */
    private class Escaped : Error("escaped")

    @Test
    fun aPassThatFailsEndsAndALaterStartRunsAgain() =
        runTest {
            var failNext = true
            val flaky =
                object : StepExecutor {
                    override fun isDone(spec: StepSpec) = false

                    override fun cleanUp(
                        context: StepContext,
                        spec: StepSpec,
                    ) = Unit

                    override suspend fun run(
                        context: StepContext,
                        spec: StepSpec,
                    ) {
                        if (failNext) {
                            failNext = false
                            throw Escaped()
                        }
                    }
                }
            val errors = mutableListOf<Throwable>()
            val scope =
                CoroutineScope(
                    backgroundScope.coroutineContext + SupervisorJob(backgroundScope.coroutineContext.job) +
                        CoroutineExceptionHandler { _, error -> errors += error },
                )
            val engine = JobEngine(journal, flaky)
            val runner = JobRunner(engine, scope, StandardTestDispatcher(testScheduler))
            val id = engine.enqueue("rename", BatchId.random(), anyStep)
            var idle = 0

            runner.start(onIdle = { idle++ })
            testScheduler.runCurrent()
            assertEquals(1, errors.size)
            assertFalse(runner.isRunning.value)
            assertEquals(1, idle)

            runner.start(onIdle = { idle++ })
            testScheduler.runCurrent()
            assertEquals(JobState.DONE, journal.job(id)?.state)
            assertEquals(2, idle)
        }
}
