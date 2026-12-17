package io.github.theprismsystem.romnibus.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@RunWith(AndroidJUnit4::class)
class PathStorageDeviceTest {
    private val dir =
        File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "keys-${System.nanoTime()}")
            .apply { mkdirs() }

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun filesHaveKeysOnAndroid() {
        val storage = PathStorage()
        val ref = storage.create(Ref(dir.path), "a.bin")
        val key = assertNotNull(storage.stat(ref)?.fileKey)
        val renamed = storage.rename(Ref(dir.path), "a.bin", "b.bin")
        assertEquals(key, storage.stat(renamed)?.fileKey)
    }
}
