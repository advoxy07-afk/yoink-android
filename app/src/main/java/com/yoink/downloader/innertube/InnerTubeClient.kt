/*
 * Lightweight, dependency-free InnerTube HTTP client with visitorData minting
 * and safe JSON tree helpers. Inspired by Flow-Tube/Flow (GPL-3.0) & ReChord/BitChord (GPL-3.0).
 */
package com.yoink.downloader.innertube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

object InnerTubeClientManager {

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val visitorMutex = Mutex()
    @Volatile
    private var cachedVisitorData: String? = null

    private fun currentLanguage(): String = Locale.getDefault().language.ifBlank { "en" }
    private fun currentCountry(): String = Locale.getDefault().country.ifBlank { "US" }

    suspend fun ensureVisitorData(): String? {
        cachedVisitorData?.let { return it }
        return visitorMutex.withLock {
            cachedVisitorData?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                runCatching {
                    val conn = (URL("https://www.youtube.com/sw.js_data").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 6_000
                        readTimeout = 6_000
                        setRequestProperty("User-Agent", InnerTubeClient.WEB.userAgent)
                    }
                    try {
                        if (conn.responseCode !in 200..299) return@runCatching null
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val match = Regex("\"(Cgt[a-zA-Z0-9_\\-=%]{15,})\"").find(body)
                        match?.groupValues?.get(1)?.also { cachedVisitorData = it }
                    } finally {
                        conn.disconnect()
                    }
                }.getOrNull()
            }
        }
    }

    suspend fun post(
        client: InnerTubeClient,
        endpoint: String,
        bodyExtras: Map<String, JsonElement> = emptyMap(),
        timeoutMs: Int = 12_000,
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        runCatching {
            val visitor = ensureVisitorData()
            val contextObj = buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", client.clientName)
                    put("clientVersion", client.clientVersion)
                    put("hl", currentLanguage())
                    put("gl", currentCountry())
                    if (!visitor.isNullOrBlank()) put("visitorData", visitor)
                    client.extraContext.forEach { (k, v) ->
                        when (v) {
                            is String -> put(k, v)
                            is Int -> put(k, v)
                            is Boolean -> put(k, v)
                        }
                    }
                })
            }

            val payload = buildJsonObject {
                put("context", contextObj)
                bodyExtras.forEach { (k, v) -> put(k, v) }
            }.toString()

            val url = "${client.apiBase}/$endpoint?prettyPrint=false"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", client.userAgent)
                setRequestProperty("Origin", client.origin)
                setRequestProperty("Referer", client.referer)
                setRequestProperty("X-YouTube-Client-Name", client.clientId)
                setRequestProperty("X-YouTube-Client-Version", client.clientVersion)
                if (!visitor.isNullOrBlank()) {
                    setRequestProperty("X-Goog-Visitor-Id", visitor)
                }
            }
            try {
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    throw IllegalStateException("InnerTube $endpoint HTTP $code: ${text.take(180)}")
                }
                json.parseToJsonElement(text).jsonObject
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun getSuggestions(query: String, isMusic: Boolean): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val ds = if (isMusic) "yt&hjson=t" else "yt"
            val url = "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=$ds&q=$encoded"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("User-Agent", InnerTubeClient.WEB.userAgent)
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching emptyList()
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                // Response format is JSONP: window.google.ac.h([...])
                val start = raw.indexOf('[')
                val end = raw.lastIndexOf(']')
                if (start < 0 || end <= start) return@runCatching emptyList()
                val arr = json.parseToJsonElement(raw.substring(start, end + 1)).jsonArray
                arr.getOrNull(1)?.jsonArray?.mapNotNull { entry ->
                    entry.jsonArray.firstOrNull()?.jsonPrimitive?.contentOrNull
                }.orEmpty().distinct().take(10)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }
}

// ---------- Safe JSON Traversal Helpers ----------

internal fun JsonElement?.objOrNull(): JsonObject? = this as? JsonObject
internal fun JsonElement?.arrOrNull(): JsonArray? = this as? JsonArray
internal fun JsonElement?.strOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull
internal fun JsonElement?.intOrNull(): Int? = (this as? JsonPrimitive)?.intOrNull
internal fun JsonElement?.longOrNull(): Long? = (this as? JsonPrimitive)?.longOrNull

internal fun JsonObject.obj(key: String): JsonObject? = this[key].objOrNull()
internal fun JsonObject.arr(key: String): JsonArray? = this[key].arrOrNull()
internal fun JsonObject.str(key: String): String? = this[key].strOrNull()
internal fun JsonObject.intVal(key: String): Int? = this[key].intOrNull()
internal fun JsonObject.longVal(key: String): Long? = this[key].longOrNull()

internal fun JsonObject.readText(key: String): String {
    val el = this[key] ?: return ""
    if (el is JsonNull) return ""
    if (el is JsonPrimitive) return el.contentOrNull.orEmpty()
    if (el is JsonArray) return el.mapNotNull { it.objOrNull()?.str("text") }.joinToString("")
    val o = el.objOrNull() ?: return ""
    o.str("simpleText")?.let { return it }
    o.arr("runs")?.let { runs ->
        return runs.mapNotNull { it.objOrNull()?.str("text") }.joinToString("")
    }
    return ""
}

internal fun JsonObject.bestThumbUrl(key: String = "thumbnail"): String? {
    val direct = this[key]?.objOrNull()?.arr("thumbnails")
        ?: this[key]?.objOrNull()?.obj("musicThumbnailRenderer")?.obj("thumbnail")?.arr("thumbnails")
        ?: this[key]?.objOrNull()?.obj("croppedSquareThumbnailRenderer")?.obj("thumbnail")?.arr("thumbnails")
        ?: return null
    val raw = direct.mapNotNull { it.objOrNull() }
        .maxByOrNull { (it.intVal("width") ?: 0) * (it.intVal("height") ?: 0) }
        ?.str("url")
        ?: return null
    return when {
        raw.startsWith("//") -> "https:$raw"
        raw.startsWith("http://") -> raw.replaceFirst("http://", "https://")
        else -> raw
    }
}

internal fun parseDurationSeconds(text: String): Int {
    val parts = text.trim().split(":").mapNotNull { it.toIntOrNull() }
    return when (parts.size) {
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        2 -> parts[0] * 60 + parts[1]
        1 -> parts[0]
        else -> 0
    }
}

internal fun JsonObject.findAllObjects(targetKey: String, out: MutableList<JsonObject> = mutableListOf()): List<JsonObject> {
    this.forEach { (k, v) ->
        if (k == targetKey && v is JsonObject) {
            out.add(v)
        } else if (v is JsonObject) {
            v.findAllObjects(targetKey, out)
        } else if (v is JsonArray) {
            v.forEach { item ->
                if (item is JsonObject) item.findAllObjects(targetKey, out)
            }
        }
    }
    return out
}

internal fun JsonArray.findAllObjects(targetKey: String, out: MutableList<JsonObject> = mutableListOf()): List<JsonObject> {
    this.forEach { item ->
        if (item is JsonObject) item.findAllObjects(targetKey, out)
        else if (item is JsonArray) item.findAllObjects(targetKey, out)
    }
    return out
}
