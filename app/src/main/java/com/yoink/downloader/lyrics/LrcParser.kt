package com.yoink.downloader.lyrics

data class LyricLine(
    val timestampMs: Long,
    val text: String,
)

data class ParsedLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val offsetMs: Long = 0L,
    val plainText: String = "",
    val artist: String? = null,
    val title: String? = null,
) {
    /**
     * Binary search for the active lyric line matching playbackMs + offsetMs.
     */
    fun activeIndex(playbackMs: Long, extraOffsetMs: Long = 0L): Int {
        if (!isSynced || lines.isEmpty()) return -1
        val adjusted = playbackMs + offsetMs + extraOffsetMs
        if (adjusted < lines.first().timestampMs) return -1
        var lo = 0
        var hi = lines.lastIndex
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timestampMs <= adjusted) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }
}

/**
 * Reliable LRC / Enhanced LRC / Plain-Text parser.
 * Handles multiple timestamps per line, [offset:+/-ms], metadata tags,
 * missing/invalid timestamps, empty lines, and Unicode/multi-language text.
 */
object LrcParser {

    private val TIMESTAMP_RE = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val ENHANCED_WORD_RE = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
    private val OFFSET_RE = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val TITLE_RE = Regex("""^\[ti:\s*(.*?)\s*]$""", RegexOption.IGNORE_CASE)
    private val ARTIST_RE = Regex("""^\[ar:\s*(.*?)\s*]$""", RegexOption.IGNORE_CASE)

    fun parse(rawInput: String?): ParsedLyrics {
        if (rawInput.isNullOrBlank()) {
            return ParsedLyrics(lines = emptyList(), isSynced = false)
        }

        val syncedLines = mutableListOf<LyricLine>()
        val plainLines = mutableListOf<String>()
        var offsetMs = 0L
        var artist: String? = null
        var title: String? = null

        rawInput.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            OFFSET_RE.matchEntire(trimmed)?.let {
                offsetMs = it.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }
            TITLE_RE.matchEntire(trimmed)?.let {
                title = it.groupValues[1].takeIf { s -> s.isNotBlank() }
                return@forEach
            }
            ARTIST_RE.matchEntire(trimmed)?.let {
                artist = it.groupValues[1].takeIf { s -> s.isNotBlank() }
                return@forEach
            }

            val matches = TIMESTAMP_RE.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val content = trimmed
                    .replace(TIMESTAMP_RE, "")
                    .replace(ENHANCED_WORD_RE, "")
                    .trim()
                if (content.isNotEmpty()) {
                    matches.forEach { m ->
                        val minutes = m.groupValues[1].toLongOrNull() ?: 0L
                        val seconds = m.groupValues[2].toLongOrNull() ?: 0L
                        val fracRaw = m.groupValues[3]
                        val millis = when (fracRaw.length) {
                            0 -> 0L
                            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                            else -> fracRaw.take(3).toLongOrNull() ?: 0L
                        }
                        if (seconds in 0..59) {
                            syncedLines.add(LyricLine(minutes * 60_000L + seconds * 1_000L + millis, content))
                        }
                    }
                    plainLines.add(content)
                }
            } else if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                plainLines.add(trimmed)
            }
        }

        return if (syncedLines.isNotEmpty()) {
            ParsedLyrics(
                lines = syncedLines.sortedBy { it.timestampMs },
                isSynced = true,
                offsetMs = offsetMs,
                plainText = plainLines.joinToString("\n"),
                artist = artist,
                title = title,
            )
        } else {
            val fallbackLines = plainLines.mapIndexed { idx, txt ->
                LyricLine(idx.toLong(), txt)
            }
            ParsedLyrics(
                lines = fallbackLines,
                isSynced = false,
                offsetMs = 0L,
                plainText = plainLines.joinToString("\n"),
                artist = artist,
                title = title,
            )
        }
    }
}
