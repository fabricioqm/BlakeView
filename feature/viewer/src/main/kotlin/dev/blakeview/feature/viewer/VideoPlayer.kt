package dev.blakeview.feature.viewer

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ErrorOutline
import dev.blakeview.core.designsystem.component.PrimaryButton
import dev.blakeview.core.designsystem.component.accentSliderColors
import dev.blakeview.core.model.MediaThumb
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPresentationState
import dev.blakeview.core.ui.format.Formats
import dev.blakeview.core.ui.image.MediaThumbnail
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

const val MIN_SPEED = 0.25f
const val MAX_SPEED = 2.5f
private val SPEED_PRESETS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f)

/**
 * A video page. Only the current page is attached to the (single) [player]; the others show their
 * thumbnail. [thumb] is null for files opened from other apps, which have no MediaStore thumbnail.
 * [controlsBottomPadding] keeps the controls above whatever the screen draws at the bottom.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoPage(
    thumb: MediaThumb?,
    player: ViewerPlayer,
    isCurrent: Boolean,
    controlsVisible: Boolean,
    onTap: () -> Unit,
    onOpenWith: () -> Unit,
    controlsBottomPadding: Dp = 150.dp,
) {
    Box(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        if (isCurrent) {
            val issue = player.issue
            val presentation = rememberPresentationState(player.exo)
            PlayerSurface(
                player = player.exo,
                // TextureView follows the swipe-to-close transform (scale/translation) correctly.
                surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                modifier = Modifier.resizeWithContentScale(ContentScale.Fit, presentation.videoSizeDp),
            )
            if (presentation.coverSurface || issue is PlaybackIssue.Unplayable) {
                VideoCover(thumb)
            }
            if (issue is PlaybackIssue.Unplayable) {
                MediaErrorPanel(
                    title = stringResource(R.string.video_error_title),
                    message = stringResource(issue.reason.messageRes()),
                    code = issue.code,
                    onOpenWith = onOpenWith,
                )
            } else {
                AnimatedVisibility(controlsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                    VideoControls(
                        player = player.exo,
                        notice = if (issue == PlaybackIssue.NoAudio) stringResource(R.string.video_no_audio) else null,
                        bottomPadding = controlsBottomPadding,
                    )
                }
            }
        } else {
            VideoCover(thumb)
            Box(
                Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
            }
        }
    }
}

@Composable
private fun VideoCover(thumb: MediaThumb?) {
    if (thumb != null) {
        MediaThumbnail(thumb, Modifier.fillMaxSize(), sizePx = 512, contentScale = ContentScale.Fit, placeholder = Color.Black)
    } else {
        Box(Modifier.fillMaxSize().background(Color.Black))
    }
}

private fun PlaybackIssue.Reason.messageRes(): Int = when (this) {
    PlaybackIssue.Reason.UNSUPPORTED_FORMAT -> R.string.video_error_format
    PlaybackIssue.Reason.DAMAGED_FILE -> R.string.video_error_damaged
    PlaybackIssue.Reason.UNREADABLE_FILE -> R.string.video_error_unreadable
    PlaybackIssue.Reason.OTHER -> R.string.video_error_other
}

/**
 * Explains why a photo or video cannot be shown and offers to open it in another app (VLC,
 * a file manager…), which may support formats that this phone cannot decode.
 */
@Composable
internal fun MediaErrorPanel(title: String, message: String, code: String?, onOpenWith: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        contentColor = Color.White,
        modifier = Modifier.padding(horizontal = 28.dp).widthIn(max = 420.dp),
    ) {
        Column(
            Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
            )
            if (code != null) {
                Text(code, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.45f))
            }
            PrimaryButton(onClick = onOpenWith, icon = Icons.AutoMirrored.Outlined.OpenInNew) {
                Text(stringResource(R.string.media_open_in_other_app))
            }
        }
    }
}

