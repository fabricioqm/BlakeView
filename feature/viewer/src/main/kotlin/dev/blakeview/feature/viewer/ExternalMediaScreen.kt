package dev.blakeview.feature.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.blakeview.core.designsystem.theme.BlakeViewTheme
import dev.blakeview.core.model.ExternalMedia
import dev.blakeview.core.model.info
import dev.blakeview.core.ui.actions.openUriWith
import dev.blakeview.core.ui.actions.shareUri
import dev.blakeview.core.ui.format.rememberSizeFormatter
import dev.blakeview.core.ui.info.MediaInfoSheet
import dev.blakeview.core.ui.R as UiR

/**
 * A single photo or video sent by another app that is not part of the library (WhatsApp,
 * Downloads, a file manager…). Same zoom and player as the viewer, without file actions:
 * the file belongs to the other app.
 */
@Composable
fun ExternalMediaScreen(media: ExternalMedia.Standalone, onBack: () -> Unit) {
    // Like the viewer: always dark, photos look best on black.
    BlakeViewTheme(darkTheme = true, dynamicColor = false, pureBlack = true) {
        val context = LocalContext.current
        val uri = remember(media.uri) { media.uri.toUri() }
        var chromeVisible by rememberSaveable { mutableStateOf(true) }
        var showInfo by rememberSaveable { mutableStateOf(false) }
        val openWith = { openUriWith(context, uri, media.mimeType) }
        ImmersiveMode(chromeVisible)

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (media.isVideo) {
                val player = rememberViewerPlayer()
                LaunchedEffect(media.uri) { player.play(media.uri) }
                VideoPage(
                    thumb = null,
                    player = player,
                    isCurrent = true,
                    controlsVisible = chromeVisible,
                    onTap = { chromeVisible = !chromeVisible },
                    onOpenWith = openWith,
                    controlsBottomPadding = 24.dp,
                )
            } else {
                ZoomableImage(
                    uri = media.uri,
                    thumb = null,
                    contentDescription = media.displayName,
                    onTap = { chromeVisible = !chromeVisible },
                    onZoomChanged = {},
                    onOpenWith = openWith,
                )
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                ExternalTopBar(
                    media = media,
                    onBack = onBack,
                    onInfo = { showInfo = true },
                    onShare = { shareUri(context, uri, media.mimeType) },
                    onOpenWith = openWith,
                )
            }
        }
        if (showInfo) MediaInfoSheet(remember(media) { media.info() }, onDismiss = { showInfo = false })
    }
}

@Composable
private fun ExternalTopBar(
    media: ExternalMedia.Standalone,
    onBack: () -> Unit,
    onInfo: () -> Unit,
    onShare: () -> Unit,
    onOpenWith: () -> Unit,
) {
    val formatSize = rememberSizeFormatter()
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.viewer_back), onBack)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                media.displayName.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            media.size?.let { size ->
                Text(
                    formatSize(size),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                )
            }
        }
        GlassButton(Icons.Outlined.Info, stringResource(UiR.string.action_info), onInfo)
        Spacer(Modifier.width(8.dp))
        GlassButton(Icons.Outlined.Share, stringResource(UiR.string.action_share), onShare)
        Spacer(Modifier.width(8.dp))
        GlassButton(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(UiR.string.action_open_with), onOpenWith)
    }
}
