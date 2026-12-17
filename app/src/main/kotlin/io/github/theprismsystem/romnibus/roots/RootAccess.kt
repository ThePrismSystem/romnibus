@file:DeviceOnly

package io.github.theprismsystem.romnibus.roots

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.core.storage.Ref
import java.io.File

/** How Romnibus reaches folders on this device: all-files access, the folder picker's grants, and the volumes. */
@DeviceOnly
class RootAccess(
    private val context: Context,
) {
    private val storage = context.getSystemService(StorageManager::class.java)

    // All-files access came with Android 11; on Android 10 the picker is the only way in.
    fun access(): Access {
        val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        return Access(allFiles = canAsk && Environment.isExternalStorageManager(), canAsk = canAsk)
    }

    /** Android's page where the user allows Romnibus all-files access. */
    @RequiresApi(Build.VERSION_CODES.R)
    fun settings(): Intent =
        Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.fromParts("package", context.packageName, null),
        )

    /** The storage volumes that are in, by the names Android gives them. */
    fun volumes(): List<Folder> =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            emptyList()
        } else {
            storage.storageVolumes.mapNotNull { volume ->
                volume.directory?.let { Folder(volume.getDescription(context), it.path) }
            }
        }

    /** The folders inside [path] by name, leaving out hidden ones. */
    fun folders(path: String): List<Folder> =
        File(path)
            .listFiles { file -> file.isDirectory && !file.name.startsWith(".") }
            .orEmpty()
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            .map { Folder(it.name, it.path) }

    /**
     * Keeps read and write access to the [tree] the folder picker gave, and gives the ref of the folder it names.
     * Throws SecurityException when Android won't keep it. The app's own providers need no grant.
     */
    fun keep(tree: Uri): Ref {
        val owner = tree.authority?.let { context.packageManager.resolveContentProvider(it, 0)?.packageName }
        if (owner != context.packageName) context.contentResolver.takePersistableUriPermission(tree, ACCESS)
        return Ref(
            DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)).toString(),
        )
    }

    /** Lets go of the picker's grant behind [ref], once its root has left the library. */
    fun release(ref: Ref) {
        if (!ref.id.startsWith(CONTENT)) return
        val uri = ref.id.toUri()
        val tree = DocumentsContract.buildTreeDocumentUri(uri.authority, DocumentsContract.getTreeDocumentId(uri))
        if (context.contentResolver.persistedUriPermissions.any { it.uri == tree }) {
            context.contentResolver.releasePersistableUriPermission(tree, ACCESS)
        }
    }

    /** The name of the storage volume [ref] is on, as Android gives it, or null for a provider's own volumes. */
    fun volumeName(ref: Ref): String? {
        val volume =
            if (ref.id.startsWith(CONTENT)) {
                val id = DocumentsContract.getDocumentId(ref.id.toUri()).substringBefore(':')
                storage.storageVolumes.firstOrNull { if (id == PRIMARY) it.isPrimary else it.uuid == id }
            } else {
                storage.getStorageVolume(File(ref.id))
            }
        return volume?.getDescription(context)
    }

    private companion object {
        const val CONTENT = "content://"
        const val PRIMARY = "primary"
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
