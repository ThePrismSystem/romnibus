package io.github.theprismsystem.romnibus.core.jobs

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.CancellationException

/**
 * Runs journaled jobs step by step. Every step is recorded before it starts and after it
 * finishes, so after a kill [reconcile] can tell what happened and the queue picks up from there.
 * Any error in a step fails its job and the queue moves on, so one bad job can't stall the rest.
 */
class JobEngine(
    private val journal: Journal,
    private val executor: StepExecutor,
) {
    fun enqueue(
        kind: String,
        batchId: BatchId,
        steps: List<StepSpec>,
    ): JobId = journal.plan(kind, batchId, steps.map(StepSpecs::encode))

    /**
     * Settles steps left running by a kill: each is cleaned up, then counted done if its effect is
     * in place and planned again if not. A step that can't be settled fails its job. Jobs left
     * running go back to the queue. Returns the queued and paused jobs, oldest first.
     */
    fun reconcile(): List<JobRecord> {
        for (job in journal.jobs(JobState.QUEUED, JobState.RUNNING, JobState.PAUSED)) {
            for (step in journal.steps(job.id).filter { it.state == StepState.RUNNING }) {
                val failure = failureOf { settle(StepContext(job.id, step.index), step.spec) }
                if (failure != null) journal.failJob(job.id, step.index, describe(failure))
            }
            journal.moveJob(job.id, setOf(JobState.RUNNING), JobState.QUEUED)
        }
        return journal.jobs(JobState.QUEUED, JobState.PAUSED)
    }

    /** Runs queued jobs, oldest first, until none are left. */
    suspend fun runQueued() {
        while (true) {
            val job = journal.jobs(JobState.QUEUED).firstOrNull() ?: return
            run(job.id)
        }
    }

    /** A queued job waits; a running one stops after its current step. */
    fun pause(id: JobId) {
        journal.moveJob(id, setOf(JobState.QUEUED, JobState.RUNNING), JobState.PAUSED)
    }

    fun resume(id: JobId) {
        journal.moveJob(id, setOf(JobState.PAUSED), JobState.QUEUED)
    }

    /** Puts a failed job back in the queue from the step that failed; a job in any other state is left alone. */
    fun retry(id: JobId) {
        if (journal.job(id)?.state != JobState.FAILED) return
        journal.steps(id).filter { it.state == StepState.FAILED }.forEach { journal.resetStep(id, it.index) }
        journal.moveJob(id, setOf(JobState.FAILED), JobState.QUEUED)
    }

    private fun settle(
        context: StepContext,
        specText: String,
    ) {
        val spec = StepSpecs.decode(specText)
        executor.cleanUp(context, spec)
        if (executor.isDone(spec)) {
            journal.finishStep(context.jobId, context.index)
        } else {
            journal.resetStep(context.jobId, context.index)
        }
    }

    private suspend fun run(id: JobId) {
        // A pause recorded since the job was picked wins.
        if (!journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)) return
        // Stops at the first step that fails, once the job is no longer running (paused), or
        // when the coroutine is cancelled, which leaves the job for the next reconcile.
        val finished =
            journal.steps(id).filter { it.state != StepState.DONE }.all { step ->
                currentCoroutineContext().ensureActive()
                journal.job(id)?.state == JobState.RUNNING && runStep(StepContext(id, step.index), step.spec)
            }
        if (finished) journal.moveJob(id, setOf(JobState.RUNNING), JobState.DONE)
    }

    /** Returns false when the step failed; the step and its job are recorded as failed. */
    private suspend fun runStep(
        context: StepContext,
        specText: String,
    ): Boolean {
        journal.startStep(context.jobId, context.index)
        val failure =
            failureOf {
                val spec = StepSpecs.decode(specText)
                if (!executor.isDone(spec)) {
                    executor.cleanUp(context, spec)
                    executor.run(context, spec)
                }
            }
        if (failure == null) {
            journal.finishStep(context.jobId, context.index)
        } else {
            // What the failed attempt left is removed now if it can be. A retry cleans up first too.
            failureOf { executor.cleanUp(context, StepSpecs.decode(specText)) }
            journal.failJob(context.jobId, context.index, describe(failure))
        }
        return failure == null
    }
}

/**
 * Runs [block] and returns what it threw, or null. Cancellation isn't a failure, so it passes
 * through, and so do Errors, which no job can recover from.
 */
private inline fun failureOf(block: () -> Unit): Exception? =
    try {
        block()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e
    }

private fun describe(failure: Exception): String = failure.message ?: failure.javaClass.simpleName
