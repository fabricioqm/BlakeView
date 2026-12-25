package dev.blakeview.core.data.operations

import android.content.IntentSender
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Bridges Android's media requests (delete / favorite / write) — which must be launched
 * from the UI — with suspend code. A ViewModel calls [launch] and suspends; the UI observes
 * [pending], launches the IntentSender and reports back with [onResult].
 *
 * With "media management" access granted, Android approves these requests without showing a dialog.
 */
class MediaRequestHost {

    data class Pending(val id: Long, val sender: IntentSender)

    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending.asStateFlow()

    private val mutex = Mutex()

    /**
     * Never repeated, not even after Android kills and restores the app: the UI remembers the last id
     * it launched and would take a new request with the same id for one already on screen.
     */
    private var nextId = System.nanoTime()
    private var deferred: CompletableDeferred<Boolean>? = null

    /** Returns true if the user (or the system) approved the request. */
    suspend fun launch(sender: IntentSender): Boolean = mutex.withLock {
        val result = CompletableDeferred<Boolean>()
        deferred = result
        _pending.value = Pending(nextId++, sender)
        try {
            result.await()
        } finally {
            _pending.value = null
            deferred = null
        }
    }

    /** Launches several requests in order, stopping at the first one that is declined. */
    suspend fun launchAll(senders: List<IntentSender>): Boolean = launchCounting(senders) == senders.size

    /** Like [launchAll], but returns how many were approved: those have already been carried out. */
    suspend fun launchCounting(senders: List<IntentSender>): Int {
        senders.forEachIndexed { index, sender -> if (!launch(sender)) return index }
        return senders.size
    }

    fun onResult(id: Long, approved: Boolean) {
        if (_pending.value?.id == id) deferred?.complete(approved)
    }
}
