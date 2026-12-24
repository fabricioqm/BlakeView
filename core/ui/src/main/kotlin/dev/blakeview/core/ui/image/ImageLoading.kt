package dev.blakeview.core.ui.image

import android.content.ContentResolver
import android.util.Size
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.asImage
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.gif.AnimatedImageDecoder
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.size.pxOrElse
import dev.blakeview.core.model.MediaThumb
import androidx.compose.material3.MaterialTheme

/**
 * Loads thumbnails through MediaStore's own thumbnail cache (ContentResolver.loadThumbnail):
 * the app does not generate or store any thumbnail file of its own.
 */
class MediaThumbFetcher(
    private val thumb: MediaThumb,
    private val options: Options,
    private val resolver: ContentResolver,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val width = options.size.width.pxOrElse { DEFAULT_SIZE }
        val height = options.size.height.pxOrElse { DEFAULT_SIZE }
        val bitmap = resolver.loadThumbnail(thumb.uri.toUri(), Size(width, height), null)
        return ImageFetchResult(image = bitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory(private val resolver: ContentResolver) : Fetcher.Factory<MediaThumb> {
        override fun create(data: MediaThumb, options: Options, imageLoader: ImageLoader): Fetcher =
            MediaThumbFetcher(data, options, resolver)
    }

    companion object {
        const val DEFAULT_SIZE = 256
    }
}

/** Memory-cache key: changes when the file changes, so edited photos refresh their thumbnail. */
class MediaThumbKeyer : Keyer<MediaThumb> {
    override fun key(data: MediaThumb, options: Options): String = "thumb:${data.id}:${data.version}"
}

object BlakeViewImageLoader {
    /**
     * In-memory cache only (20 % of the app's memory budget). No disk cache: MediaStore already
     * caches thumbnails, and full images are read straight from the original file.
     */
    fun create(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(MediaThumbKeyer())
            add(MediaThumbFetcher.Factory(context.contentResolver))
            add(AnimatedImageDecoder.Factory())
        }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.20).build() }
        .diskCache(null)
        .build()
}

/** Thumbnail size buckets so changing the column count does not reload everything. */
fun thumbnailSizeFor(columns: Int): Int = when {
    columns <= 2 -> 512
    columns == 3 -> 384
    else -> 256
}

@Composable
fun MediaThumbnail(
    thumb: MediaThumb,
    modifier: Modifier = Modifier,
    sizePx: Int = MediaThumbFetcher.DEFAULT_SIZE,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null,
    placeholder: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val context = LocalContext.current
    val request = remember(thumb, sizePx) {
        ImageRequest.Builder(context)
            .data(thumb)
            .size(sizePx, sizePx)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier.background(placeholder),
    )
}
