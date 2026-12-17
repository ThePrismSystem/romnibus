package io.github.theprismsystem.romnibus.storage

import android.content.ComponentName
import android.content.pm.PackageManager
import android.provider.DocumentsContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.theprismsystem.romnibus.core.hash.ArchiveFixtures
import io.github.theprismsystem.romnibus.core.hash.FileHasher
import io.github.theprismsystem.romnibus.core.hash.HashMode
import io.github.theprismsystem.romnibus.core.hash.HashRules
import io.github.theprismsystem.romnibus.core.hash.HashedFile
import io.github.theprismsystem.romnibus.core.hash.HeaderRule
import io.github.theprismsystem.romnibus.core.storage.Ref
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Archive reading through SafStorage on the device, where zstd is a native library and charsets come from ICU. */
@RunWith(AndroidJUnit4::class)
class ArchiveOnDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val authority = "${context.packageName}.testdocuments"
    private val storage = SafStorage(context.contentResolver)
    private val copier = HashRules(header = HeaderRule.COPIER_512)

    @Before
    fun enableProvider() =
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, TestDocumentsProvider::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )

    @After
    fun cleanUp() {
        File(context.filesDir, "testdocuments/a").listFiles()?.forEach { it.deleteRecursively() }
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, TestDocumentsProvider::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            PackageManager.DONT_KILL_APP,
        )
    }

    private fun generated(size: Int) = ByteArray(size) { (it * 31 + 7).toByte() }

    private fun sha1(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") {
            "%02x".format(it)
        }

    private fun hash(
        name: String,
        bytes: ByteArray,
        rules: HashRules,
    ): HashedFile {
        val tree = DocumentsContract.buildTreeDocumentUri(authority, "a:")
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, "a:")
        val dir =
            Ref(
                checkNotNull(
                    DocumentsContract.createDocument(
                        context.contentResolver,
                        root,
                        DocumentsContract.Document.MIME_TYPE_DIR,
                        "test-${UUID.randomUUID()}",
                    ),
                ).toString(),
            )
        val ref = storage.create(dir, name)
        storage.openWrite(ref).use { it.write(bytes) }
        return FileHasher(storage).hash(ref, name, rules, HashMode.FULL)
    }

    @Test
    fun zstdZipHashesOnTheDevice() {
        val rom = generated(4096)
        val hashed = hash("Game.zip", ArchiveFixtures.zip(listOf("Game.sfc" to rom), method = ZSTD), copier)
        assertNull(hashed.error)
        assertEquals(sha1(rom), hashed.entries.single().sha1)
    }

    @Test
    fun sevenZipHashesOnTheDevice() {
        val rom = generated(4096)
        val hashed = hash("Game.7z", ArchiveFixtures.sevenZip(listOf("Game.sfc" to rom)), copier)
        assertNull(hashed.error)
        assertEquals(sha1(rom), hashed.entries.single().sha1)
    }

    @Test
    fun zipNamesWithoutTheUtf8FlagReadAsCp437() {
        val zip = ArchiveFixtures.zip(listOf("Pokémon (USA).gb" to generated(10)), utf8Flag = false)
        assertEquals("Pokémon (USA).gb", hash("p.zip", zip, HashRules()).entries.single().name)
    }

    private companion object {
        const val ZSTD = 93
    }
}
