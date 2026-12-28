package dev.blakeview.core.model

/** Usual names of the formats that Android identifies by MIME type. */
object CodecNames {
    private val names = mapOf(
        "video/avc" to "H.264 (AVC)",
        "video/hevc" to "H.265 (HEVC)",
        "video/av01" to "AV1",
        "video/x-vnd.on2.vp9" to "VP9",
        "video/x-vnd.on2.vp8" to "VP8",
        "video/mp4v-es" to "MPEG-4 Visual",
        "video/mpeg2" to "MPEG-2",
        "video/3gpp" to "H.263",
        "video/dolby-vision" to "Dolby Vision",
        "audio/mp4a-latm" to "AAC",
        "audio/mpeg" to "MP3",
        "audio/opus" to "Opus",
        "audio/vorbis" to "Vorbis",
        "audio/flac" to "FLAC",
        "audio/alac" to "ALAC",
        "audio/ac3" to "Dolby Digital (AC-3)",
        "audio/eac3" to "Dolby Digital Plus (E-AC-3)",
        "audio/eac3-joc" to "Dolby Atmos (E-AC-3)",
        "audio/vnd.dts" to "DTS",
        "audio/3gpp" to "AMR",
        "audio/amr-wb" to "AMR-WB",
        "audio/raw" to "PCM",
    )

    fun of(mimeType: String): String =
        names[mimeType.lowercase()] ?: mimeType.substringAfter('/').removePrefix("x-").uppercase()
}
