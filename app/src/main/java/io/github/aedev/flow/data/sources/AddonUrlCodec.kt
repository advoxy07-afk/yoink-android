/*
 * Compatible addon share-URL codec supporting yoink-addon://, rechord-addon://,
 * bitchord-addon://, ?c=<blob>, #<blob>, base64url, raw JSON, and direct HTTPS manifest URLs.
 * Adapted from BitChord / ReChord AddonUrlCodec.kt — GPL-3.0 License.
 */
package io.github.aedev.flow.data.sources

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.URLDecoder
import java.util.Base64

data class DecodedAddonLink(
    val baseUrl: String,
    val name: String? = null,
    val preferredQuality: String? = null,
)

object AddonUrlCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val SCHEMES = listOf("yoink-addon://", "rechord-addon://", "bitchord-addon://")

    fun decode(rawInput: String): DecodedAddonLink? {
        val input = rawInput.trim()
        if (input.isEmpty()) return null

        // Direct JSON payload
        if (input.startsWith("{")) {
            return parseJsonPayload(input)
        }

        // Scheme-wrapped addon links (yoink-addon://, rechord-addon://, bitchord-addon://)
        val matchedScheme = SCHEMES.firstOrNull { input.startsWith(it, ignoreCase = true) }
        if (matchedScheme != null) {
            val remainder = input.substring(matchedScheme.length).trim()
            if (remainder.startsWith("http://", ignoreCase = true) || remainder.startsWith("https://", ignoreCase = true)) {
                return DecodedAddonLink(baseUrl = normalizeBaseUrl(remainder))
            }
            // Might be encoded base64url payload or query-wrapped ?c=
            val candidate = remainder.removePrefix("install?").removePrefix("add?").trim('/')
            decodeBlob(candidate)?.let { return it }
            extractQueryParam(input, "url")?.let { return DecodedAddonLink(baseUrl = normalizeBaseUrl(it)) }
            extractQueryParam(input, "c")?.let { blob -> decodeBlob(blob)?.let { return it } }
            return null
        }

        // Regular HTTP(S) URL with optional ?c=<blob> or #<blob>
        if (input.startsWith("https://", ignoreCase = true) || input.startsWith("http://", ignoreCase = true)) {
            extractQueryParam(input, "c")?.let { blob -> decodeBlob(blob)?.let { return it } }
            val hashIdx = input.indexOf('#')
            if (hashIdx >= 0 && hashIdx + 1 < input.length) {
                decodeBlob(input.substring(hashIdx + 1))?.let { return it }
            }
            return DecodedAddonLink(baseUrl = normalizeBaseUrl(input))
        }

        // Bare base64url JSON blob
        return decodeBlob(input)
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val cleaned =
            rawUrl
                .trim()
                .substringBefore('#')
                .substringBefore('?')
                .trimEnd('/')
        return cleaned
            .removeSuffix("/manifest.json")
            .trimEnd('/')
    }

    private fun decodeBlob(blob: String): DecodedAddonLink? {
        val clean = blob.trim()
        if (clean.isEmpty()) return null
        val decoded =
            runCatching {
                val padded =
                    when (clean.length % 4) {
                        2 -> "$clean=="
                        3 -> "$clean="
                        else -> clean
                    }
                String(Base64.getUrlDecoder().decode(padded), Charsets.UTF_8)
            }.getOrElse { return null }
        if (decoded.startsWith("http://", ignoreCase = true) || decoded.startsWith("https://", ignoreCase = true)) {
            return DecodedAddonLink(baseUrl = normalizeBaseUrl(decoded))
        }
        return parseJsonPayload(decoded)
    }

    private fun parseJsonPayload(rawJson: String): DecodedAddonLink? =
        runCatching {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val url =
                obj["url"]?.jsonPrimitive?.content
                    ?: obj["baseUrl"]?.jsonPrimitive?.content
                    ?: return null
            if (url.isBlank()) return null
            DecodedAddonLink(
                baseUrl = normalizeBaseUrl(url),
                name = obj["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
                preferredQuality = obj["quality"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
            )
        }.getOrNull()

    private fun extractQueryParam(
        rawUrl: String,
        key: String,
    ): String? {
        val query = runCatching { URI(rawUrl).rawQuery }.getOrNull() ?: return null
        return query
            .split('&')
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) return@mapNotNull null
                val k = pair.substring(0, idx)
                val v = pair.substring(idx + 1)
                if (k == key) runCatching { URLDecoder.decode(v, "UTF-8") }.getOrNull() else null
            }.firstOrNull()
    }
}
