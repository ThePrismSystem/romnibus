package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.fileDriver
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JournalTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val clock = TestClock()
    private val file by lazy { tmp.newFile("romnibus.db") }
    private val driver by lazy { fileDriver(file) }
    private val journal by lazy { Journal(openDatabase(driver), clock) }

    @Test
    fun planWritesTheJobAndItsStepsInOrder() {
        val batch = BatchId.random()

        val id = journal.plan("copy", batch, listOf("a", "b", "c"))

        val job = assertNotNull(journal.job(id))
        assertEquals(JobRecord(id, batch, "copy", JobState.QUEUED, clock.now, clock.now), job)
        val steps = journal.steps(id)
        assertEquals(listOf(0, 1, 2), steps.map { it.index })
        assertEquals(listOf("a", "b", "c"), steps.map { it.spec })
        assertTrue(steps.all { it.state == StepState.PLANNED && it.attempts == 0 && it.error == null })
    }

    @Test
    fun planIsAllOrNothing() {
        val faulty = Journal(openDatabase(FaultySqlDriver(driver, Fault(3) { throw IOException("disk full") })), clock)

        assertFailsWith<IOException> { faulty.plan("copy", BatchId.random(), listOf("a", "b", "c")) }
        assertEquals(emptyList(), journal.jobs(*JobState.entries.toTypedArray()))
    }

    @Test
    fun startStepCountsAttemptsAndClearsTheError() {
        val id = journal.plan("copy", BatchId.random(), listOf("a"))
        journal.startStep(id, 0)
        journal.failJob(id, 0, "no space left")

        journal.startStep(id, 0)

        val step = journal.steps(id).single()
        assertEquals(StepState.RUNNING, step.state)
        assertEquals(2, step.attempts)
        assertNull(step.error)
    }

    @Test
    fun finishAndResetSetTheirStates() {
        val id = journal.plan("copy", BatchId.random(), listOf("a", "b"))
        journal.startStep(id, 0)
        journal.startStep(id, 1)

        journal.finishStep(id, 0)
        journal.resetStep(id, 1)

        assertEquals(listOf(StepState.DONE, StepState.PLANNED), journal.steps(id).map { it.state })
    }

    @Test
    fun jobsComeOldestFirstAndFilterByState() {
        val first = journal.plan("copy", BatchId.random(), listOf("a"))
        clock.advance(Duration.ofSeconds(1))
        val second = journal.plan("copy", BatchId.random(), listOf("a"))
        clock.advance(Duration.ofSeconds(1))
        val third = journal.plan("copy", BatchId.random(), listOf("a"))
        journal.moveJob(second, setOf(JobState.QUEUED), JobState.PAUSED)
        journal.moveJob(third, setOf(JobState.QUEUED), JobState.DONE)

        assertEquals(listOf(first, second), journal.jobs(JobState.QUEUED, JobState.PAUSED).map { it.id })
        assertEquals(listOf(third), journal.jobs(JobState.DONE).map { it.id })
    }

    @Test
    fun moveJobUpdatesTheStateAndTheTime() {
        val id = journal.plan("copy", BatchId.random(), listOf("a"))
        clock.advance(Duration.ofMinutes(5))

        assertTrue(journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING))

        assertEquals(JobState.RUNNING, journal.job(id)?.state)
        assertEquals(clock.now, journal.job(id)?.updatedAt)
    }

    @Test
    fun moveJobLeavesAJobInAnotherStateAlone() {
        val id = journal.plan("copy", BatchId.random(), listOf("a"))
        journal.moveJob(id, setOf(JobState.QUEUED), JobState.PAUSED)
        val before = journal.job(id)
        clock.advance(Duration.ofMinutes(5))

        assertFalse(journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING))

        assertEquals(before, journal.job(id))
    }

    @Test
    fun failJobRecordsTheStepAndTheJobTogether() {
        val id = journal.plan("copy", BatchId.random(), listOf("a"))
        journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)
        journal.startStep(id, 0)

        journal.failJob(id, 0, "no space left")

        assertEquals(JobState.FAILED, journal.job(id)?.state)
        val step = journal.steps(id).single()
        assertEquals(StepState.FAILED, step.state)
        assertEquals("no space left", step.error)
    }

    @Test
    fun failJobIsAllOrNothing() {
        val id = journal.plan("copy", BatchId.random(), listOf("a"))
        journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)
        journal.startStep(id, 0)
        val faulty = Journal(openDatabase(FaultySqlDriver(driver, Fault(2) { throw IOException("disk full") })), clock)

        assertFailsWith<IOException> { faulty.failJob(id, 0, "no space left") }

        assertEquals(JobState.RUNNING, journal.job(id)?.state)
        assertEquals(StepState.RUNNING, journal.steps(id).single().state)
    }

    @Test
    fun everythingSurvivesReopeningTheDatabase() {
        val id = journal.plan("copy", BatchId.random(), listOf("a", "b"))
        journal.startStep(id, 0)
        val jobBefore = journal.job(id)
        val stepsBefore = journal.steps(id)
        driver.close()

        fileDriver(file).use { reopened ->
            val again = Journal(openDatabase(reopened), clock)
            assertEquals(jobBefore, again.job(id))
            assertEquals(stepsBefore, again.steps(id))
        }
    }

    @Test
    fun aMissingJobIsNull() {
        assertNull(journal.job(JobId.random()))
    }
}
