package com.expresstube.app.data.network

import com.expresstube.app.data.auth.AuthStore
import com.expresstube.app.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class InnerTubeClient(
    private val client: OkHttpClient,
    private val authStore: AuthStore
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun browseFeed(browseId: String): List<VideoItem> = withContext(Dispatchers.IO) {
        val session = authStore.getSession()
        if (!session.isLoggedIn) return@withContext emptyList()

        val authHeader = authStore.buildAuthHeader(session.cookieHeader) ?: return@withContext emptyList()

        val payload = """
            {
              "context": {
                "client": {
                  "hl": "en",
                  "gl": "IN",
                  "clientName": "WEB",
                  "clientVersion": "2.20260101.00.00"
                }
              },
              "browseId": "$browseId"
            }
        """.trimIndent()

        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
            .post(payload.toRequestBody(jsonMediaType))
            .header("Cookie", session.cookieHeader)
            .header("Authorization", authHeader)
            .header("Origin", "https://www.youtube.com")
            .header("X-Origin", "https://www.youtube.com")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", "2.20260101.00.00")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            )
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val rawBody = response.body?.string().orEmpty()
                if (rawBody.isBlank()) return@withContext emptyList()
                val root = json.parseToJsonElement(rawBody)
                val results = LinkedHashMap<String, VideoItem>()
                collectVideos(root, results)
                results.values.toList()
            }
        }.getOrDefault(emptyList())
    }

    private fun collectVideos(element: JsonElement, out: MutableMap<String, VideoItem>) {
        when (element) {
            is JsonObject -> {
                element["videoRenderer"]?.let { renderer ->
                    parseVideoRenderer(renderer.jsonObject)?.let { item ->
                        out.putIfAbsent(item.id, item)
                    }
                }
                element.values.forEach { child -> collectVideos(child, out) }
            }
            is JsonArray -> {
                element.forEach { child -> collectVideos(child, out) }
            }
            else -> Unit
        }
    }

    private fun parseVideoRenderer(obj: JsonObject): VideoItem? {
        val videoId = obj["videoId"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = extractText(obj["title"]) ?: return null
        val channel = extractText(obj["ownerText"])
            ?: extractText(obj["longBylineText"])
            ?: extractText(obj["shortBylineText"])
            ?: "YouTube"

        val thumbs = obj["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
        val thumbUrl = thumbs?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        val duration = extractText(obj["lengthText"]).orEmpty()
        val views = extractText(obj["shortViewCountText"]).orEmpty()
        val published = extractText(obj["publishedTimeText"]).orEmpty()
        val meta = listOf(views, published).filter { it.isNotBlank() }.joinToString(" • ")

        val avatar = obj["channelThumbnailSupportedRenderers"]
            ?.jsonObject?.get("channelThumbnailWithLinkRenderer")
            ?.jsonObject?.get("thumbnail")
            ?.jsonObject?.get("thumbnails")
            ?.jsonArray?.lastOrNull()
            ?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()

        return VideoItem(
            id = videoId,
            title = title,
            channelName = channel,
            thumbnailUrl = thumbUrl,
            durationText = duration,
            metaText = meta,
            channelAvatarUrl = avatar
        )
    }

    private fun extractText(element: JsonElement?): String? {
        val obj = element as? JsonObject ?: return null
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return null
        return runs.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
            .joinToString("")
            .takeIf { it.isNotBlank() }
    }
}
