package dev.blakeview

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.blakeview.core.data.external.ExternalMediaResolver
import dev.blakeview.core.model.ExternalMedia
import dev.blakeview.core.model.MediaItem
import dev.blakeview.core.model.MediaSource
import dev.blakeview.feature.viewer.ExternalMediaScreen
import dev.blakeview.feature.viewer.ViewerRoute
import dev.blakeview.feature.viewer.viewerScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import androidx.compose.ui.graphics.Color as ComposeColor

/**
 * Lets Android offer BlakeView to open photos and videos from other apps ("Open with",
 * the camera's preview, file managers, WhatsApp…), so it can be the default gallery even with
 * Google Photos disabled.
 *
 * Library files open in the full viewer, inside their folder (swipe, delete, favorite…).
 * Other files are shown on their own.
 */
@AndroidEntryPoint
class ExternalViewerActivity : ComponentActivity() {

    private val viewModel: ExternalViewerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
        viewModel.open(intent?.data, intent?.type)

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            when (val media = state) {
                null -> Box(Modifier.fillMaxSize().background(ComposeColor.Black))
                is ExternalMedia.InLibrary -> LibraryViewer(media.item, onBack = ::finish)
                is ExternalMedia.Standalone -> ExternalMediaScreen(media, onBack = ::finish)
                ExternalMedia.Unsupported -> LaunchedEffect(Unit) {
                    Toast.makeText(this@ExternalViewerActivity, R.string.external_unsupported, Toast.LENGTH_LONG).show()
                    finish()
                }
            }
        }
    }
}

/** The app's own viewer, paging through the folder of [item]. */
@Composable
private fun LibraryViewer(item: MediaItem, onBack: () -> Unit) {
    val navController = rememberNavController()
    val start = remember(item.id) { ViewerRoute(MediaSource.Folder(item.bucketId).encode(), item.id) }
    NavHost(navController = navController, startDestination = start) {
        viewerScreen(navController, onBack = onBack)
    }
}

@HiltViewModel
class ExternalViewerViewModel @Inject constructor(
    private val resolver: ExternalMediaResolver,
) : ViewModel() {

    /** null while the file is being identified (usually a few milliseconds). */
    private val _state = MutableStateFlow<ExternalMedia?>(null)
    val state: StateFlow<ExternalMedia?> = _state.asStateFlow()

    private var started = false

    /** Identifies the file once; when the activity is recreated the first result is kept. */
    fun open(uri: Uri?, type: String?) {
        if (started) return
        started = true
        if (uri == null) {
            _state.value = ExternalMedia.Unsupported
            return
        }
        viewModelScope.launch {
            _state.value = try {
                resolver.resolve(uri, type)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ExternalMedia.Unsupported
            }
        }
    }
}
