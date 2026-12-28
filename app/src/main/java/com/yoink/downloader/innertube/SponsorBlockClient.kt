/*
 * Privacy-preserving k-anonymous SponsorBlock client using SHA-256 hash prefix lookup.
 * Inspired by Flow-Tube/Flow (GPL-3.0).
 */
package com.yoink.downloader.innertube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

object SponsorBlockClient {

    private val cache = ConcurrentHashMap<String, List<SponsorSegment>>()

    suspend fun getSkipSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        cache[videoId]?.let { return@withContext it }

        val segments = runCatching {
            val hashPrefix = sha256Hex(videoId).take(4)
            val url = "https://sponsor.ajay.app/api/skipSegments/$hashPrefix?categories=%5B%22sponsor%22,%22selfpromo%22,%22intro%22,%22outro%22,%22interaction%22%5D"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("User-Agent", "YOINK-Android/2.2.0")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val videos = InnerTubeClientManager.json.parseToJsonElement(body).jsonArray
                val target = videos.firstOrNull {
                    it.objOrNull()?.str("videoID") == videoId
                }?.objOrNull() ?: return@runCatching emptyList()

                target.arr("segments").orEmpty().mapNotNull { segEl ->
                    val segObj = segEl.objOrNull() ?: return@mapNotNull null
                    val pair = segObj.arr("segment") ?: return@mapNotNull null
                    val startSec = pair.getOrNull(0)?.toString()?.toDoubleOrNull() ?: return@mapNotNull null
                    val endSec = pair.getOrNull(1)?.toString()?.toDoubleOrNull() ?: return@mapNotNull null
                    val category = segObj.str("category").orEmpty()
                    if (endSec > startSec) {
                        SponsorSegment(
                            startMs = (startSec * 1000.0).toLong(),
                            endMs = (endSec * 1000.0).toLong(),
                            category = category,
                        )
                    } else null
                }.sortedBy { it.startMs }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())

        cache[videoId] = segments
        segments
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
