package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.db.Job
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.Step
import java.time.Clock
import java.time.Instant
import java.util.UUID

@JvmInline
value class JobId(
    val value: String,
) {
    companion object {
        fun random() = JobId(UUID.randomUUID().toString())
    }
}

/** The jobs one user action planned together, so undo can reverse them as one. */
@JvmInline
value class BatchId(
    val value: String,
) {
    companion object {
        fun random() = BatchId(UUID.randomUUID().toString())
    }
}

enum class JobState { QUEUED, RUNNING, PAUSED, DONE, FAILED }

enum class StepState { PLANNED, RUNNING, DONE, FAILED }

data class JobRecord(
    val id: JobId,
    val batchId: BatchId,
    val kind: String,
    val state: JobState,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class StepRecord(
    val jobId: JobId,
    val index: Int,
    val spec: String,
    val state: StepState,
    val error: String?,
    val attempts: Int,
)

/** The persisted record of every job and step, written before any file changes. */
class Journal(
    private val db: RomnibusDatabase,
    private val clock: Clock,
) {
    private val queries = db.jobsQueries

    /** Writes the job, QUEUED, and its steps, PLANNED, in one transaction. */
    fun plan(
        kind: String,
        batchId: BatchId,
        specs: List<String>,
    ): JobId {
        val id = JobId.random()
        val now = clock.millis()
        db.transaction {
            queries.insertJob(id.value, batchId.value, kind, JobState.QUEUED, now, now)
            specs.forEachIndexed { index, spec ->
                queries.insertStep(id.value, index.toLong(), spec, StepState.PLANNED)
            }
        }
        return id
    }

    fun job(id: JobId): JobRecord? = queries.job(id.value).executeAsOneOrNull()?.toRecord()

    /** Jobs in any of [states], oldest first. */
    fun jobs(vararg states: JobState): List<JobRecord> =
        queries.jobsInStates(states.toList()).executeAsList().map { it.toRecord() }

    fun steps(id: JobId): List<StepRecord> = queries.stepsOf(id.value).executeAsList().map { it.toRecord() }

    fun startStep(
        id: JobId,
        index: Int,
    ) = queries.startStep(StepState.RUNNING, id.value, index.toLong())

    fun finishStep(
        id: JobId,
        index: Int,
    ) = queries.setStepState(StepState.DONE, null, id.value, index.toLong())

    /** Records the step's failure and fails its job in one transaction. */
    fun failJob(
        id: JobId,
        index: Int,
        error: String,
    ) = db.transaction {
        queries.setStepState(StepState.FAILED, error, id.value, index.toLong())
        queries.moveJob(JobState.FAILED, clock.millis(), id.value, listOf(JobState.RUNNING, JobState.PAUSED))
    }

    fun resetStep(
        id: JobId,
        index: Int,
    ) = queries.setStepState(StepState.PLANNED, null, id.value, index.toLong())

    /** Moves the job to [state] if it's in one of [from]. Returns false, changing nothing, if it isn't. */
    fun moveJob(
        id: JobId,
        from: Set<JobState>,
        state: JobState,
    ): Boolean = queries.moveJob(state, clock.millis(), id.value, from).value == 1L
}

private fun Job.toRecord() =
    JobRecord(
        id = JobId(id),
        batchId = BatchId(batch_id),
        kind = kind,
        state = state,
        createdAt = Instant.ofEpochMilli(created_at),
        updatedAt = Instant.ofEpochMilli(updated_at),
    )

private fun Step.toRecord() =
    StepRecord(
        jobId = JobId(job_id),
        index = idx.toInt(),
        spec = spec,
        state = state,
        error = error,
        attempts = attempts.toInt(),
    )
