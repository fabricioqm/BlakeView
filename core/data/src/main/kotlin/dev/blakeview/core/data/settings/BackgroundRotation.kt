package dev.blakeview.core.data.settings

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.blakeview.core.data.di.ApplicationScope
import dev.blakeview.core.model.GalleryBackground
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Changes the random background of the gallery when it is time. Nothing is scheduled in the background. */
@Singleton
class BackgroundRotation @Inject constructor(
    private val settings: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private var started = false

    /** What goes behind the gallery. The time only runs out, and the picture changes, while this is collected. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val background: Flow<GalleryBackground> = flow {
        settings.refreshBackground()
        emitAll(settings.background)
    }.transformLatest { current ->
        emit(current)
        while (true) {
            val left = current.timeLeft(System.currentTimeMillis()) ?: break
            delay((left + MARGIN_MS).coerceIn(MIN_WAIT_MS, MAX_WAIT_MS))
            settings.refreshBackground()
        }
    }

    /** Each time the app goes out of sight, leaves the picture of the next opening ready if it is to change then. */
    fun start(lifecycle: Lifecycle = ProcessLifecycleOwner.get().lifecycle) {
        if (started) return
        started = true
        scope.launch(Dispatchers.Main) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    awaitCancellation()
                } finally {
                    scope.launch { settings.refreshBackground(leaving = true) }
                }
            }
        }
    }

    private companion object {
        const val MARGIN_MS = 20L
        const val MIN_WAIT_MS = 1_000L

        /** Long waits are cut so that a change of the phone's clock is noticed. */
        const val MAX_WAIT_MS = 60_000L
    }
}
