package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.storage.Hashing
import io.github.theprismsystem.romnibus.core.storage.NotFoundException
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.storage.TargetExistsException
import io.github.theprismsystem.romnibus.core.storage.VerificationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Copy, rename, move and delete as idempotent steps. None of them ever replaces a file. */
class FileSteps(
    private val storage: Storage,
    private val bufferSize: Int = Hashing.BUFFER_SIZE,
) : StepExecutor {
    override fun isDone(spec: StepSpec): Boolean =
        when (spec) {
            is CopyStep -> matches(spec.targetDir, spec.targetName, spec.size, spec.sha1)
            is RenameStep -> exists(spec.dir, spec.to) && !exists(spec.dir, spec.from)
            is MoveStep -> exists(spec.toDir, spec.name) && !exists(spec.fromDir, spec.name)
            is DeleteStep -> !exists(spec.dir, spec.name)
            is DownloadStep, is ImportDatStep, is InstallCurationStep, is ScanFolderStep, is IdentifyStep ->
                refuse(
                    spec,
                )
        }

    override fun cleanUp(
        context: StepContext,
        spec: StepSpec,
    ) {
        if (spec is CopyStep) storage.delete(spec.targetDir, tempName(context))
    }

    override suspend fun run(
        context: StepContext,
        spec: StepSpec,
    ) {
        when (spec) {
            is CopyStep -> copy(context, spec)
            is RenameStep -> {
                requireExists(spec.dir, spec.from)
                storage.rename(spec.dir, spec.from, spec.to)
                requireLanded(spec.dir, spec.to)
            }
            is MoveStep -> {
                requireExists(spec.fromDir, spec.name)
                storage.move(spec.fromDir, spec.name, spec.toDir)
                requireLanded(spec.toDir, spec.name)
            }
            is DeleteStep -> delete(spec)
            is DownloadStep, is ImportDatStep, is InstallCurationStep, is ScanFolderStep, is IdentifyStep ->
                refuse(
                    spec,
                )
        }
    }

    private suspend fun copy(
        context: StepContext,
        step: CopyStep,
    ) {
        val source = storage.child(step.sourceDir, step.sourceName) ?: throw NotFoundException(step.sourceName)
        requireFree(step.targetDir, step.targetName)
        val temp = tempName(context)
        writeVerified(source, step, temp)
        storage.rename(step.targetDir, temp, step.targetName)
        requireLanded(step.targetDir, step.targetName)
    }

    // Writes the copy under its temp name and checks it against the plan. A copy that fails
    // either way is deleted, so nothing partial is left beside the target.
    private suspend fun writeVerified(
        source: Ref,
        step: CopyStep,
        temp: String,
    ) {
        val tempRef = storage.create(step.targetDir, temp)
        try {
            storage.openRead(source).use { input -> storage.openWrite(tempRef).use { output -> copy(input, output) } }
            if (!matches(step.targetDir, temp, step.size, step.sha1)) {
                throw VerificationException("${step.sourceName} changed since it was planned: the copy doesn't match")
            }
        } catch (e: IOException) {
            storage.delete(step.targetDir, temp)
            throw e
        }
    }

    private suspend fun copy(
        input: InputStream,
        output: OutputStream,
    ) {
        val buffer = ByteArray(bufferSize)
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
        }
    }

    private fun delete(step: DeleteStep) {
        if (!exists(step.dir, step.name)) return
        if (!matches(step.dir, step.name, step.size, step.sha1)) {
            throw VerificationException("${step.name} changed since it was planned")
        }
        val copy = step.copy
        if (copy != null && !matches(copy.dir, copy.name, copy.size, copy.sha1)) {
            throw VerificationException("${step.name} wasn't deleted: its copy ${copy.name} is missing or changed")
        }
        storage.delete(step.dir, step.name)
    }

    private fun matches(
        dir: Ref,
        name: String,
        size: Long,
        sha1: String,
    ): Boolean {
        val ref = storage.child(dir, name) ?: return false
        val sameSize = storage.stat(ref)?.size == size
        return sameSize && storage.openRead(ref).use(Hashing::sha1).equals(sha1, ignoreCase = true)
    }

    private fun exists(
        dir: Ref,
        name: String,
    ) = storage.child(dir, name) != null

    private fun requireFree(
        dir: Ref,
        name: String,
    ) {
        if (exists(dir, name)) throw TargetExistsException(name)
    }

    // A SAF provider may give a renamed or moved file another name, such as "a (1).bin", instead
    // of failing, so the step only counts once the file is under the name it planned.
    private fun requireLanded(
        dir: Ref,
        name: String,
    ) {
        if (!exists(dir, name)) throw VerificationException("storage didn't put the file at $name")
    }

    private fun refuse(spec: StepSpec): Nothing =
        throw IllegalArgumentException("${spec::class.simpleName} isn't a file step")

    private fun requireExists(
        dir: Ref,
        name: String,
    ) {
        if (!exists(dir, name)) throw NotFoundException(name)
    }
}
