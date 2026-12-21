package net.programmierecke.radiodroid2.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Loads a cached artwork/favicon file into an ImageBitmap. The JVM
 * implementation decodes with Skia; other platforms can supply their own.
 */
@Composable
expect fun rememberImageFromFile(path: String?): ImageBitmap?
