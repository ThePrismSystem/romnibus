package io.github.theprismsystem.romnibus.core.view

import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobRecord
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.jobs.Journal
import io.github.theprismsystem.romnibus.core.jobs.StepState

/** A job as the queue shows it: [done] of its [total] steps, and the failed step's [error]. */
data class JobLine(
    val id: JobId,
    val kind: String,
    val state: JobState,
    val done: Int,
    val total: Int,
    val error: String?,
)

/** What the Jobs panel, the running job's strip and the resume prompt show, read from the journal. */
class JobsView(
    private val journal: Journal,
) {
    /** Every job not done, oldest first, then the most recently finished ones. */
    fun lines(): List<JobLine> {
        val finished = journal.jobs(JobState.DONE).sortedByDescending { it.updatedAt }.take(RECENT)
        return (open() + finished).map(::line)
    }

    /** The jobs not done, for the Jobs tab's count. */
    fun waiting(): Int = open().size

    /** The running job, else the oldest queued one. */
    fun current(): JobLine? =
        (journal.jobs(JobState.RUNNING).firstOrNull() ?: journal.jobs(JobState.QUEUED).firstOrNull())?.let(::line)

    /** The jobs a new process finds queued or left running, which the resume prompt asks about. Paused ones stay. */
    fun toResume(): List<JobLine> = journal.jobs(JobState.QUEUED, JobState.RUNNING).map(::line)

    private fun open() = journal.jobs(JobState.QUEUED, JobState.RUNNING, JobState.PAUSED, JobState.FAILED)

    private fun line(job: JobRecord): JobLine {
        val steps = journal.steps(job.id)
        return JobLine(
            id = job.id,
            kind = job.kind,
            state = job.state,
            done = steps.count { it.state == StepState.DONE },
            total = steps.size,
            error = steps.firstOrNull { it.state == StepState.FAILED }?.error,
        )
    }

    private companion object {
        const val RECENT = 5
    }
}
