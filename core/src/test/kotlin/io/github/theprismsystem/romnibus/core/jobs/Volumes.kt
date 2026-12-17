package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.storage.Hashing
import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

/** Two volumes inside one temp folder: anything under b/ counts as volume B. */
class Volumes(
    private val root: Path,
) {
    val storage = PathStorage(volumeOf = { if (it.startsWith(root.resolve("b"))) "B" else "A" })

    fun dir(
        volume: String = "a",
        name: String = UUID.randomUUID().toString(),
    ): Ref = Ref(Files.createDirectories(root.resolve(volume).resolve(name)).toString())

    fun write(
        dir: Ref,
        name: String,
        bytes: ByteArray,
    ): Ref {
        val ref = storage.child(dir, name) ?: storage.create(dir, name)
        storage.openWrite(ref).use { it.write(bytes) }
        return ref
    }

    /** The file's bytes, or null when it's missing. */
    fun read(
        dir: Ref,
        name: String,
    ): ByteArray? = storage.child(dir, name)?.let { ref -> storage.openRead(ref).use { it.readBytes() } }

    fun names(dir: Ref): List<String> = storage.list(dir).map { it.name }.sorted()

    /** Every file under the volumes, by path relative to the root, mapped to its SHA-1. */
    fun tree(): Map<String, String> =
        Files.walk(root).use { paths ->
            paths
                .filter { Files.isRegularFile(it) }
                .toList()
                .associate { root.relativize(it).toString() to Files.newInputStream(it).use(Hashing::sha1) }
        }
}

fun bytes(
    size: Int,
    seed: Int = 0,
): ByteArray = ByteArray(size) { ((it + seed) % 251).toByte() }

fun sha1(bytes: ByteArray): String = Hashing.sha1(bytes.inputStream())