/**
 * Smooth playback position: read from the player on every display frame (60–120 Hz) instead of
 * a fixed timer, so the progress bar moves continuously instead of jumping.
 */
private class PlaybackClock {
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var bufferedMs by mutableLongStateOf(0L)
}

@Composable
private fun rememberPlaybackClock(player: Player): PlaybackClock {
    val clock = remember(player) { PlaybackClock() }
    LaunchedEffect(player) {
        while (isActive) {
            withFrameMillis { }
            clock.positionMs = player.currentPosition.coerceAtLeast(0)
            clock.durationMs = player.duration.takeIf { it > 0 } ?: 0L
            clock.bufferedMs = player.bufferedPosition.coerceAtLeast(0)
        }
    }
    return clock
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoControls(player: ExoPlayer, notice: String?, bottomPadding: Dp) {
    val playPause = rememberPlayPauseButtonState(player)
    val clock = rememberPlaybackClock(player)
    val accent = MaterialTheme.colorScheme.primary

    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    var wasPlayingBeforeScrub by remember { mutableStateOf(false) }
    var lastScrubSeekMs by remember { mutableLongStateOf(-1L) }
    var muted by remember { mutableStateOf(player.volume == 0f) }
    var speed by remember { mutableFloatStateOf(player.playbackParameters.speed) }
    var showSpeed by remember { mutableStateOf(false) }

    val duration = clock.durationMs
    val shownPosition = scrubFraction?.let { (it * duration).toLong() } ?: clock.positionMs

    fun seekBy(deltaMs: Long) {
        player.setSeekParameters(SeekParameters.EXACT)
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0, duration.coerceAtLeast(0)))
    }

    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            RoundControl(onClick = { seekBy(-10_000) }, size = 52) {
                Icon(Icons.Outlined.Replay10, stringResource(R.string.video_back_10), tint = Color.White)
            }
            RoundControl(
                onClick = playPause::onClick,
                size = 76,
                enabled = playPause.isEnabled,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
            ) {
                Icon(
                    if (playPause.showPlay) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = stringResource(if (playPause.showPlay) R.string.video_play else R.string.video_pause),
                    tint = Color.White,
                    modifier = Modifier.size(42.dp),
                )
            }
            RoundControl(onClick = { seekBy(10_000) }, size = 52) {
                Icon(Icons.Outlined.Forward10, stringResource(R.string.video_forward_10), tint = Color.White)
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = bottomPadding),
        ) {
            if (notice != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    contentColor = Color.White,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(notice, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Scrubber(
                fraction = scrubFraction ?: if (duration > 0) clock.positionMs.toFloat() / duration else 0f,
                buffered = if (duration > 0) clock.bufferedMs.toFloat() / duration else 0f,
                accent = accent,
                description = stringResource(R.string.video_progress),
                onScrubStart = {
                    wasPlayingBeforeScrub = player.isPlaying
                    player.pause()
                    // Nearest key frame: instant previews while dragging.
                    player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                },
                onScrub = { f ->
                    scrubFraction = f
                    val target = (f * duration).toLong()
                    if (abs(target - lastScrubSeekMs) > 150) {
                        lastScrubSeekMs = target
                        player.seekTo(target)
                    }
                },
                onScrubEnd = {
                    scrubFraction?.let { f ->
                        player.setSeekParameters(SeekParameters.EXACT)
                        player.seekTo((f * duration).toLong())
                    }
                    scrubFraction = null
                    lastScrubSeekMs = -1
                    if (wasPlayingBeforeScrub) player.play()
                },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Formats.duration(shownPosition) + "  /  " + Formats.duration(duration),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = { showSpeed = true },
                    shape = MaterialTheme.shapes.small,
                    color = if (speed != 1f) MaterialTheme.colorScheme.primaryContainer else Color(0x33FFFFFF),
                    contentColor = Color.White,
                ) {
                    Text(
                        speedLabel(speed),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = {
                    muted = !muted
                    player.volume = if (muted) 0f else 1f
                }) {
                    Icon(
                        if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(if (muted) R.string.video_unmute else R.string.video_mute),
                        tint = Color.White,
                    )
                }
            }
        }
    }

    if (showSpeed) {
        ModalBottomSheet(onDismissRequest = { showSpeed = false }) {
            SpeedPanel(
                speed = speed,
                onSpeedChange = {
                    speed = it
                    player.setPlaybackSpeed(it)
                },
            )
        }
    }
}

