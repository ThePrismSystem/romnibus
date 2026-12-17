package io.github.theprismsystem.romnibus.core.jobs

data class StepContext(
    val jobId: JobId,
    val index: Int,
)

/**
 * The temp file a step writes before its output takes its real name. The name never grows with
 * the target's, so a target at the file system's name limit still gets a temp file.
 */
fun tempName(context: StepContext): String = ".romnibus-${context.jobId.value}-${context.index}.part"

/** Runs steps so that running one again, or after an interruption, is always safe. */
interface StepExecutor {
    /** Whether the step's effect is already in place. */
    fun isDone(spec: StepSpec): Boolean

    /** Removes what an interrupted attempt left behind. */
    fun cleanUp(
        context: StepContext,
        spec: StepSpec,
    )

    /** Returns only once the effect is in place and verified. */
    suspend fun run(
        context: StepContext,
        spec: StepSpec,
    )
}
