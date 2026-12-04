package dev.blakeview.core.model

/**
 * Describes a list of media (what a grid shows and what the viewer pages through).
 * It is encoded as a plain string so it can travel inside navigation routes.
 */
sealed interface MediaSource {
    data class Timeline(val filter: MediaFilter = MediaFilter.ALL) : MediaSource
    data class Folder(val bucketId: Long) : MediaSource
    data class Album(val albumId: Long) : MediaSource
    data object Favorites : MediaSource
    data class Category(val filter: MediaFilter) : MediaSource
    data class Search(val query: String, val filter: MediaFilter = MediaFilter.ALL) : MediaSource
    data object LargestFirst : MediaSource
    data object Trash : MediaSource
    data class Duplicates(val hash: String) : MediaSource
    data class Single(val mediaId: Long) : MediaSource

    fun encode(): String = when (this) {
        is Timeline -> "timeline:${filter.name}"
        is Folder -> "folder:$bucketId"
        is Album -> "album:$albumId"
        Favorites -> "favorites"
        is Category -> "category:${filter.name}"
        is Search -> "search:${filter.name}:$query"
        LargestFirst -> "largest"
        Trash -> "trash"
        is Duplicates -> "dup:$hash"
        is Single -> "single:$mediaId"
    }

    companion object {
        fun decode(value: String): MediaSource {
            val kind = value.substringBefore(':')
            val rest = value.substringAfter(':', "")
            return when (kind) {
                "timeline" -> Timeline(filterOf(rest))
                "folder" -> Folder(rest.toLong())
                "album" -> Album(rest.toLong())
                "favorites" -> Favorites
                "category" -> Category(filterOf(rest))
                "search" -> Search(query = rest.substringAfter(':'), filter = filterOf(rest.substringBefore(':')))
                "largest" -> LargestFirst
                "trash" -> Trash
                "dup" -> Duplicates(rest)
                "single" -> Single(rest.toLong())
                else -> Timeline()
            }
        }

        private fun filterOf(name: String) =
            MediaFilter.entries.firstOrNull { it.name == name } ?: MediaFilter.ALL
    }
}
