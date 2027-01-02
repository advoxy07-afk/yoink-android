/*
 * Unified plugin / addon and music-source models compatible with BitChord and ReChord's
 * HTTP JSON Addon protocol (https://github.com/TeamBitChord/BitChord, https://github.com/dabestakoh/ReChord)
 * — GPL-3.0 License.
 */
package io.github.aedev.flow.data.sources

import kotlinx.serialization.Serializable

/** Built-in and user-installed music source kinds, ordered by default resolution priority. */
@Serializable
enum class SourceKind(
    val displayName: String,
    val defaultRank: Int,
    val canServeLossless: Boolean,
) {
    ADDON("HTTP Addon Plugin", 0, true),
    QOBUZ("Qobuz (User Auth)", 1, true),
    JELLYFIN("Jellyfin Server", 2, true),
    SUBSONIC("Subsonic / Navidrome", 3, true),
    WEBDAV("WebDAV Music Library", 4, true),
    JIOSAAVN("JioSaavn", 5, false),
    YOUTUBE_MUSIC("YouTube Music", 6, false),
    LOCAL_FILES("Local Files", 7, true),
}

/** Honest audio quality tiers — never label a lossy stream as lossless or hi-res. */
@Serializable
enum class AudioQualityTier(
    val label: String,
    val isLossless: Boolean,
) {
    UNKNOWN("Unknown", false),
    STANDARD("Standard", false),
    HIGH_QUALITY("High (Lossy)", false),
    LOSSLESS("Lossless", true),
    HI_RES_LOSSLESS("Hi-Res Lossless", true),
    DOLBY_ATMOS("Dolby Atmos", false),
}

@Serializable
data class SourceConfig(
    val id: String,
    val kind: SourceKind,
    val name: String,
    val baseUrl: String = "",
    val enabled: Boolean = true,
    val priority: Int = kind.defaultRank,
    val preferredQuality: String = "max",
    val version: String = "",
    val allowDownloads: Boolean = false,
    val authHeaderName: String = "",
    val userId: String = "",
    val username: String = "",
    val appId: String = "",
    val supportsLossless: Boolean = kind.canServeLossless,
    val lastProbeOk: Boolean? = null,
    val lastProbeMessage: String = "",
)

@Serializable
data class AddonManifest(
    val id: String = "",
    val name: String = "",
    val version: String = "",
    val description: String = "",
    val resources: List<String> = emptyList(),
    val allowDownloads: Boolean = false,
    val checkValidLossless: Boolean = false,
    val bitchordAuth: Boolean = false,
) {
    val isPlayable: Boolean
        get() = id.isNotBlank() && (resources.isEmpty() || resources.any { it.equals("search", ignoreCase = true) })
}

@Serializable
data class AddonTrack(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val duration: Int = 0,
    val artworkURL: String = "",
    val albumArtworkURL: String = "",
    val format: String = "",
    val audioQuality: String = "",
    val audioMode: String = "",
    val atmos: Boolean = false,
    val streamURL: String = "",
)

@Serializable
data class AddonSearchResponse(
    val tracks: List<AddonTrack> = emptyList(),
)

@Serializable
data class AddonStream(
    val url: String = "",
    val format: String = "",
    val quality: String = "",
    val streamQuality: String = "",
    val audioQuality: String = "",
    val codec: String = "",
    val fileCodec: String = "",
    val container: String = "",
    val containerFormat: String = "",
    val manifest: String = "none",
    val mediaType: String = "",
    val mimeType: String = "",
    val encrypted: Boolean = false,
    val sampleRate: Int = 0,
    val bitDepth: Int = 0,
    val bitrate: Int = 0,
    val audioMode: String = "",
    val error: String = "",
) {
    val effectiveCodec: String
        get() = codec.ifBlank { fileCodec }.ifBlank { format }.lowercase()

    val effectiveQualityLabel: String
        get() = streamQuality.ifBlank { audioQuality }.ifBlank { quality }

    val isLosslessContainerOrCodec: Boolean
        get() =
            effectiveCodec in LOSSLESS_TOKENS ||
                container.lowercase() in LOSSLESS_TOKENS ||
                containerFormat.lowercase() in LOSSLESS_TOKENS ||
                mimeType.lowercase().let { m -> LOSSLESS_MIME_SUBSTRINGS.any(m::contains) }

    companion object {
        private val LOSSLESS_TOKENS = setOf("flac", "alac", "wav", "pcm", "aiff", "aif", "wv", "ape", "dsf", "dff", "dsd")
        private val LOSSLESS_MIME_SUBSTRINGS = listOf("flac", "alac", "wav", "x-wav", "aiff", "dsd", "pcm")
    }
}

data class SourceSearchResult(
    val sourceId: String,
    val sourceName: String,
    val sourceKind: SourceKind,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Int,
    val artworkUrl: String,
    val advertisedQuality: AudioQualityTier,
    val directStreamUrl: String? = null,
) {
    val mediaId: String
        get() = SourceMediaIds.encode(sourceId, trackId)
}

data class ResolvedSourceStream(
    val sourceId: String,
    val sourceName: String,
    val url: String,
    val mimeType: String?,
    val codec: String,
    val container: String,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val qualityTier: AudioQualityTier,
    val manifestType: String,
    val allowDownloads: Boolean,
    val httpHeaders: Map<String, String> = emptyMap(),
)

/**
 * Encodes/decodes non-YouTube music track IDs as `yoink-src:<sourceId>:<trackId>` so
 * Media3MusicService and DownloadUtil route them directly to [SourceResolver] without
 * ever interfering with YouTube video or Flow IDs.
 */
object SourceMediaIds {
    const val PREFIX = "yoink-src:"

    fun isExternal(mediaId: String?): Boolean = mediaId?.startsWith(PREFIX) == true

    fun encode(
        sourceId: String,
        trackId: String,
    ): String = "$PREFIX$sourceId:$trackId"

    fun decode(mediaId: String?): Pair<String, String>? {
        if (mediaId == null || !mediaId.startsWith(PREFIX)) return null
        val rest = mediaId.removePrefix(PREFIX)
        val sep = rest.indexOf(':')
        if (sep <= 0 || sep >= rest.lastIndex) return null
        return rest.substring(0, sep) to rest.substring(sep + 1)
    }
}
