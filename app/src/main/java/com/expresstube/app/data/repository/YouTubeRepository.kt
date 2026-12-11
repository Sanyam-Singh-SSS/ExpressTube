package com.expresstube.app.data.repository

import com.expresstube.app.data.auth.AuthStore
import com.expresstube.app.data.model.StreamDetails
import com.expresstube.app.data.model.VideoItem
import com.expresstube.app.data.model.VideoQualityOption
import com.expresstube.app.data.network.InnerTubeClient
import com.expresstube.app.data.network.SponsorBlockClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale

class YouTubeRepository(
    val authStore: AuthStore,
    private val innerTubeClient: InnerTubeClient,
    private val sponsorBlockClient: SponsorBlockClient
) {

    suspend fun getHomeFeed(): List<VideoItem> = withContext(Dispatchers.IO) {
        val loggedInFeed = innerTubeClient.browseFeed("FEwhat_to_watch")
        if (loggedInFeed.isNotEmpty()) return@withContext loggedInFeed

        runCatching {
            val yt = ServiceList.YouTube
            val defaultKioskId = yt.kioskList.defaultKioskId
            val kioskUrl = yt.kioskList.getListLinkHandlerFactoryByType(defaultKioskId)
                .fromId(defaultKioskId).url
            val kioskInfo = KioskInfo.getInfo(yt, kioskUrl)
            kioskInfo.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
        }.getOrDefault(emptyList())
    }

    suspend fun getSubscriptionsFeed(): List<VideoItem> = withContext(Dispatchers.IO) {
        innerTubeClient.browseFeed("FEsubscriptions")
    }

    suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            val yt = ServiceList.YouTube
            val searchHandler = yt.searchQHFactory.fromQuery(query)
            val info = SearchInfo.getInfo(yt, searchHandler)
            info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
        }.getOrDefault(emptyList())
    }

    suspend fun getStreamDetails(videoId: String): StreamDetails = coroutineScope {
        val sponsorDeferred = async { sponsorBlockClient.getSegments(videoId) }

        val info = withContext(Dispatchers.IO) {
            StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        }

        val bestAudioUrl = info.audioStreams
            .filter { it.content.isNotBlank() }
            .maxByOrNull { it.averageBitrate }
            ?.content

        val qualityOptions = mutableListOf<VideoQualityOption>()

        if (!bestAudioUrl.isNullOrBlank()) {
            info.videoOnlyStreams
                .filter { it.content.isNotBlank() && it.height > 0 }
                .sortedWith(
                    compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> { it.height }
                        .thenByDescending { it.fps }
                )
                .distinctBy { "${it.height}p${if (it.fps > 30) it.fps else ""}" }
                .forEach { stream ->
                    val fpsSuffix = if (stream.fps > 30) "${stream.fps}" else ""
                    qualityOptions.add(
                        VideoQualityOption(
                            label = "${stream.height}p$fpsSuffix",
                            height = stream.height,
                            fps = stream.fps,
                            videoUrl = stream.content,
                            audioUrl = bestAudioUrl,
                            isVideoOnly = true
                        )
                    )
                }
        }

        info.videoStreams
            .filter { it.content.isNotBlank() && it.height > 0 }
            .sortedByDescending { it.height }
            .forEach { stream ->
                if (qualityOptions.none { it.height == stream.height }) {
                    qualityOptions.add(
                        VideoQualityOption(
                            label = "${stream.height}p",
                            height = stream.height,
                            fps = stream.fps,
                            videoUrl = stream.content,
                            audioUrl = null,
                            isVideoOnly = false
                        )
                    )
                }
            }

        val related = info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .take(15)
            .map { it.toVideoItem() }

        StreamDetails(
            id = videoId,
            title = info.name.orEmpty(),
            channelName = info.uploaderName.orEmpty(),
            channelAvatarUrl = info.uploaderAvatars.lastOrNull()?.url.orEmpty(),
            thumbnailUrl = info.thumbnails.lastOrNull()?.url
                ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            description = info.description?.content().orEmpty(),
            viewCount = info.viewCount,
            likeCount = info.likeCount,
            durationSec = info.duration,
            qualities = qualityOptions.sortedByDescending { it.height },
            bestAudioUrl = bestAudioUrl,
            relatedVideos = related,
            sponsorSegments = sponsorDeferred.await()
        )
    }

    private fun StreamInfoItem.toVideoItem(): VideoItem {
        val extractedId = extractVideoId(url)
        val views = if (viewCount >= 0) formatCompactCount(viewCount) + " views" else ""
        val date = textualUploadDate.orEmpty()
        return VideoItem(
            id = extractedId,
            title = name.orEmpty(),
            channelName = uploaderName.orEmpty(),
            thumbnailUrl = thumbnails.lastOrNull()?.url
                ?: "https://i.ytimg.com/vi/$extractedId/hqdefault.jpg",
            durationText = formatDuration(duration),
            metaText = listOf(views, date).filter { it.isNotBlank() }.joinToString(" • "),
            channelAvatarUrl = uploaderAvatars.lastOrNull()?.url.orEmpty()
        )
    }

    private fun extractVideoId(url: String): String {
        val vParam = url.substringAfter("v=", "").substringBefore("&")
        if (vParam.isNotBlank()) return vParam
        return url.substringAfterLast("/").substringBefore("?")
    }

    private fun formatDuration(seconds: Long): String {
        if (seconds <= 0) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    companion object {
        fun formatCompactCount(count: Long): String = when {
            count >= 1_000_000_000 -> String.format(Locale.US, "%.1fB", count / 1_000_000_000.0)
            count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
            else -> count.toString()
        }
    }
}
