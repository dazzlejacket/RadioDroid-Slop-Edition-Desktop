package net.programmierecke.radiodroid2.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import java.io.File

private val cachedAppLogo: ImageBitmap? by lazy {
    try {
        val bytes = DesktopBackend::class.java.getResourceAsStream("/radiodroid-icon.png")?.use { it.readBytes() }
            ?: return@lazy null
        Image.makeFromEncoded(bytes).toComposeImageBitmap()
    } catch (_: Throwable) {
        null
    }
}

/** One decoded file, together with the file facts that invalidate it. */
internal data class CachedArtwork(
    val bitmap: ImageBitmap?,
    val modifiedAtMillis: Long,
    val lengthBytes: Long
)

/**
 * Small process-wide decoded-image cache. Composition is not the right owner
 * for these bitmaps: a lazily recycled station row would otherwise decode the
 * same favicon every time it scrolls back into view.
 */
internal class BoundedArtworkCache(private val capacity: Int = 160) {
    private val entries = object : LinkedHashMap<String, CachedArtwork>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedArtwork>?): Boolean {
            return size > capacity
        }
    }

    fun get(path: String): CachedArtwork? = synchronized(entries) { entries[path] }

    fun put(path: String, modifiedAtMillis: Long, lengthBytes: Long, bitmap: ImageBitmap?) {
        synchronized(entries) {
            entries[path] = CachedArtwork(bitmap, modifiedAtMillis, lengthBytes)
        }
    }

    fun sizeForTest(): Int = synchronized(entries) { entries.size }

    fun clear() = synchronized(entries) { entries.clear() }
}

private val artworkCache = BoundedArtworkCache()

internal fun clearArtworkMemoryCache() {
    artworkCache.clear()
}

/** Reads and decodes one artwork file, using the bounded memory cache. */
internal fun loadArtworkBitmap(path: String): ImageBitmap? {
    val file = File(path)
    if (!file.isFile || file.length() <= 0 || file.length() > 12L * 1024 * 1024) {
        artworkCache.put(path, 0L, 0L, null)
        return null
    }
    val modified = file.lastModified()
    val length = file.length()
    val cached = artworkCache.get(path)
    if (cached != null && cached.modifiedAtMillis == modified && cached.lengthBytes == length) {
        return cached.bitmap
    }
    val bitmap = try {
        Image.makeFromEncoded(file.readBytes()).toComposeImageBitmap()
    } catch (_: Throwable) {
        null
    }
    artworkCache.put(path, modified, length, bitmap)
    return bitmap
}

@Composable
actual fun rememberImageFromFile(path: String?): ImageBitmap? {
    val cachedAtComposition = remember(path) {
        path?.let { artworkCache.get(it)?.bitmap }
    }
    val decoded = produceState(initialValue = cachedAtComposition, path) {
        value = if (path.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) { loadArtworkBitmap(path) }
        }
    }
    return decoded.value
}

@Composable
actual fun rememberAppLogo(): ImageBitmap? = remember { cachedAppLogo }
