package dev.blakeview.core.database

import androidx.sqlite.db.SimpleSQLiteQuery
import dev.blakeview.core.database.entity.MediaEntity
import dev.blakeview.core.model.MediaCategory
import dev.blakeview.core.model.MediaFilter
import dev.blakeview.core.model.MediaSource
import dev.blakeview.core.model.SortField
import dev.blakeview.core.model.SortOrder

/** Builds the SQL that lists the media of a [MediaSource] in a given [SortOrder]. */
object MediaQueries {

    fun forSource(source: MediaSource, sort: SortOrder): SimpleSQLiteQuery {
        val args = ArrayList<Any>()
        val from: String
        val where = ArrayList<String>()
        var order = orderBy(sort)

        when (source) {
            is MediaSource.Timeline -> {
                from = "media"
                where += "media.isTrashed = 0"
                filterSql(source.filter)?.let { where += it }
            }
            is MediaSource.Category -> {
                from = "media"
                where += "media.isTrashed = 0"
                filterSql(source.filter)?.let { where += it }
            }
            is MediaSource.Folder -> {
                from = "media"
                where += "media.isTrashed = 0"
                where += "media.bucketId = ?"
                args += source.bucketId
            }
            is MediaSource.Album -> {
                from = "media INNER JOIN album_items ON album_items.mediaId = media.id"
                where += "media.isTrashed = 0"
                where += "album_items.albumId = ?"
                args += source.albumId
            }
            MediaSource.Favorites -> {
                from = "media"
                where += "media.isTrashed = 0"
                where += "media.isFavorite = 1"
            }
            is MediaSource.Search -> {
                from = "media"
                where += "media.isTrashed = 0"
                filterSql(source.filter)?.let { where += it }
                val terms = source.query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                for (term in terms) {
                    // Every word must appear in the name, the folder name or the folder path.
                    where += "(media.displayName LIKE ? ESCAPE '\\' OR media.bucketName LIKE ? ESCAPE '\\' " +
                        "OR media.relativePath LIKE ? ESCAPE '\\')"
                    val pattern = "%" + escapeLike(term) + "%"
                    repeat(3) { args += pattern }
                }
            }
            MediaSource.LargestFirst -> {
                from = "media"
                where += "media.isTrashed = 0"
                order = orderBy(SortOrder.LargestFirst)
            }
            MediaSource.Trash -> {
                from = "media"
                where += "media.isTrashed = 1"
                order = "media.dateExpires DESC, media.id DESC"
            }
            is MediaSource.Duplicates -> {
                from = "media INNER JOIN file_hashes ON file_hashes.mediaId = media.id"
                where += "media.isTrashed = 0"
                where += "file_hashes.fullHash = ?"
                // Ignore hashes computed before the file was last modified.
                where += "file_hashes.size = media.size AND file_hashes.dateModified = media.dateModified"
                args += source.hash
                order = "media.dateTaken ASC, media.id ASC"
            }
            is MediaSource.Single -> {
                from = "media"
                where += "media.id = ?"
                args += source.mediaId
            }
        }
        val sql = "SELECT media.* FROM $from WHERE ${where.joinToString(" AND ")} ORDER BY $order"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    fun filterSql(filter: MediaFilter): String? = when (filter) {
        MediaFilter.ALL -> null
        MediaFilter.PHOTOS -> "media.mediaType = ${MediaEntity.TYPE_IMAGE}"
        MediaFilter.VIDEOS -> "media.mediaType = ${MediaEntity.TYPE_VIDEO}"
        MediaFilter.CAMERA -> "media.category = ${MediaCategory.CAMERA.ordinal}"
        MediaFilter.SCREENSHOTS ->
            "media.category IN (${MediaCategory.SCREENSHOT.ordinal}, ${MediaCategory.SCREEN_RECORDING.ordinal})"
        MediaFilter.DOWNLOADS -> "media.category = ${MediaCategory.DOWNLOAD.ordinal}"
        MediaFilter.MESSAGING -> "media.category = ${MediaCategory.MESSAGING.ordinal}"
        MediaFilter.GIFS -> "media.mimeType = 'image/gif'"
    }

    fun orderBy(sort: SortOrder): String {
        val dir = if (sort.descending) "DESC" else "ASC"
        return when (sort.field) {
            SortField.DATE -> "media.dateTaken $dir, media.id $dir"
            SortField.NAME -> "media.displayName COLLATE NOCASE $dir, media.id $dir"
            SortField.SIZE -> "media.size $dir, media.id $dir"
            SortField.TYPE -> "media.mediaType $dir, media.mimeType $dir, media.dateTaken DESC, media.id DESC"
        }
    }

    fun escapeLike(term: String): String =
        term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
}
