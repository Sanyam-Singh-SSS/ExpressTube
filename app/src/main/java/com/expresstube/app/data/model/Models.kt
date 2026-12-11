package com.expresstube.app.data.model

data class VideoItem(
    val id: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val durationText: String = "",
    val metaText: String = "",
    val channelAvatarUrl: String = ""
)

data class VideoQualityOption(
    val label: String,
    val height: Int,
    val fps: Int,
    val videoUrl: String,
    val audioUrl: String?,
    val isVideoOnly: Boolean
)

data class SponsorSegment(
    val uuid: String,
    val category: String,
    val startMs: Long,
    val endMs: Long
) {
    val displayCategory: String
        get() = when (category) {
            "sponsor" -> "Sponsor"
            "selfpromo" -> "Self-Promo"
            "interaction" -> "Subscribe Reminder"
            "intro" -> "Intro"
            "outro" -> "Outro"
            "music_offtopic" -> "Non-Music"
            else -> "Segment"
        }
}

data class StreamDetails(
    val id: String,
    val title: String,
    val channelName: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val description: String,
    val viewCount: Long,
    val likeCount: Long,
    val durationSec: Long,
    val qualities: List<VideoQualityOption>,
    val bestAudioUrl: String?,
    val relatedVideos: List<VideoItem>,
    val sponsorSegments: List<SponsorSegment>
)

data class UserSession(
    val cookieHeader: String = "",
    val accountName: String = ""
) {
    val isLoggedIn: Boolean
        get() = cookieHeader.contains("SAPISID=") || cookieHeader.contains("__Secure-3PAPISID=")
}
