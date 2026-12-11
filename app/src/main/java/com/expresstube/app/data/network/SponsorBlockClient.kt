package com.expresstube.app.data.network

import com.expresstube.app.data.model.SponsorSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class SponsorBlockClient(private val client: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true }

    private val defaultCategories = listOf(
        "sponsor",
        "selfpromo",
        "interaction",
        "intro",
        "outro",
        "music_offtopic"
    )

    suspend fun getSegments(
        videoId: String,
        categories: List<String> = defaultCategories
    ): List<SponsorSegment> = withContext(Dispatchers.IO) {
        val categoriesJson = categories.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
        val url = "https://sponsor.ajay.app/api/skipSegments".toHttpUrl().newBuilder()
            .addQueryParameter("videoID", videoId)
            .addQueryParameter("categories", categoriesJson)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ExpressTube/1.0")
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()

                json.parseToJsonElement(body).jsonArray.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val range = obj["segment"]?.jsonArray ?: return@mapNotNull null
                    if (range.size < 2) return@mapNotNull null
                    val startMs = (range[0].jsonPrimitive.double * 1000.0).toLong()
                    val endMs = (range[1].jsonPrimitive.double * 1000.0).toLong()
                    val category = obj["category"]?.jsonPrimitive?.content ?: "sponsor"
                    val uuid = obj["UUID"]?.jsonPrimitive?.content ?: "$startMs-$endMs"
                    SponsorSegment(uuid, category, startMs, endMs)
                }.sortedBy { it.startMs }
            }
        }.getOrDefault(emptyList())
    }
}
