/*
 * Optional on-demand lyrics translation client inspired by ReChord's LyricsTranslation (GPL-3.0).
 * Uses public Google Translate endpoint with graceful fallback and in-memory LRU cache.
 */
package com.yoink.downloader.lyrics

import com.yoink.downloader.innertube.InnerTubeClientManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object LyricsTranslator {

    private val cache = ConcurrentHashMap<String, List<String>>()

    suspend fun translateLines(
        cacheKey: String,
        lines: List<String>,
        targetLang: String = Locale.getDefault().language.ifBlank { "en" },
    ): List<String>? = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext emptyList()
        val key = "$cacheKey:$targetLang"
        cache[key]?.let { return@withContext it }

        val delimiter = "\n§§§\n"
        val result = runCatching {
            val translatedAll = mutableListOf<String>()
            // Translate in bounded chunks to keep GET URLs safe
            var chunk = mutableListOf<String>()
            var chunkLen = 0
            suspend fun flush() {
                if (chunk.isEmpty()) return
                val joined = chunk.joinToString(delimiter)
                val encoded = URLEncoder.encode(joined, "UTF-8")
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                try {
                    if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val root = InnerTubeClientManager.json.parseToJsonElement(body).jsonArray
                    val sentences = root.firstOrNull()?.jsonArray ?: throw IllegalStateException("Bad response")
                    val full = buildString {
                        sentences.forEach { s ->
                            s.jsonArray.firstOrNull()?.jsonPrimitive?.content?.let { append(it) }
                        }
                    }
                    val split = full.split(Regex("""\s*§§§\s*"""))
                    chunk.forEachIndexed { idx, original ->
                        val t = split.getOrNull(idx)?.trim()
                        translatedAll.add(if (!t.isNullOrBlank()) t else original)
                    }
                } finally {
                    conn.disconnect()
                }
                chunk = mutableListOf()
                chunkLen = 0
            }

            lines.forEach { line ->
                if (chunkLen + line.length > 900 && chunk.isNotEmpty()) flush()
                chunk.add(line)
                chunkLen += line.length + delimiter.length
            }
            flush()
            translatedAll
        }.getOrNull()

        if (result != null && result.size == lines.size) {
            cache[key] = result
        }
        result
    }
}
