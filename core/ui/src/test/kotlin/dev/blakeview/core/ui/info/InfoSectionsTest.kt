package dev.blakeview.core.ui.info

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.blakeview.core.model.ExternalMedia
import dev.blakeview.core.model.MediaDetails
import dev.blakeview.core.model.MediaInfo
import dev.blakeview.core.model.info
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES")
class InfoSectionsTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val photo = MediaInfo(
        uri = "content://media/1", name = "IMG_1.jpg", mimeType = "image/jpeg", isVideo = false, size = 4_203_511,
        width = 3000, height = 4000, dateMs = 1_766_500_000_000, modifiedMs = 1_766_500_000_000, addedMs = 1_766_500_000_000,
        folder = "DCIM/Camera/", volumeName = "external_primary",
    )

    private fun sections(info: MediaInfo, details: MediaDetails?) = infoSections(context, info, details).associateBy { it.title }
    private fun Map<String, InfoSection>.value(section: String, label: String) = get(section)?.rows?.toMap()?.get(label)

    @Test
    fun aPhotoShowsItsWeightOriginAndCamera() {
        val shown = sections(
            photo,
            MediaDetails(
                sourceApp = "Cámara de Google", cameraMake = "Google", cameraModel = "Pixel 9", aperture = 1.7, iso = 125,
                exposureTimeSeconds = 0.008, focalLengthMm = 6.9, focalLength35mm = 24, colorSpace = "Display P3",
                capturedAt = LocalDateTime.of(2025, 12, 24, 10, 11), latitude = -12.0464, longitude = -77.0428,
            ),
        )
        assertTrue(shown.value("Archivo", "Peso")!!.contains("(4.203.511 bytes)"), shown.value("Archivo", "Peso"))
        assertEquals("Cámara", shown.value("Archivo", "Origen"))
        assertEquals("Cámara de Google", shown.value("Archivo", "Guardado por"))
        assertEquals("JPG  ·  image/jpeg", shown.value("Archivo", "Tipo"))
        assertEquals("DCIM/Camera", shown.value("Archivo", "Carpeta"))
        assertEquals("Memoria interna", shown.value("Archivo", "Guardado en"))
        assertTrue("Captura" in shown["Fechas"]!!.rows.toMap() && "Fecha" !in shown["Fechas"]!!.rows.toMap())
        assertEquals("3000 × 4000  ·  12,0 MP", shown.value("Imagen", "Resolución"))
        assertEquals("Google Pixel 9", shown.value("Cámara", "Modelo"))
        assertEquals("ƒ/1.7", shown.value("Cámara", "Apertura"))
        assertEquals("1/125 s", shown.value("Cámara", "Exposición"))
        assertEquals("6,9 mm (equivale a 24 mm)", shown.value("Cámara", "Distancia focal"))
        assertEquals("-12.046400, -77.042800", shown["Ubicación"]!!.copyable)
    }

    @Test
    fun whatIsMissingIsExplained() {
        val shown = sections(photo.copy(name = "IMG-20251224-WA0007.jpg", folder = "Pictures/"), MediaDetails())
        assertEquals("WhatsApp", shown.value("Archivo", "Origen"))
        assertTrue(shown["Cámara"]!!.note!!.startsWith("El archivo no guarda datos de la cámara"))
        assertEquals("El archivo no guarda dónde se hizo.", shown["Ubicación"]!!.note)
        assertEquals("El archivo no lo indica", sections(photo.copy(folder = "Pictures/"), MediaDetails()).value("Archivo", "Origen"))
    }

    @Test
    fun whileReadingItShowsWhatIsAlreadyKnown() {
        val shown = sections(photo, details = null)
        assertEquals("Leyendo el archivo…", shown["Archivo"]!!.note)
        assertEquals("Cámara", shown.value("Archivo", "Origen"))
        assertEquals("3000 × 4000  ·  12,0 MP", shown.value("Imagen", "Resolución"))
        assertNull(shown["Cámara"])
    }

    @Test
    fun aVideoShowsItsCodecsAndSound() {
        val video = photo.copy(name = "VID_1.mp4", mimeType = "video/mp4", isVideo = true, durationMs = 83_000)
        val inside = MediaDetails(
            videoCodec = "video/hevc", frameRate = 29.97f, bitrate = 17_200_000, hdr = "HDR10 (PQ)",
            audio = MediaDetails.AudioTrack("audio/mp4a-latm", 2, 44_100, 256_000),
        )
        val shown = sections(video, inside)
        assertEquals("H.265 (HEVC)", shown.value("Vídeo", "Códec"))
        assertEquals("1:23", shown.value("Vídeo", "Duración"))
        assertEquals("29,97 fps", shown.value("Vídeo", "Cuadros por segundo"))
        assertEquals("17,2 Mbps", shown.value("Vídeo", "Tasa de bits"))
        assertEquals("AAC", shown.value("Sonido", "Códec"))
        assertEquals("Estéreo", shown.value("Sonido", "Canales"))
        assertEquals("44,1 kHz", shown.value("Sonido", "Frecuencia"))
        assertEquals("256 kbps", shown.value("Sonido", "Tasa de bits"))
        assertEquals("Este vídeo no tiene sonido.", sections(video, inside.copy(audio = null))["Sonido"]!!.note)
        // Nothing could be read: the sound is unknown, not missing.
        val damaged = sections(video, MediaDetails(readable = false))
        assertNull(damaged["Sonido"])
        assertEquals("No se pudo leer el interior del archivo: puede estar dañado.", damaged["Archivo"]!!.note)
    }

    @Test
    fun aFileFromAnotherAppUsesWhatIsInside() {
        val sent = ExternalMedia.Standalone("content://com.app/1", "image/jpeg", "foto.jpg", size = null).info()
        val shown = sections(
            sent,
            MediaDetails(sourceApp = "Mensajes", size = 2_000, width = 4000, height = 3000, rotationDegrees = 90, contentType = "image/webp"),
        )
        assertEquals("Mensajes", shown.value("Archivo", "Origen"))
        assertTrue(shown.value("Archivo", "Peso")!!.contains("bytes"))
        assertEquals("image/webp", shown.value("Archivo", "Contenido real"))
        assertEquals("3000 × 4000  ·  12,0 MP", shown.value("Imagen", "Resolución"))
        assertNull(shown.value("Archivo", "Carpeta"))
        assertNull(shown["Fechas"])
        val whatsApp = sections(sent.copy(name = "IMG-20251224-WA0007.jpg"), MediaDetails(sourceApp = "Archivos"))
        assertEquals("WhatsApp", whatsApp.value("Archivo", "Origen"))
        assertEquals("Archivos", whatsApp.value("Archivo", "Abierto desde"))
    }
}
