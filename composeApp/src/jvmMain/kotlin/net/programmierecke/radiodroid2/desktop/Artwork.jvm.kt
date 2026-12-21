package net.programmierecke.radiodroid2.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import java.io.File

@Composable
actual fun rememberImageFromFile(path: String?): ImageBitmap? {
    return remember(path) {
        if (path.isNullOrBlank()) null else {
            try {
                val file = File(path)
                if (!file.isFile || file.length() <= 0 || file.length() > 12L * 1024 * 1024) return@remember null
                Image.makeFromEncoded(file.readBytes()).toComposeImageBitmap()
            } catch (_: Throwable) {
                null
            }
        }
    }
}
