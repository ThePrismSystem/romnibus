package io.github.theprismsystem.romnibus.core.hash

import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.InputStream
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileHasherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val storage = PathStorage()
    private val hasher = FileHasher(storage)
    private val copier = HashRules(header = HeaderRule.COPIER_512)

    private fun generated(
        size: Int,
        seed: Int = 0,
    ) = ByteArray(size) { (it * 31 + seed).toByte() }

    private fun headered(rom: ByteArray) = ByteArray(512) + rom

    private fun file(
        name: String,
        bytes: ByteArray,
    ): Ref = Ref(Files.write(tmp.root.toPath().resolve(name), bytes).toString())

    private fun hash(
        name: String,
        bytes: ByteArray,
        rules: HashRules = HashRules(),
        mode: HashMode = HashMode.FULL,
    ) = hasher.hash(file(name, bytes), name, rules, mode)

    private fun crc(bytes: ByteArray) = "%08x".format(CRC32().apply { update(bytes) }.value)

    private fun sha1(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") {
            "%02x".format(it)
        }

    @Test
    fun rawFileInFullModeHashesItsBytes() {
        val rom = generated(3000)
        val hashed = hash("Game (USA).sfc", rom)
        assertEquals(Container.RAW, hashed.container)
        assertNull(hashed.error)
        val entry = hashed.entries.single()
        assertEquals("Game (USA).sfc", entry.name)
        assertEquals(3000, entry.size)
        assertEquals(sha1(rom), entry.sha1)
    }

    @Test
    fun rawFileInCrcOnlyModeHasNoEntries() {
        val hashed = hash("ffight.bin", generated(10), mode = HashMode.CRC_ONLY)
        assertTrue(hashed.entries.isEmpty())
        assertNull(hashed.error)
    }

    @Test
    fun noneModeNeverOpensTheFile() {
        val refusing =
            object : Storage by storage {
                override fun openRead(ref: Ref): InputStream = error("opened")

                override fun openChannel(ref: Ref): SeekableByteChannel = error("opened")
            }
        val name = "Game.zip"
        val hashed = FileHasher(refusing).hash(file(name, ByteArray(1)), name, HashRules(), HashMode.NONE)
        assertTrue(hashed.entries.isEmpty())
        assertNull(hashed.error)
        assertEquals(Container.ZIP, hashed.container)
    }

    @Test
    fun zipEntriesTakeTheirCrcFromTheCentralDirectory() {
        val rom = generated(5000)
        val entry = hash("Game.zip", ArchiveFixtures.zip(listOf("Game (USA).gb" to rom))).entries.single()
        assertEquals(EntryHash("Game (USA).gb", 5000, crc(rom)), entry)
    }

    @Test
    fun zipEntriesAreDecompressedWhenThePlatformNeedsBytes() {
        val rom = generated(1024)
        val entry = hash("Game.zip", ArchiveFixtures.zip(listOf("Game.smc" to headered(rom))), copier).entries.single()
        assertEquals(sha1(headered(rom)), entry.sha1)
        assertEquals(sha1(rom), entry.alt?.hashes?.sha1)
    }

    @Test
    fun zstdZipEntryIsRead() {
        val rom = generated(4096)
        val zip = ArchiveFixtures.zip(listOf("Game.sfc" to rom), method = ZSTD)
        assertEquals(sha1(rom), hash("Game.zip", zip, copier).entries.single().sha1)
    }

    @Test
    fun bzip2ZipEntryIsRead() {
        val rom = generated(4096)
        val zip = ArchiveFixtures.zip(listOf("Game.sfc" to rom), method = BZIP2)
        assertEquals(sha1(rom), hash("Game.zip", zip, copier).entries.single().sha1)
    }

    @Test
    fun sevenZipEntriesUseTheirStoredCrc() {
        val roms = listOf(generated(2048, seed = 1), generated(300, seed = 2))
        val archive = ArchiveFixtures.solidSevenZip(listOf("ff.bin" to roms[0], "ff2.bin" to roms[1]))
        // Damage the stored data: the CRCs can only come from the header.
        archive[40] = (archive[40] + 1).toByte()
        for (mode in listOf(HashMode.CRC_ONLY, HashMode.FULL)) {
            val hashed = hash("ffight.7z", archive, mode = mode)
            assertNull(hashed.error, mode.name)
            assertEquals(
                listOf(EntryHash("ff.bin", 2048, crc(roms[0])), EntryHash("ff2.bin", 300, crc(roms[1]))),
                hashed.entries,
            )
        }
    }

    @Test
    fun sevenZipEntriesWithoutAStoredCrcAreDecoded() {
        val rom = generated(2048)
        // SevenZOutputFile's CRCs are ones SevenZFile doesn't report.
        val entry =
            hash(
                "ffight.7z",
                ArchiveFixtures.sevenZip(listOf("ff.bin" to rom)),
                mode = HashMode.CRC_ONLY,
            ).entries.single()
        assertEquals(EntryHash("ff.bin", 2048, crc(rom)), entry)
    }

    @Test
    fun aHugeSevenZipDictionaryIsNeverAllocated() {
        val rom = generated(1024)
        // Property 37 is a 1.5 GiB LZMA2 dictionary, what 7-Zip's -md=1536m writes for large discs.
        val archive = ArchiveFixtures.solidSevenZip(listOf("Game.smc" to headered(rom)), lzma2DictionaryProperty = 37)
        assertEquals(crc(headered(rom)), hash("Game.7z", archive, mode = HashMode.CRC_ONLY).entries.single().crc32)
        val needingBytes = hash("Game.7z", archive, copier)
        assertNotNull(needingBytes.error)
        assertTrue(needingBytes.entries.isEmpty())
    }

    @Test
    fun zipInCrcOnlyModeKeepsSizeAndCrc() {
        val rom = generated(3000)
        val entry =
            hash(
                "sf2.zip",
                ArchiveFixtures.zip(listOf("sf2.bin" to rom)),
                mode = HashMode.CRC_ONLY,
            ).entries.single()
        assertEquals(EntryHash("sf2.bin", 3000, crc(rom)), entry)
    }

    @Test
    fun sevenZipIsDecompressedWhenThePlatformNeedsBytes() {
        val roms = listOf(generated(1024, seed = 1), generated(1024, seed = 2))
        val archive = ArchiveFixtures.sevenZip(listOf("a.smc" to headered(roms[0]), "b.smc" to headered(roms[1])))
        val entries = hash("Games.7z", archive, copier).entries
        assertEquals(roms.map { sha1(it) }, entries.map { it.alt?.hashes?.sha1 })
    }

    @Test
    fun directoriesInArchivesAreSkipped() {
        val rom = generated(10)
        assertEquals(
            listOf("dir/a.bin"),
            hash(
                "a.zip",
                ArchiveFixtures.zip(
                    listOf(
                        "dir/" to ByteArray(0),
                        "dir/a.bin" to rom,
                    ),
                ),
            ).entries.map { it.name },
        )
        assertEquals(
            listOf("dir/a.bin"),
            hash(
                "a.7z",
                ArchiveFixtures.sevenZip(
                    listOf(
                        "dir/" to ByteArray(0),
                        "dir/a.bin" to rom,
                    ),
                ),
            ).entries.map { it.name },
        )
    }

    @Test
    fun mainEntryIsTheLargest() {
        val zip =
            ArchiveFixtures.zip(
                listOf(
                    "small.bin" to generated(10),
                    "big.bin" to generated(100),
                    "mid.bin" to generated(50),
                ),
            )
        assertEquals("big.bin", hash("set.zip", zip).mainEntry?.name)
    }

    @Test
    fun aTruncatedZipBecomesAnErrorNotAnException() {
        val zip = ArchiveFixtures.zip(listOf("Game.gb" to generated(5000)))
        val hashed = hash("Game.zip", zip.copyOf(zip.size / 2))
        assertTrue(hashed.entries.isEmpty())
        assertNotNull(hashed.error)
    }

    @Test
    fun aCorruptSevenZipBecomesAnError() {
        val archive = ArchiveFixtures.sevenZip(listOf("a.bin" to generated(5000)))
        for (i in 40 until archive.size - 40) archive[i] = (archive[i].toInt() xor 0x5A).toByte()
        val hashed = hash("a.7z", archive, copier)
        assertTrue(hashed.entries.isEmpty())
        assertNotNull(hashed.error)
    }

    @Test
    fun aFileDeletedBeforeHashingBecomesAnError() {
        val name = "Gone (USA).sfc"
        val ref = file(name, generated(10))
        Files.delete(tmp.root.toPath().resolve(name))
        val hashed = hasher.hash(ref, name, HashRules(), HashMode.FULL)
        assertTrue(hashed.entries.isEmpty())
        assertNotNull(hashed.error)
    }

    @Test
    fun zipNamesWithoutTheUtf8FlagReadAsCp437() {
        val zip = ArchiveFixtures.zip(listOf("Pokémon (USA).gb" to generated(10)), utf8Flag = false)
        assertEquals("Pokémon (USA).gb", hash("p.zip", zip).entries.single().name)
    }

    @Test
    fun chdReportsItsRawSha1AndLogicalSize() {
        val raw = ByteArray(20) { 0x5a }
        val header =
            java.nio.ByteBuffer
                .allocate(124)
                .put("MComprHD".toByteArray(Charsets.US_ASCII))
                .putInt(124)
                .putInt(5)
                .putLong(32, 4_700_000_000)
                .put(64, raw)
                .array()
        val hashed = hash("Game (USA).chd", header + ByteArray(1000))
        assertNull(hashed.error)
        assertEquals(Container.CHD, hashed.container)
        assertEquals(
            listOf(EntryHash("Game (USA).chd", 4_700_000_000, null, sha1 = raw.joinToString("") { "%02x".format(it) })),
            hashed.entries,
        )
    }

    @Test
    fun aFileNamedChdThatIsNotOneIsAnError() {
        val hashed = hash("Fake.chd", generated(500))
        assertNotNull(hashed.error)
        assertTrue(hashed.entries.isEmpty())
    }

    @Test
    fun containersComeFromTheExtension() {
        assertEquals(Container.ZIP, containerOf("A.ZIP"))
        assertEquals(Container.SEVEN_ZIP, containerOf("a.7z"))
        assertEquals(Container.CHD, containerOf("Game (USA).CHD"))
        assertEquals(Container.RAW, containerOf("a.sfc"))
        assertEquals(Container.RAW, containerOf("zip"))
    }

    private companion object {
        const val ZSTD = 93
        const val BZIP2 = 12

        init {
            check(ZipEntry.DEFLATED != ZSTD)
        }
    }
}
