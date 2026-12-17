package io.github.theprismsystem.romnibus.storage

import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import kotlin.test.assertContentEquals

@RunWith(AndroidJUnit4::class)
class SyncedDescriptorStreamTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun aFileIsWrittenAndSyncedOnClose() {
        val file = File(context.cacheDir, "synced-${UUID.randomUUID()}").apply { createNewFile() }
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_WRITE_ONLY)

        SyncedDescriptorStream(descriptor).use { it.write(byteArrayOf(1, 2, 3)) }

        assertContentEquals(byteArrayOf(1, 2, 3), file.readBytes())
        file.delete()
    }

    // A cloud provider may hand out a pipe, which can't be synced (EINVAL).
    @Test
    fun aPipeClosesWithoutSyncing() {
        val (read, write) = ParcelFileDescriptor.createPipe()

        SyncedDescriptorStream(write).use { it.write(1) }

        ParcelFileDescriptor.AutoCloseInputStream(read).use { assertContentEquals(byteArrayOf(1), it.readBytes()) }
    }
}
