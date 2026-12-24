package dev.blakeview.core.data.sync

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.di.ApplicationScope
import dev.blakeview.core.data.mediastore.MediaStoreSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Triggers index syncs: every time the app comes to the foreground and, while it is visible,
 * whenever MediaStore reports a change (new photo, file deleted by another app…).
 * Nothing runs while the app is in the background.
 */
@Singleton
class MediaSyncController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val source: MediaStoreSource,
    private val indexer: MediaIndexer,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private var started = false

    @OptIn(FlowPreview::class)
    fun start() {
        if (started) return
        started = true
        scope.launch(Dispatchers.Main) {
            ProcessLifecycleOwner.get().lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                indexer.requestSync()
                mediaStoreChanges().debounce(CHANGE_DEBOUNCE_MS).collect { indexer.requestSync() }
            }
        }
    }

    private fun mediaStoreChanges() = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(source.filesUri, true, observer)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }

    private companion object {
        const val CHANGE_DEBOUNCE_MS = 700L
    }
}
