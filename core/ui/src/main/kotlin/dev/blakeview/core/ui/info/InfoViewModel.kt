package dev.blakeview.core.ui.info

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.details.MediaDetailsLoader
import dev.blakeview.core.model.MediaDetails
import dev.blakeview.core.model.MediaInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Reads the inside of the file whose information is on screen. */
@HiltViewModel
class InfoViewModel @Inject constructor(private val loader: MediaDetailsLoader) : ViewModel() {
    private val _details = MutableStateFlow<Pair<String, MediaDetails>?>(null)

    /** Details and the URI they belong to; null until the first ones are read. */
    val details: StateFlow<Pair<String, MediaDetails>?> = _details.asStateFlow()
    private var loading: Job? = null

    fun load(info: MediaInfo) {
        loading?.cancel()
        loading = viewModelScope.launch { _details.value = info.uri to loader.load(info.uri, info.isVideo) }
    }
}
