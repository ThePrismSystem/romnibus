package io.github.theprismsystem.romnibus.core.storage

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

class PathStorageTest : StorageContract() {
    @get:Rule
    val tmp = TemporaryFolder()

    private val root: Path by lazy { tmp.root.toPath() }

    // One temp folder stands in for two volumes: anything under b/ counts as volume B.
    override val storage: Storage by lazy {
        PathStorage(volumeOf = { if (it.startsWith(root.resolve("b"))) "B" else "A" })
    }

    override fun newDir(): Ref = newDirUnder("a")

    override fun newDirOnOtherVolume(): Ref = newDirUnder("b")

    private fun newDirUnder(volume: String): Ref =
        Ref(Files.createDirectories(root.resolve(volume).resolve(UUID.randomUUID().toString())).toString())
}
