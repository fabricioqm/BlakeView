package dev.blakeview.core.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import dev.blakeview.core.data.details.MediaDetailsLoader
import dev.blakeview.core.model.MediaDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowMediaExtractor
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaDetailsLoaderTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val loader = MediaDetailsLoader(context, Dispatchers.IO)

    private fun load(file: File, isVideo: Boolean): MediaDetails =
        runBlocking { loader.load(Uri.fromFile(file).toString(), isVideo) }

    private fun picture(name: String, format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG): File =
        File(context.cacheDir, name).also { file ->
            file.outputStream().use { Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).compress(format, 90, it) }
        }

    @Test
    fun readsWhatTheCameraWroteInAPhoto() {
        val file = picture("a.jpg")
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_MAKE, "Google")
            setAttribute(ExifInterface.TAG_MODEL, "Pixel 9")
            setAttribute(ExifInterface.TAG_F_NUMBER, "1.7")
            setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "0.008")
            setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "125")
            setAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, "24")
            setAttribute(ExifInterface.TAG_WHITE_BALANCE, "0")
            setAttribute(ExifInterface.TAG_ORIENTATION, "6")
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2025:12:24 10:11:12")
            setLatLong(-12.0464, -77.0428)
            saveAttributes()
        }
        val details = load(file, isVideo = false)
        assertTrue(details.readable)
        assertEquals("Google Pixel 9", details.camera)
        assertEquals(1.7, details.aperture)
        assertEquals(125, details.iso)
        assertEquals(24, details.focalLength35mm)
        assertEquals(true, details.whiteBalanceAuto)
        assertEquals(90, details.rotationDegrees)
        assertEquals(LocalDateTime.of(2025, 12, 24, 10, 11, 12), details.capturedAt)
        assertEquals(-12.0464, details.latitude!!, 0.0001)
        assertEquals(40 to 30, details.width to details.height)
        assertEquals("image/jpeg", details.contentType)
        assertEquals(file.length(), details.size)
    }

    @Test
    fun aPhotoWithoutDataIsReadableAndSaysNothingItDoesNotKnow() {
        val details = load(picture("b.jpg", Bitmap.CompressFormat.PNG), isVideo = false)
        assertTrue(details.readable)
        assertFalse(details.hasCameraData)
        assertFalse(details.hasLocation)
        assertNull(details.capturedAt)
        assertEquals("image/png", details.contentType) // named .jpg, but it is a PNG
    }

    @Test
    fun aMissingOrDamagedFileIsNotAnError() {
        assertFalse(load(File(context.cacheDir, "missing.jpg"), isVideo = false).readable)
        assertFalse(load(File(context.cacheDir, "missing.mp4"), isVideo = true).readable)
    }

    @Test
    fun readsTheTracksOfAVideo() {
        val file = File(context.cacheDir, "c.mp4").apply { writeBytes(ByteArray(64)) }
        val uri = Uri.fromFile(file)
        val source = DataSource.toDataSource(context, uri)
        mapOf(
            MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH to "1920",
            MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT to "1080",
            MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION to "90",
            MediaMetadataRetriever.METADATA_KEY_DURATION to "10000",
            MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT to "300",
            MediaMetadataRetriever.METADATA_KEY_BITRATE to "17000000",
            MediaMetadataRetriever.METADATA_KEY_DATE to "19040101T000000.000Z",
            MediaMetadataRetriever.METADATA_KEY_LOCATION to "-12.0464-077.0428/",
        ).forEach { (key, value) -> ShadowMediaMetadataRetriever.addMetadata(source, key, value) }
        val video = MediaFormat.createVideoFormat("video/hevc", 1920, 1080).apply {
            setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_HLG)
        }
        val audio = MediaFormat.createAudioFormat("audio/mp4a-latm", 48_000, 2).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, 256_000)
        }
        ShadowMediaExtractor.addTrack(source, video, ByteArray(1))
        ShadowMediaExtractor.addTrack(source, audio, ByteArray(1))

        val details = load(file, isVideo = true)
        assertEquals("video/hevc", details.videoCodec)
        assertEquals("HDR (HLG)", details.hdr)
        assertEquals(30f, details.frameRate)
        assertEquals(17_000_000, details.bitrate)
        assertEquals(90, details.rotationDegrees)
        assertEquals(MediaDetails.AudioTrack("audio/mp4a-latm", 2, 48_000, 256_000), details.audio)
        assertEquals(-77.0428, details.longitude!!, 0.0001)
        assertNull(details.capturedAt) // 1904: the camera had no date
    }
}