@Composable
private fun RoundControl(
    onClick: () -> Unit,
    size: Int,
    enabled: Boolean = true,
    color: Color = Color(0x80110F24),
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size.dp).background(color, CircleShape),
    ) { content() }
}

/**
 * Thin progress bar with a large touch area. Tap or drag anywhere to scrub; the thumb grows
 * while dragging. Reports fractions 0..1.
 */
@Composable
private fun Scrubber(
    fraction: Float,
    buffered: Float,
    accent: Color,
    description: String,
    onScrubStart: () -> Unit,
    onScrub: (Float) -> Unit,
    onScrubEnd: () -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    val thumbRadius by animateFloatAsState(if (dragging) 9f else 6f, label = "thumb")
    val trackHeight by animateFloatAsState(if (dragging) 6f else 4f, label = "track")
    val currentOnScrub by rememberUpdatedState(onScrub)
    val currentOnStart by rememberUpdatedState(onScrubStart)
    val currentOnEnd by rememberUpdatedState(onScrubEnd)

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
                setProgress { value ->
                    currentOnStart(); currentOnScrub(value.coerceIn(0f, 1f)); currentOnEnd(); true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    dragging = true
                    currentOnStart()
                    currentOnScrub((down.position.x / size.width).coerceIn(0f, 1f))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        currentOnScrub((change.position.x / size.width).coerceIn(0f, 1f))
                    }
                    dragging = false
                    currentOnEnd()
                }
            },
    ) {
        val density = this.density
        val h = trackHeight * density
        val cy = size.height / 2
        val radius = CornerRadius(h / 2, h / 2)
        val f = fraction.coerceIn(0f, 1f)
        drawRoundRect(Color(0x40FFFFFF), Offset(0f, cy - h / 2), Size(size.width, h), radius)
        drawRoundRect(Color(0x66FFFFFF), Offset(0f, cy - h / 2), Size(size.width * buffered.coerceIn(0f, 1f), h), radius)
        drawRoundRect(accent, Offset(0f, cy - h / 2), Size(size.width * f, h), radius)
        drawCircle(accent, radius = thumbRadius * density, center = Offset(size.width * f, cy))
    }
}

@Composable
private fun SpeedPanel(speed: Float, onSpeedChange: (Float) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 28.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.video_speed), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text(
                speedLabel(speed),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = speed,
            onValueChange = { onSpeedChange(((it * 20).roundToInt() / 20f).coerceIn(MIN_SPEED, MAX_SPEED)) },
            valueRange = MIN_SPEED..MAX_SPEED,
            colors = accentSliderColors(),
        )
        Row(Modifier.fillMaxWidth()) {
            Text("0,25×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("2,5×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SPEED_PRESETS.forEach { preset ->
                val selected = abs(preset - speed) < 0.001f
                Surface(
                    onClick = { onSpeedChange(preset) },
                    shape = MaterialTheme.shapes.small,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(
                        speedLabel(preset),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
        Text(
            stringResource(R.string.video_speed_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "1×", "1,25×", "0,5×" (localized decimal separator, no trailing zeros). */
internal fun speedLabel(speed: Float): String {
    val rounded = (speed * 100).roundToInt() / 100.0
    val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString()
    else String.format(Locale.getDefault(), "%.2f", rounded).trimEnd('0').trimEnd(',', '.')
    return "$text×"
}
