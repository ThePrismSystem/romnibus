package io.github.theprismsystem.romnibus.core.jobs

import java.io.IOException

/**
 * Runs journaled jobs step by step. Every step is recorded before it starts and after it
 * finishes, so after a kill [reconcile] can tell what happened and the queue picks up from there.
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
     * in place and planned again if not. Jobs left running go back to the queue. Returns the
     * queued and paused jobs, oldest first.
     */
    fun reconcile(): List<JobRecord> {
        for (job in journal.jobs(JobState.QUEUED, JobState.RUNNING, JobState.PAUSED)) {
            for (step in journal.steps(job.id).filter { it.state == StepState.RUNNING }) {
                val spec = StepSpecs.decode(step.spec)
                executor.cleanUp(StepContext(job.id, step.index), spec)
                if (executor.isDone(
                        spec,
                    )
                ) {
                    journal.finishStep(job.id, step.index)
                } else {
                    journal.resetStep(job.id, step.index)
                }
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

    private suspend fun run(id: JobId) {
        // A pause recorded since the job was picked wins.
        if (!journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)) return
        // Stops at the first step that fails, or once the job is no longer running (paused).
        val finished =
            journal.steps(id).filter { it.state != StepState.DONE }.all { step ->
                journal.job(id)?.state == JobState.RUNNING && runStep(id, step.index, StepSpecs.decode(step.spec))
            }
        if (finished) journal.moveJob(id, setOf(JobState.RUNNING), JobState.DONE)
    }

    /** Returns false when the step failed; the step and its job are recorded as failed. */
    private suspend fun runStep(
        id: JobId,
        index: Int,
        spec: StepSpec,
    ): Boolean {
        val context = StepContext(id, index)
        journal.startStep(id, index)
        if (!executor.isDone(spec)) {
            try {
                executor.cleanUp(context, spec)
                executor.run(context, spec)
            } catch (e: IOException) {
                cleanUpAfterFailure(context, spec)
                journal.failJob(id, index, e.message ?: e.javaClass.simpleName)
                return false
            }
        }
        journal.finishStep(id, index)
        return true
    }

    private fun cleanUpAfterFailure(
        context: StepContext,
        spec: StepSpec,
    ) {
        try {
            executor.cleanUp(context, spec)
        } catch (_: IOException) {
            // The step's failure is what gets recorded. Whatever is left, the next attempt or
            // reconcile cleans up first.
        }
    }
}
