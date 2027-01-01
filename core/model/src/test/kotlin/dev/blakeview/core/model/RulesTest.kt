package dev.blakeview.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MediaClassifierTest {
    @Test
    fun `categorizes common Android folders`() {
        assertEquals(MediaCategory.CAMERA, MediaClassifier.categorize("DCIM/Camera/", "IMG_1.jpg"))
        assertEquals(MediaCategory.SCREENSHOT, MediaClassifier.categorize("Pictures/Screenshots/", "Screenshot_1.png"))
        assertEquals(MediaCategory.SCREENSHOT, MediaClassifier.categorize("DCIM/Screenshots/", "a.png"))
        assertEquals(MediaCategory.SCREEN_RECORDING, MediaClassifier.categorize("Movies/ScreenRecordings/", "rec.mp4"))
        assertEquals(MediaCategory.DOWNLOAD, MediaClassifier.categorize("Download/", "meme.gif"))
        assertEquals(MediaCategory.MESSAGING, MediaClassifier.categorize("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/", "IMG-1.jpg"))
        assertEquals(MediaCategory.MESSAGING, MediaClassifier.categorize("Pictures/Telegram/", "x.jpg"))
        assertEquals(MediaCategory.OTHER, MediaClassifier.categorize("Pictures/Viajes/", "x.jpg"))
    }

    @Test
    fun `finds the app a file came from`() {
        fun origin(path: String, name: String = "x.jpg") = MediaClassifier.originApp(path, name)
        assertEquals("WhatsApp", origin("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"))
        assertEquals("WhatsApp Business", origin("Android/media/com.whatsapp.w4b/WhatsApp Business/Media/"))
        assertEquals("Telegram", origin("Pictures/Telegram/"))
        assertEquals("BlakeView", origin("Movies/BlakeView/"))
        assertEquals("BlakeView", origin("Pictures/BlakeView/"))
        assertEquals("WhatsApp", origin("com.whatsapp.provider.media"))
        assertEquals("Messenger", origin("com.facebook.orca"))
        assertEquals("Telegram", origin("org.telegram.messenger"))
        assertEquals("WhatsApp", origin("Pictures/Viajes/", "IMG-20251224-WA0007.jpg"))
        assertEquals("WhatsApp", origin("", "VID-20251224-WA0007(1).mp4"))
        assertNull(origin("DCIM/Camera/", "IMG_20251224_101112.jpg"))
    }

    @Test
    fun `names the usual codecs and leaves the rest readable`() {
        assertEquals("H.265 (HEVC)", CodecNames.of("video/hevc"))
        assertEquals("AAC", CodecNames.of("audio/mp4a-latm"))
        assertEquals("MS-WMV", CodecNames.of("video/x-ms-wmv"))
    }
}

class FileNamesTest {
    @Test
    fun `validates names`() {
        assertNull(FileNames.validate("Vacaciones 2025"))
        assertEquals(NameError.EMPTY, FileNames.validate("   "))
        assertEquals(NameError.INVALID_CHARACTERS, FileNames.validate("a/b"))
        assertEquals(NameError.INVALID_CHARACTERS, FileNames.validate("a:b"))
        assertEquals(NameError.RESERVED, FileNames.validate(".."))
        assertEquals(NameError.RESERVED, FileNames.validate(".trashed-1-x"))
        assertEquals(NameError.TOO_LONG, FileNames.validate("x".repeat(201)))
    }

    @Test
    fun `keeps the original extension when renaming`() {
        assertEquals("playa.jpg", FileNames.withExtension("playa", "jpg"))
        assertEquals("playa.JPG", FileNames.withExtension("playa.JPG", "jpg"))
        assertEquals("sin_ext", FileNames.withExtension("sin_ext", ""))
    }

    @Test
    fun `builds folder relative paths`() {
        assertEquals("Pictures/Viajes/", FileNames.folderPath("Pictures", "Viajes"))
        assertEquals("DCIM/Mi carpeta/", FileNames.folderPath("DCIM/", " Mi carpeta "))
    }
}

class MediaSourceTest {
    @Test
    fun `every source survives encode and decode`() {
        val sources = listOf(
            MediaSource.Timeline(),
            MediaSource.Timeline(MediaFilter.VIDEOS),
            MediaSource.Folder(-123456789L),
            MediaSource.Album(7),
            MediaSource.Favorites,
            MediaSource.Category(MediaFilter.SCREENSHOTS),
            MediaSource.Search("playa: verano", MediaFilter.PHOTOS),
            MediaSource.LargestFirst,
            MediaSource.Duplicates("abc123"),
            MediaSource.Single(99),
        )
        sources.forEach { assertEquals(it, MediaSource.decode(it.encode())) }
    }

    @Test
    fun `filters match the right items`() {
        val video = media(1, type = MediaType.VIDEO)
        val shot = media(2, path = "Pictures/Screenshots/")
        val gif = media(3, path = "Download/", name = "a.gif", mime = "image/gif")
        assertTrue(MediaFilter.VIDEOS.matches(video))
        assertFalse(MediaFilter.PHOTOS.matches(video))
        assertTrue(MediaFilter.SCREENSHOTS.matches(shot))
        assertTrue(MediaFilter.GIFS.matches(gif))
        assertTrue(MediaFilter.DOWNLOADS.matches(gif))
        assertFalse(MediaFilter.CAMERA.matches(gif))
    }

    @Test
    fun `duplicate group reclaimable space`() {
        val group = DuplicateGroup("h", 500, listOf(media(1), media(2), media(3)))
        assertEquals(1000, group.reclaimableBytes)
    }
}
