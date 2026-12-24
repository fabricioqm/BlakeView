package dev.blakeview.core.model

enum class NameError { EMPTY, INVALID_CHARACTERS, TOO_LONG, RESERVED }

/** Validation shared by "rename file", "new folder" and "new album". */
object FileNames {
    private const val MAX_LENGTH = 200
    private val invalidChars = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\u0000')

    fun validate(name: String): NameError? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> NameError.EMPTY
            trimmed.length > MAX_LENGTH -> NameError.TOO_LONG
            trimmed.any { it in invalidChars || it.code < 32 } -> NameError.INVALID_CHARACTERS
            trimmed == "." || trimmed == ".." || trimmed.startsWith(".trashed-") || trimmed.startsWith(".pending-") ->
                NameError.RESERVED
            else -> null
        }
    }

    /** Builds a new file name, keeping the original extension if the user typed only the base name. */
    fun withExtension(newBaseName: String, extension: String): String {
        val base = newBaseName.trim()
        if (extension.isEmpty()) return base
        return if (base.lowercase().endsWith(".${extension.lowercase()}")) base else "$base.$extension"
    }

    /** Relative path for a new folder under [base] (e.g. "Pictures"), always ending with '/'. */
    fun folderPath(base: String, folderName: String): String =
        base.trim('/') + "/" + folderName.trim().trim('/') + "/"
}
