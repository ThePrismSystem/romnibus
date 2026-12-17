package io.github.theprismsystem.romnibus

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Writes the node as a PNG under the app's external files, in `screens/`, for the visual checks. */
fun SemanticsNodeInteraction.saveCapture(name: String) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val dir = File(context.getExternalFilesDir(null), "screens").apply { mkdirs() }
    File(dir, "$name.png").outputStream().use {
        captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it)
    }
}

private const val PNG_QUALITY = 100
