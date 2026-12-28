package com.yoink.downloader.core

import java.net.URI

object UrlUtils {
    private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    fun extractFirstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = URL_REGEX.find(text.trim()) ?: return null
        return match.value.trimEnd('.', ',', ';', '!', ')', ']')
    }

    fun extractAllUrls(multiline: String): List<String> =
        multiline.lineSequence()
            .map { extractFirstUrl(it) ?: it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()

    fun isValidMediaUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 2048) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()
            (scheme == "http" || scheme == "https") && !host.isNullOrBlank() && host.contains('.')
        } catch (_: Exception) {
            false
        }
    }

    fun detectPlatform(raw: String): String {
        val host = try {
            URI(raw.trim()).host?.lowercase().orEmpty()
        } catch (_: Exception) {
            return "Web"
        }
        return when {
            host.contains("youtube.com") && raw.contains("/shorts/") -> "YouTube Shorts"
            host.contains("youtube.com") && raw.contains("list=") -> "YouTube Playlist"
            host.contains("youtube.com") || host.contains("youtu.be") -> "YouTube"
            host.contains("instagram.com") && raw.contains("/reel") -> "Instagram Reels"
            host.contains("instagram.com") -> "Instagram"
            host.contains("tiktok.com") -> "TikTok"
            host.contains("x.com") || host.contains("twitter.com") -> "X"
            host.contains("reddit.com") || host.contains("v.redd.it") -> "Reddit"
            host.contains("soundcloud.com") -> "SoundCloud"
            host.contains("vimeo.com") -> "Vimeo"
            host.contains("twitch.tv") -> "Twitch"
            else -> host.removePrefix("www.")
        }
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return trimmed
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}
