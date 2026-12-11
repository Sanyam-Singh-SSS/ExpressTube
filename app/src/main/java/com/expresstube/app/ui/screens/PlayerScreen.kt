package com.expresstube.app.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.annotation.OptIn as MediaOptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.expresstube.app.data.model.StreamDetails
import com.expresstube.app.data.repository.YouTubeRepository
import com.expresstube.app.player.PlayerController
import com.expresstube.app.ui.components.CompactVideoRow
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@MediaOptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    stream: StreamDetails?,
    isLoadingStream: Boolean,
    errorMessage: String?,
    sponsorBlockEnabled: Boolean,
    playerController: PlayerController,
    onCollapse: () -> Unit,
    onSelectRelated: (String) -> Unit,
    onToggleSponsorBlock: () -> Unit
) {
    val playbackState by playerController.state.collectAsState()
    val context = LocalContext.current
    var isFullscreen by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showDescription by remember { mutableStateOf(false) }

    DisposableEffect(isFullscreen) {
        val activity = context as? Activity
        if (isFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val playPauseCorner by animateDpAsState(
        targetValue = if (playbackState.isPlaying) 18.dp else 32.dp,
        label = "playPauseCorner"
    )

    val progress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Video Viewport
            Box(
                modifier = if (isFullscreen) {
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black)
                }
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = playerController.exoPlayer
                            useController = false
                            keepScreenOn = true
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Top overlay bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (isFullscreen) isFullscreen = false else onCollapse()
                    }) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Minimize",
                            tint = Color.White
                        )
                    }

                    IconButton(onClick = { isFullscreen = !isFullscreen }) {
                        Icon(
                            if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = "Fullscreen",
                            tint = Color.White
                        )
                    }
                }

                // Expressive morphing LoadingIndicator when buffering
                if (isLoadingStream || playbackState.isBuffering) {
                    LoadingIndicator(
                        modifier = Modifier
                            .size(56.dp)
                            .align(Alignment.Center),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // SponsorBlock auto-skip pill
                androidx.compose.animation.AnimatedVisibility(
                    visible = playbackState.lastSkippedSegment != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                ) {
                    val seg = playbackState.lastSkippedSegment
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Skipped ${seg?.displayCategory ?: "Sponsor"}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            TextButton(onClick = { playerController.undoLastSkip() }) {
                                Text("Undo")
                            }
                        }
                    }
                }
            }

            if (!isFullscreen) {
                // M3 Expressive Wavy Scrub Bar + Transport Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        LinearWavyProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            amplitude = { if (playbackState.isPlaying) 1f else 0f }
                        )
                        // Invisible touch slider overlaid on the wavy progress bar
                        Slider(
                            value = progress,
                            onValueChange = { fraction ->
                                val target = (fraction * playbackState.durationMs).toLong()
                                playerController.seekTo(target)
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Color.Transparent,
                                activeTrackColor = Color.Transparent,
                                inactiveTrackColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(0.01f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatMs(playbackState.positionMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatMs(playbackState.durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Expressive Transport Row (Morphing Play/Pause squircle + tonal skips)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(
                            onClick = { playerController.seekBy(-10_000L) },
                            modifier = Modifier.size(52.dp),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "Back 10s")
                        }

                        Spacer(Modifier.width(16.dp))

                        FilledIconButton(
                            onClick = { playerController.togglePlayPause() },
                            modifier = Modifier.size(width = 84.dp, height = 56.dp),
                            shape = RoundedCornerShape(playPauseCorner),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Spacer(Modifier.width(16.dp))

                        FilledTonalIconButton(
                            onClick = { playerController.seekBy(10_000L) },
                            modifier = Modifier.size(52.dp),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s")
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Quick Action Chips (Quality, Speed, SponsorBlock)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { showQualitySheet = true },
                            label = { Text(playbackState.selectedQuality?.label ?: "Auto") },
                            leadingIcon = {
                                Icon(Icons.Rounded.HighQuality, null, Modifier.size(18.dp))
                            }
                        )
                        AssistChip(
                            onClick = { showSpeedSheet = true },
                            label = { Text("${playbackState.playbackSpeed}x") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Speed, null, Modifier.size(18.dp))
                            }
                        )
                        FilterChip(
                            selected = sponsorBlockEnabled,
                            onClick = onToggleSponsorBlock,
                            label = {
                                val count = stream?.sponsorSegments?.size ?: 0
                                Text(if (count > 0) "SB ($count)" else "SB")
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Shield, null, Modifier.size(18.dp))
                            }
                        )
                    }
                }

                // Video Details + Related Videos
                if (errorMessage != null && stream == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                } else if (stream != null) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .clickable { showDescription = !showDescription }
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stream.title,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (stream.channelAvatarUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = stream.channelAvatarUrl,
                                            contentDescription = stream.channelName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Column {
                                        Text(
                                            text = stream.channelName,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "${YouTubeRepository.formatCompactCount(stream.viewCount)} views",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (showDescription && stream.description.isNotBlank()) {
                                    Text(
                                        text = stream.description.replace(Regex("<[^>]*>"), ""),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (stream.relatedVideos.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Up Next",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                                )
                            }
                            items(stream.relatedVideos, key = { it.id }) { related ->
                                CompactVideoRow(
                                    video = related,
                                    onClick = { onSelectRelated(related.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQualitySheet && stream != null) {
        ModalBottomSheet(onDismissRequest = { showQualitySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Video Quality", style = MaterialTheme.typography.titleLarge)
                stream.qualities.forEach { option ->
                    val selected = playbackState.selectedQuality?.label == option.label
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                playerController.switchQuality(option)
                                showQualitySheet = false
                            }
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showSpeedSheet) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Playback Speed", style = MaterialTheme.typography.titleLarge)
                speeds.forEach { spd ->
                    val selected = playbackState.playbackSpeed == spd
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                playerController.setPlaybackSpeed(spd)
                                showSpeedSheet = false
                            }
                    ) {
                        Text(
                            text = "${spd}x",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}
