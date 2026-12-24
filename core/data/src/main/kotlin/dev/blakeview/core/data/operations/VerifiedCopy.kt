package dev.blakeview.core.data.operations

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** Android would hide where the photo was taken, so a copy would lose that information. */
class LocationHiddenException : IOException("Falta el permiso para leer la ubicación de las fotos")

/** Copies a file and makes sure the copy is identical, because the original may then be deleted. */
internal class VerifiedCopy(private val resolver: ContentResolver) {

    /**
     * Copies [source] into [target], reads the copy again and compares both. Throws if the original
     * could not be read to the end, the phone could not store it all, or the copy differs.
     *
     * With [exact], also throws [LocationHiddenException] when Android would not hand over the
     * file as it is (without the media location permission it blanks the GPS data).
     */
    fun copy(source: Uri, target: Uri, exact: Boolean) {
        val original = open(source, exact).use { descriptor ->
            val expected = descriptor.statSize
            val read = ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                val output = resolver.openFileDescriptor(target, "w") ?: throw IOException("No se pudo escribir el destino")
                ParcelFileDescriptor.AutoCloseOutputStream(output).use { out ->
                    // sync: a card that is full or failing reports it here, not after the delete.
                    input.fingerprint(out).also { out.fd.sync() }
                }
            }
            if (expected >= 0 && read.size != expected) throw IOException("El original no se pudo leer completo")
            read
        }
        val copy = (resolver.openFileDescriptor(target, "r") ?: throw IOException("No se pudo comprobar la copia"))
            .let { ParcelFileDescriptor.AutoCloseInputStream(it) }
            .use { it.fingerprint() }
        if (copy != original) throw IOException("La copia no es idéntica al original")
    }

    private fun open(source: Uri, exact: Boolean): ParcelFileDescriptor {
        val untouched = try {
            resolver.openFileDescriptor(MediaStore.setRequireOriginal(source), "r")
        } catch (_: UnsupportedOperationException) {
            null // What Android answers without the permission, if there is something to hide.
        } catch (_: SecurityException) {
            null
        }
        if (untouched != null) return untouched
        if (exact) throw LocationHiddenException()
        return resolver.openFileDescriptor(source, "r") ?: throw IOException("No se pudo leer el original")
    }

    private data class Fingerprint(val size: Long, val sha256: String)

    /** Reads everything, passing it on to [output] if given. */
    private fun InputStream.fingerprint(output: OutputStream? = null): Fingerprint {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER)
        var size = 0L
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
            output?.write(buffer, 0, count)
            size += count
        }
        return Fingerprint(size, digest.digest().joinToString("") { "%02x".format(it) })
    }

    private companion object {
        const val BUFFER = 256 * 1024
    }
}
