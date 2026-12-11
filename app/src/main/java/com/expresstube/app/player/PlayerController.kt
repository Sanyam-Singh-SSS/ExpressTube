package com.expresstube.app.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.expresstube.app.data.model.SponsorSegment
import com.expresstube.app.data.model.StreamDetails
import com.expresstube.app.data.model.VideoQualityOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val selectedQuality: VideoQualityOption? = null,
    val lastSkippedSegment: SponsorSegment? = null
)

class PlayerController(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var activeSegments: List<SponsorSegment> = emptyList()
    private val skippedUuids = mutableSetOf<String>()
    private var sponsorBlockEnabled: Boolean = true
    private var currentStream: StreamDetails? = null
    private var tickerJob: Job? = null

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update {
                    it.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    )
                }
            }
        })

        tickerJob = scope.launch {
            while (isActive) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.coerceAtLeast(0L)
                _state.update { it.copy(positionMs = pos, durationMs = dur) }
                checkSponsorBlock(pos)
                delay(350)
            }
        }
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        sponsorBlockEnabled = enabled
    }

    @OptIn(UnstableApi::class)
    fun playStream(details: StreamDetails, preferredHeight: Int = 720) {
        currentStream = details
        activeSegments = details.sponsorSegments
        skippedUuids.clear()
        _state.update { it.copy(lastSkippedSegment = null) }

        val chosen = details.qualities.firstOrNull { it.height <= preferredHeight }
            ?: details.qualities.lastOrNull()
            ?: return

        loadQuality(details, chosen, startPositionMs = 0L)
    }

    @OptIn(UnstableApi::class)
    fun switchQuality(quality: VideoQualityOption) {
        val details = currentStream ?: return
        val currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        loadQuality(details, quality, startPositionMs = currentPos)
    }

    @OptIn(UnstableApi::class)
    private fun loadQuality(
        details: StreamDetails,
        quality: VideoQualityOption,
        startPositionMs: Long
    ) {
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .setAllowCrossProtocolRedirects(true)

        val metadata = MediaMetadata.Builder()
            .setTitle(details.title)
            .setArtist(details.channelName)
            .setArtworkUri(Uri.parse(details.thumbnailUrl))
            .build()

        val videoItem = MediaItem.Builder()
            .setUri(quality.videoUrl)
            .setMediaMetadata(metadata)
            .build()

        val mediaSource = if (quality.isVideoOnly && !quality.audioUrl.isNullOrBlank()) {
            val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(videoItem)
            val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(quality.audioUrl))
            MergingMediaSource(true, videoSource, audioSource)
        } else {
            ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(videoItem)
        }

        _state.update { it.copy(selectedQuality = quality) }
        exoPlayer.setMediaSource(mediaSource, startPositionMs)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    private fun checkSponsorBlock(positionMs: Long) {
        if (!sponsorBlockEnabled || !exoPlayer.isPlaying || activeSegments.isEmpty()) return
        val hit = activeSegments.firstOrNull { seg ->
            seg.uuid !in skippedUuids &&
                positionMs in seg.startMs until (seg.endMs - 400L)
        } ?: return

        skippedUuids.add(hit.uuid)
        exoPlayer.seekTo(hit.endMs)
        _state.update { it.copy(lastSkippedSegment = hit) }

        scope.launch {
            delay(4500)
            _state.update { current ->
                if (current.lastSkippedSegment?.uuid == hit.uuid) {
                    current.copy(lastSkippedSegment = null)
                } else current
            }
        }
    }

    fun undoLastSkip() {
        val seg = _state.value.lastSkippedSegment ?: return
        exoPlayer.seekTo(seg.startMs)
        _state.update { it.copy(lastSkippedSegment = null) }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun seekBy(deltaMs: Long) {
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, exoPlayer.duration.coerceAtLeast(0L))
        exoPlayer.seekTo(target)
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer.playbackParameters = PlaybackParameters(speed)
        _state.update { it.copy(playbackSpeed = speed) }
    }

    fun release() {
        tickerJob?.cancel()
        exoPlayer.release()
    }
}
