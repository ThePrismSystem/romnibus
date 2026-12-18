package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.storage.CrossVolumeException
import io.github.theprismsystem.romnibus.core.storage.NotFoundException
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.storage.TargetExistsException
import io.github.theprismsystem.romnibus.core.storage.VerificationException
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileStepsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val volumes by lazy { Volumes(tmp.root.toPath()) }
    private val steps by lazy { FileSteps(volumes.storage, bufferSize = 4096) }
    private val context = StepContext(JobId.random(), 0)

    private fun copyOf(
        content: ByteArray,
        targetName: String = "a.bin",
    ): CopyStep {
        val source = volumes.dir()
        volumes.write(source, "a.bin", content)
        return CopyStep(source, "a.bin", content.size.toLong(), sha1(content), volumes.dir("b"), targetName)
    }

    @Test
    fun copyWritesTheTargetAndLeavesNoTempFile() =
        runTest {
            val content = bytes(10_000)
            val step = copyOf(content)

            steps.run(context, step)

            assertContentEquals(content, volumes.read(step.targetDir, "a.bin"))
            assertEquals(listOf("a.bin"), volumes.names(step.targetDir))
            assertContentEquals(content, volumes.read(step.sourceDir, "a.bin"))
            assertTrue(steps.isDone(step))
        }

    @Test
    fun copyIsDoneOnlyWhenTheTargetMatchesSizeAndHash() {
        val content = bytes(100)
        val step = copyOf(content)
        assertFalse(steps.isDone(step))

        volumes.write(step.targetDir, "a.bin", bytes(100, seed = 7))
        assertFalse(steps.isDone(step))

        volumes.write(step.targetDir, "a.bin", content)
        assertTrue(steps.isDone(step))
    }

    @Test
    fun copyNeverOverwritesADifferentTarget() =
        runTest {
            val step = copyOf(bytes(100))
            val other = bytes(50, seed = 3)
            volumes.write(step.targetDir, "a.bin", other)

            assertFailsWith<TargetExistsException> { steps.run(context, step) }
            assertContentEquals(other, volumes.read(step.targetDir, "a.bin"))
            assertEquals(listOf("a.bin"), volumes.names(step.targetDir))
        }

    @Test
    fun copyFailsWhenTheSourceChangedAfterPlanning() =
        runTest {
            val step = copyOf(bytes(100))
            volumes.write(step.sourceDir, "a.bin", bytes(100, seed = 9))

            assertFailsWith<VerificationException> { steps.run(context, step) }
            assertEquals(emptyList(), volumes.names(step.targetDir))
        }

    @Test
    fun copyOfAMissingSourceFails() =
        runTest {
            val step = copyOf(bytes(10))
            volumes.storage.delete(step.sourceDir, "a.bin")

            assertFailsWith<NotFoundException> { steps.run(context, step) }
            assertEquals(emptyList(), volumes.names(step.targetDir))
        }

    @Test
    fun copiesToATargetNameOf255Bytes() =
        runTest {
            val name = "é".repeat(126) + "abc"
            val content = bytes(5000)
            val step = copyOf(content, targetName = name)

            steps.run(context, step)

            assertContentEquals(content, volumes.read(step.targetDir, name))
            assertEquals(listOf(name), volumes.names(step.targetDir))
        }

    @Test
    fun cleanUpRemovesOnlyThatStepsTempFile() {
        val step = copyOf(bytes(10))
        val other = StepContext(JobId.random(), 0)
        volumes.write(step.targetDir, tempName(context), bytes(3))
        volumes.write(step.targetDir, tempName(other), bytes(3))

        steps.cleanUp(context, step)

        assertEquals(listOf(tempName(other)), volumes.names(step.targetDir))
    }

    @Test
    fun renameNeverOverwrites() =
        runTest {
            val dir = volumes.dir()
            volumes.write(dir, "a.bin", bytes(5, seed = 1))
            volumes.write(dir, "b.bin", bytes(5, seed = 2))

            assertFailsWith<TargetExistsException> { steps.run(context, RenameStep(dir, "a.bin", "b.bin")) }
            assertContentEquals(bytes(5, seed = 2), volumes.read(dir, "b.bin"))
            assertContentEquals(bytes(5, seed = 1), volumes.read(dir, "a.bin"))
        }

    @Test
    fun renameOfAMissingFileFails() =
        runTest {
            assertFailsWith<NotFoundException> { steps.run(context, RenameStep(volumes.dir(), "a.bin", "b.bin")) }
        }

    @Test
    fun renameIsDoneWhenOnlyTheNewNameExists() =
        runTest {
            val dir = volumes.dir()
            volumes.write(dir, "a.bin", bytes(5))
            val step = RenameStep(dir, "a.bin", "b.bin")
            assertFalse(steps.isDone(step))

            steps.run(context, step)

            assertTrue(steps.isDone(step))
            assertEquals(listOf("b.bin"), volumes.names(dir))
        }

    @Test
    fun moveWithinAVolumeIsDoneAfterRunning() =
        runTest {
            val from = volumes.dir()
            val to = volumes.dir()
            volumes.write(from, "a.bin", bytes(5))
            val step = MoveStep(from, "a.bin", to)
            assertFalse(steps.isDone(step))

            steps.run(context, step)

            assertTrue(steps.isDone(step))
            assertContentEquals(bytes(5), volumes.read(to, "a.bin"))
        }

    @Test
    fun moveAcrossVolumesThrowsCrossVolume() =
        runTest {
            val from = volumes.dir()
            volumes.write(from, "a.bin", bytes(5))

            assertFailsWith<CrossVolumeException> { steps.run(context, MoveStep(from, "a.bin", volumes.dir("b"))) }
            assertContentEquals(bytes(5), volumes.read(from, "a.bin"))
        }

    @Test
    fun moveOfAMissingFileFails() =
        runTest {
            assertFailsWith<NotFoundException> { steps.run(context, MoveStep(volumes.dir(), "a.bin", volumes.dir())) }
        }

    // DATs publish hashes in either case, so a step planned from an uppercase one still matches.
    @Test
    fun aHashInUppercaseMatches() =
        runTest {
            val content = bytes(100)
            val step = copyOf(content).let { it.copy(sha1 = it.sha1.uppercase()) }

            steps.run(context, step)
            val copy = FileCheck(step.targetDir, "a.bin", 100, step.sha1)
            steps.run(context, DeleteStep(step.sourceDir, "a.bin", 100, step.sha1, copy))

            assertTrue(steps.isDone(step))
            assertNull(volumes.read(step.sourceDir, "a.bin"))
        }

    @Test
    fun deleteRemovesTheFileWhenItStillMatches() =
        runTest {
            val dir = volumes.dir()
            volumes.write(dir, "a.bin", bytes(20))
            val step = DeleteStep(dir, "a.bin", 20, sha1(bytes(20)))

            steps.run(context, step)

            assertNull(volumes.read(dir, "a.bin"))
            assertTrue(steps.isDone(step))
        }

    @Test
    fun deleteRefusesAFileThatChanged() =
        runTest {
            val dir = volumes.dir()
            volumes.write(dir, "a.bin", bytes(20, seed = 4))
            val step = DeleteStep(dir, "a.bin", 20, sha1(bytes(20)))

            assertFailsWith<VerificationException> { steps.run(context, step) }
            assertContentEquals(bytes(20, seed = 4), volumes.read(dir, "a.bin"))
        }

    @Test
    fun deleteIsDoneWhenTheFileIsGone() {
        val dir = volumes.dir()

        assertTrue(steps.isDone(DeleteStep(dir, "a.bin", 20, sha1(bytes(20)))))
    }

    @Test
    fun deleteRemovesTheFileWhenItsCopyStillMatches() =
        runTest {
            val dir = volumes.dir()
            val other = volumes.dir("b")
            volumes.write(dir, "a.bin", bytes(20))
            volumes.write(other, "a.bin", bytes(20))
            val copy = FileCheck(other, "a.bin", 20, sha1(bytes(20)))

            steps.run(context, DeleteStep(dir, "a.bin", 20, sha1(bytes(20)), copy))

            assertNull(volumes.read(dir, "a.bin"))
        }

    @Test
    fun deleteRefusesWhenTheCopyItLeavesIsGone() =
        runTest {
            val dir = volumes.dir()
            volumes.write(dir, "a.bin", bytes(20))
            val copy = FileCheck(volumes.dir("b"), "a.bin", 20, sha1(bytes(20)))

            assertFailsWith<VerificationException> {
                steps.run(context, DeleteStep(dir, "a.bin", 20, sha1(bytes(20)), copy))
            }
            assertContentEquals(bytes(20), volumes.read(dir, "a.bin"))
        }

    @Test
    fun copyIsNotDoneWhenTheTargetHasAnotherSize() {
        val content = bytes(100)
        val step = copyOf(content)

        volumes.write(step.targetDir, "a.bin", bytes(99))

        assertFalse(steps.isDone(step))
    }

    /** Lists every file but finds none of them on stat, as when another app deletes one in between. */
    private class GoneOnStat(
        private val delegate: Storage,
    ) : Storage by delegate {
        override fun stat(ref: Ref) = null
    }

    @Test
    fun aTargetThatVanishesBeforeItsStatIsNotDone() {
        val content = bytes(100)
        val step = copyOf(content)
        volumes.write(step.targetDir, "a.bin", content)

        assertFalse(FileSteps(GoneOnStat(volumes.storage), bufferSize = 4096).isDone(step))
    }

    /** Lands every rename and move under another name, as a SAF provider may on a name it dislikes. */
    private class LandsElsewhere(
        private val delegate: Storage,
    ) : Storage by delegate {
        override fun rename(
            dir: Ref,
            name: String,
            newName: String,
        ): Ref = delegate.rename(dir, name, "$newName (1)")

        override fun move(
            fromDir: Ref,
            name: String,
            toDir: Ref,
        ): Ref {
            delegate.move(fromDir, name, toDir)
            return delegate.rename(toDir, name, "$name (1)")
        }
    }

    private val elsewhere by lazy { FileSteps(LandsElsewhere(volumes.storage), bufferSize = 4096) }

    @Test
    fun aCopyThatLandsUnderAnotherNameFails() =
        runTest {
            val step = copyOf(bytes(100))

            assertFailsWith<VerificationException> { elsewhere.run(context, step) }
            assertFalse(steps.isDone(step))
        }

    @Test
    fun aRenameThatLandsUnderAnotherNameFails() =
        runTest {
            val dir = volumes.dir()
            volumes.write(dir, "a.bin", bytes(5))

            assertFailsWith<VerificationException> { elsewhere.run(context, RenameStep(dir, "a.bin", "b.bin")) }
        }

    @Test
    fun aMoveThatLandsUnderAnotherNameFails() =
        runTest {
            val from = volumes.dir()
            volumes.write(from, "a.bin", bytes(5))

            assertFailsWith<VerificationException> { elsewhere.run(context, MoveStep(from, "a.bin", volumes.dir())) }
        }

    @Test
    fun packStepsAreRefused() =
        runTest {
            val dir = volumes.dir()
            val packSteps =
                listOf(
                    DownloadStep("https://x/a", 1, "ab", dir, "a"),
                    ImportDatStep(dir, "a", "ab", "A", DatSource.DATA_PACK),
                    InstallCurationStep(dir, "a", "ab", "clone_list", "A"),
                    ScanFolderStep(1, 1, dir, "snes"),
                    IdentifyStep(1),
                )
            for (step in packSteps) {
                assertFailsWith<IllegalArgumentException> { steps.isDone(step) }
                assertFailsWith<IllegalArgumentException> { steps.run(context, step) }
                steps.cleanUp(context, step)
            }
        }
}
