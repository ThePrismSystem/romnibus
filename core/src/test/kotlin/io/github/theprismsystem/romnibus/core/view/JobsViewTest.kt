package io.github.theprismsystem.romnibus.core.view

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.jobs.Journal
import org.junit.After
import java.time.Duration
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JobsViewTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val clock = TestClock()
    private val journal = Journal(openDatabase(driver), clock)
    private val view = JobsView(journal)

    @After
    fun close() = driver.close()

    private fun job(
        kind: String = "scan",
        steps: Int = 3,
    ): JobId {
        clock.advance(Duration.ofSeconds(1))
        return journal.plan(kind, BatchId.random(), List(steps) { "{}" })
    }

    private fun finish(
        id: JobId,
        vararg steps: Int,
    ) = steps.forEach { journal.finishStep(id, it) }

    private fun done(id: JobId) {
        journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)
        journal.moveJob(id, setOf(JobState.RUNNING), JobState.DONE)
    }

    @Test
    fun linesListOpenJobsThenRecentlyFinished() {
        val finished = List(6) { job().also(::done) }
        val queued = job()
        val running = job().also { journal.moveJob(it, setOf(JobState.QUEUED), JobState.RUNNING) }
        assertEquals(
            listOf(queued, running) + finished.reversed().take(5),
            view.lines().map { it.id },
        )
    }

    @Test
    fun progressCountsDoneSteps() {
        val id = job(steps = 4)
        finish(id, 0, 1)
        assertEquals(JobLine(id, "scan", JobState.QUEUED, done = 2, total = 4, error = null), view.lines().single())
    }

    @Test
    fun aFailedJobCarriesItsError() {
        val id = job(kind = "data-pack")
        journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)
        journal.failJob(id, 1, "Not enough space")
        val line = view.lines().single()
        assertEquals(JobState.FAILED, line.state)
        assertEquals("Not enough space", line.error)
    }

    @Test
    fun waitingCountsJobsNotDone() {
        job().also(::done)
        job()
        job().also { journal.moveJob(it, setOf(JobState.QUEUED), JobState.PAUSED) }
        assertEquals(2, view.waiting())
    }

    @Test
    fun currentIsTheRunningJobElseTheOldestQueued() {
        assertNull(view.current())
        val first = job()
        val second = job()
        assertEquals(first, view.current()?.id)
        journal.moveJob(second, setOf(JobState.QUEUED), JobState.RUNNING)
        assertEquals(second, view.current()?.id)
    }

    @Test
    fun pausedJobsAreNotAskedAbout() {
        val queued = job()
        val running = job().also { journal.moveJob(it, setOf(JobState.QUEUED), JobState.RUNNING) }
        job().also { journal.moveJob(it, setOf(JobState.QUEUED), JobState.PAUSED) }
        job().also(::done)
        assertEquals(listOf(queued, running), view.toResume().map { it.id })
    }
}
