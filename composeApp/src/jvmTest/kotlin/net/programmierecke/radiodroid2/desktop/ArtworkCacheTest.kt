package net.programmierecke.radiodroid2.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ArtworkCacheTest {
    @Test
    fun pngFilesDecodeIntoBitmaps() {
        val file = kotlin.io.path.createTempFile(suffix = ".png").toFile()
        try {
            val image = java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            image.setRGB(0, 0, java.awt.Color.RED.rgb)
            javax.imageio.ImageIO.write(image, "png", file)

            val bitmap = loadArtworkBitmap(file.absolutePath)

            kotlin.test.assertNotNull(bitmap)
            kotlin.test.assertEquals(8, bitmap.width)
            kotlin.test.assertEquals(8, bitmap.height)
        } finally {
            file.delete()
        }
    }

    @Test
    fun theCacheIsBoundedAndEvictsTheLeastRecentlyReadEntry() {
        val cache = BoundedArtworkCache(capacity = 2)
        cache.put("one", 1L, 10L, null)
        cache.put("two", 1L, 10L, null)
        assertNotNull(cache.get("one"), "reading an entry makes it the newest entry")
        cache.put("three", 1L, 10L, null)

        assertEquals(2, cache.sizeForTest())
        assertNotNull(cache.get("one"))
        assertNull(cache.get("two"), "the untouched entry is the one that leaves the cache")
        assertNotNull(cache.get("three"))
    }

    @Test
    fun negativeLookupsAreCachedSeparatelyByFileFacts() {
        val cache = BoundedArtworkCache(capacity = 2)
        cache.put("missing", 0L, 0L, null)
        val entry = cache.get("missing")

        assertNotNull(entry)
        assertNull(entry?.bitmap)
        assertEquals(0L, entry?.modifiedAtMillis)
        assertEquals(0L, entry?.lengthBytes)
    }
}
