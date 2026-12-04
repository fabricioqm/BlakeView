package dev.blakeview.core.data.duplicates

import android.content.ContentResolver
import android.net.Uri
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Content hashing for duplicate detection.
 * - [partialHash]: size + first and last 64 KiB. Very cheap, filters out almost all non-duplicates.
 * - [fullHash]: SHA-256 of the whole file, computed only for partial-hash collisions.
 */
class FileHasher(private val resolver: ContentResolver) {

    fun partialHash(uri: Uri, size: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(size.toString().toByteArray())
        resolver.openFileDescriptor(uri, "r")!!.use { pfd ->
            FileInputStream(pfd.fileDescriptor).channel.use { channel ->
                val buffer = ByteBuffer.allocate(PARTIAL_BLOCK)
                readAt(channel, 0, buffer)
                digest.update(buffer.array(), 0, buffer.position())
                if (size > PARTIAL_BLOCK * 2L) {
                    buffer.clear()
                    readAt(channel, size - PARTIAL_BLOCK, buffer)
                    digest.update(buffer.array(), 0, buffer.position())
                }
            }
        }
        return digest.digest().toHex()
    }

    fun fullHash(uri: Uri, isCancelled: () -> Boolean = { false }): String? {
        val digest = MessageDigest.getInstance("SHA-256")
        resolver.openInputStream(uri)!!.use { input ->
            val buffer = ByteArray(FULL_BUFFER)
            while (true) {
                if (isCancelled()) return null
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    private fun readAt(channel: java.nio.channels.FileChannel, position: Long, buffer: ByteBuffer) {
        var pos = position
        while (buffer.hasRemaining()) {
            val read = channel.read(buffer, pos)
            if (read <= 0) break
            pos += read
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    companion object {
        const val PARTIAL_BLOCK = 64 * 1024
        private const val FULL_BUFFER = 128 * 1024
    }
}
