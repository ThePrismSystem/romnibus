package io.github.theprismsystem.romnibus.core.pack

import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.jobs.CopyStep
import io.github.theprismsystem.romnibus.core.jobs.DeleteStep
import io.github.theprismsystem.romnibus.core.jobs.DownloadStep
import io.github.theprismsystem.romnibus.core.jobs.IdentifyStep
import io.github.theprismsystem.romnibus.core.jobs.ImportDatStep
import io.github.theprismsystem.romnibus.core.jobs.MoveStep
import io.github.theprismsystem.romnibus.core.jobs.RenameStep
import io.github.theprismsystem.romnibus.core.jobs.ScanFolderStep
import io.github.theprismsystem.romnibus.core.jobs.StepContext
import io.github.theprismsystem.romnibus.core.jobs.StepExecutor
import io.github.theprismsystem.romnibus.core.jobs.StepSpec
import io.github.theprismsystem.romnibus.core.jobs.tempName
import io.github.theprismsystem.romnibus.core.platform.Platforms
import io.github.theprismsystem.romnibus.core.storage.Hashing
import io.github.theprismsystem.romnibus.core.storage.NotFoundException
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.storage.VerificationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.tukaani.xz.XZInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Downloads data pack files and imports their DATs, as idempotent steps. */
class PackSteps(
    private val storage: Storage,
    private val http: Http,
    private val dats: DatStore,
) : StepExecutor {
    /** An import counts once the DAT is stored and its download deleted, so a kill between the two still deletes it. */
    override fun isDone(spec: StepSpec): Boolean =
        when (spec) {
            is DownloadStep -> matches(spec.dir, spec.name, spec.size, spec.sha256)
            is ImportDatStep -> imported(spec) && storage.child(spec.dir, spec.name) == null
            is CopyStep, is RenameStep, is MoveStep, is DeleteStep, is ScanFolderStep, is IdentifyStep -> refuse(spec)
        }

    // An import leaves nothing to clean up: its staging rows are what let it resume.
    override fun cleanUp(
        context: StepContext,
        spec: StepSpec,
    ) {
        if (spec is DownloadStep) storage.delete(spec.dir, tempName(context))
    }

    override suspend fun run(
        context: StepContext,
        spec: StepSpec,
    ) {
        when (spec) {
            is DownloadStep -> download(context, spec)
            is ImportDatStep -> import(spec)
            is CopyStep, is RenameStep, is MoveStep, is DeleteStep, is ScanFolderStep, is IdentifyStep -> refuse(spec)
        }
    }

    // Streams into the temp name and checks what landed before it takes the step's name, so a file under that name
    // is always whole. One that doesn't match is from an older attempt and is replaced.
    private suspend fun download(
        context: StepContext,
        step: DownloadStep,
    ) {
        val temp = tempName(context)
        val ref = storage.create(step.dir, temp)
        try {
            http.get(step.url).use { response ->
                response.requireOk(step.url)
                storage.openWrite(ref).use { output -> copy(response.body, output) }
            }
            if (!matches(step.dir, temp, step.size, step.sha256)) {
                throw VerificationException("${step.name} doesn't match the data pack's manifest")
            }
        } catch (e: IOException) {
            storage.delete(step.dir, temp)
            throw e
        }
        storage.delete(step.dir, step.name)
        storage.rename(step.dir, temp, step.name)
    }

    private fun import(step: ImportDatStep) {
        if (!imported(step)) {
            val ref = storage.child(step.dir, step.name) ?: throw NotFoundException(step.name)
            XZInputStream(
                storage.openRead(ref).buffered(),
            ).use { dats.import(it, step.source, step.sha256, step.datName) }
        }
        storage.delete(step.dir, step.name)
    }

    // A pack DAT never replaces one the user imported for the same platforms, so that one settles the step too.
    private fun imported(step: ImportDatStep): Boolean {
        if (dats.active(step.datName)?.sha256 == step.sha256) return true
        return step.source == DatSource.DATA_PACK &&
            Platforms.datNames(step.datName).any { dats.active(it)?.source == DatSource.IMPORTED }
    }

    private suspend fun copy(
        input: InputStream,
        output: OutputStream,
    ) {
        val buffer = ByteArray(Hashing.BUFFER_SIZE)
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
        }
    }

    private fun matches(
        dir: Ref,
        name: String,
        size: Long,
        sha256: String,
    ): Boolean {
        val ref = storage.child(dir, name) ?: return false
        return storage.stat(ref)?.size == size && storage.openRead(ref).use(Hashing::sha256) == sha256
    }

    private fun refuse(spec: StepSpec): Nothing =
        throw IllegalArgumentException("${spec::class.simpleName} isn't a data pack step")
}
