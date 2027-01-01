package dev.blakeview.feature.viewer.editor.photo

import android.content.ContentUris
import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.repository.MediaRepository
import dev.blakeview.core.data.sync.MediaIndexer
import dev.blakeview.core.model.MediaItem
import dev.blakeview.feature.viewer.editor.EditorCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject

internal sealed interface PhotoLoad {
    data object Loading : PhotoLoad
    data object Unavailable : PhotoLoad
    data class Ready(val photo: OpenPhoto) : PhotoLoad
}

internal sealed interface PhotoSave {
    data object Idle : PhotoSave
    data object Running : PhotoSave

    /** [copy] is the saved photo as the gallery knows it (null if it is not indexed yet). */
    data class Done(val saved: SavedPhoto, val copy: MediaItem?) : PhotoSave

    /** [storage]: the file could not be read or written, often for lack of free space. */
    data class Failed(val storage: Boolean) : PhotoSave
}

@HiltViewModel
class PhotoEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val mediaRepository: MediaRepository,
    private val indexer: MediaIndexer,
) : ViewModel() {

    private val mediaId = savedStateHandle.toRoute<PhotoEditorRoute>().mediaId
    private var item: MediaItem? = null

    private val _load = MutableStateFlow<PhotoLoad>(PhotoLoad.Loading)
    internal val load: StateFlow<PhotoLoad> = _load.asStateFlow()

    private val _edit = MutableStateFlow(PhotoEdit())
    val edit: StateFlow<PhotoEdit> = _edit.asStateFlow()

    private val _save = MutableStateFlow<PhotoSave>(PhotoSave.Idle)
    internal val save: StateFlow<PhotoSave> = _save.asStateFlow()

    init {
        viewModelScope.launch {
            _load.value = withContext(Dispatchers.IO) {
                // Leftovers of a copy interrupted by a crash or a forced stop.
                EditorCache.clear(context)
                item = mediaRepository.getByIds(listOf(mediaId)).firstOrNull()?.takeIf { !it.isVideo }
                try {
                    item?.let { PhotoLoad.Ready(PhotoRenderer.open(context, it.uri.toUri(), PREVIEW_PIXELS, PREVIEW_SIDE)) }
                } catch (e: Exception) {
                    Log.w(TAG, "The photo cannot be opened", e)
                    null
                } catch (e: OutOfMemoryError) {
                    Log.w(TAG, "The photo does not fit in memory", e)
                    null
                } ?: PhotoLoad.Unavailable
            }
        }
    }

    fun update(transform: (PhotoEdit) -> PhotoEdit) = _edit.update(transform)

    fun saveCopy() {
        val original = item ?: return
        if (_save.value is PhotoSave.Running) return
        val edit = _edit.value
        _save.value = PhotoSave.Running
        viewModelScope.launch {
            _save.value = try {
                val saved = withContext(Dispatchers.IO) { PhotoSaver.save(context, original, edit) }
                // Show the new copy in the gallery right away (it would appear anyway shortly after).
                withTimeoutOrNull(SYNC_WAIT_MS) { indexer.syncAndWait() }
                val copy = runCatching { ContentUris.parseId(saved.media.uri) }.getOrNull()
                    ?.let { id -> mediaRepository.getByIds(listOf(id)).firstOrNull() }
                PhotoSave.Done(saved, copy)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "The copy could not be saved", e)
                PhotoSave.Failed(storage = e is IOException)
            }
        }
    }

    fun dismissSaveResult() {
        if (_save.value !is PhotoSave.Running) _save.value = PhotoSave.Idle
    }

    private companion object {
        const val TAG = "PhotoEditor"
        const val SYNC_WAIT_MS = 3_000L

        /** Enough to look closely; the copy is always made from the whole file. */
        const val PREVIEW_PIXELS = 12_000_000L
        const val PREVIEW_SIDE = 4096
    }
}
