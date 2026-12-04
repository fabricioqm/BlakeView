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
    fun `removes Android trash prefix from names`() {
        assertEquals("IMG_1.jpg", MediaClassifier.cleanTrashedName(".trashed-1700000000-IMG_1.jpg"))
        assertEquals("IMG_1.jpg", MediaClassifier.cleanTrashedName("IMG_1.jpg"))
    }
}

class TrashPolicyTest {
    private val day = TrashPolicy.DAY_MS
    private val t0 = 1_700_000_000_000L

    @Test
    fun `trashed date comes from the app record, else from Android expiry`() {
        assertEquals(t0, TrashPolicy.trashedAt(t0, t0 + 30 * day, fallbackMs = 0))
        assertEquals(t0, TrashPolicy.trashedAt(null, t0 + 30 * day, fallbackMs = 0))
        assertEquals(42L, TrashPolicy.trashedAt(null, null, fallbackMs = 42))
    }

    @Test
    fun `expiry is the earliest of the app period and the system limit`() {
        val system = t0 + 30 * day
        assertEquals(t0 + 7 * day, TrashPolicy.expiresAt(t0, system, autoDeleteDays = 7))
        assertEquals(system, TrashPolicy.expiresAt(t0, system, autoDeleteDays = 30))
        // Disabled: the app never purges, Android still does at 30 days.
        assertEquals(system, TrashPolicy.expiresAt(t0, system, autoDeleteDays = TrashPolicy.DISABLED))
    }

    @Test
    fun `days in trash and days left`() {
        assertEquals(0, TrashPolicy.daysInTrash(t0, t0 + day - 1))
        assertEquals(3, TrashPolicy.daysInTrash(t0, t0 + 3 * day + 5))
        assertEquals(30, TrashPolicy.daysLeft(t0 + 30 * day, t0))
        assertEquals(1, TrashPolicy.daysLeft(t0 + day, t0 + 1))
        assertEquals(0, TrashPolicy.daysLeft(t0, t0 + day))
    }

    @Test
    fun `app purges only with a period shorter than 30 days`() {
        assertTrue(TrashPolicy.isExpiredByApp(t0, 7, t0 + 7 * day))
        assertFalse(TrashPolicy.isExpiredByApp(t0, 7, t0 + 7 * day - 1))
        assertFalse(TrashPolicy.isExpiredByApp(t0, TrashPolicy.DISABLED, t0 + 365 * day))
        assertFalse(TrashPolicy.isExpiredByApp(t0, 30, t0 + 31 * day)) // Android handles it
    }

    @Test
    fun `days are clamped to 0-30`() {
        assertEquals(0, TrashPolicy.clampDays(-5))
        assertEquals(30, TrashPolicy.clampDays(90))
        assertEquals(15, TrashPolicy.clampDays(15))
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
            MediaSource.Trash,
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
