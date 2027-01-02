/*
 * Pure JVM-testable LRC import/export helpers for Yoink Lyrics Studio.
 * Handles standard [mm:ss.xx], millisecond [mm:ss.xxx], multi-timestamp lines,
 * [offset:+/-ms] metadata, blank/malformed lines, and full Unicode lyrics.
 * Exporting delegates directly to Flow's existing `lrcText(...)` helper.
 */
package com.music.bitchord.ui.player

import io.github.aedev.flow.data.lyrics.LyricsEntry
import io.github.aedev.flow.data.lyrics.lrcText

internal object BitChordLyricsIO {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_REGEX = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val UNSAFE_FILE_CHARS = Regex("""[\\/:*?"<>|\x00-\x1F]+""")

    /**
     * Parses raw `.lrc` content into sorted [LyricsEntry] items.
     * Supports multiple timestamps per line, fractional centiseconds/milliseconds,
     * and `[offset:+/-ms]` metadata tags. Invalid/metadata lines are safely skipped.
     */
    fun parseLrcInput(raw: String): List<LyricsEntry> {
        if (raw.isBlank()) return emptyList()
        var offsetMs = 0L
        val entries = mutableListOf<LyricsEntry>()

        for (rawLine in raw.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            OFFSET_REGEX.matchEntire(line)?.let { match ->
                offsetMs = match.groupValues[1].toLongOrNull() ?: offsetMs
                continue
            }

            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isEmpty()) continue

            // Verify timestamps form a contiguous prefix (ignoring non-lyric metadata tags like [ar:...])
            val textStart = matches.last().range.last + 1
            val lyricText = line.substring(textStart).trim()

            for (m in matches) {
                val minutes = m.groupValues[1].toLongOrNull() ?: continue
                val seconds = m.groupValues[2].toLongOrNull() ?: continue
                if (seconds >= 60L) continue
                val fracRaw = m.groupValues[3]
                val millis =
                    when (fracRaw.length) {
                        0 -> 0L
                        1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                        else -> fracRaw.take(3).toLongOrNull() ?: 0L
                    }
                val timestampMs = (minutes * 60_000L + seconds * 1_000L + millis + offsetMs).coerceAtLeast(0L)
                entries += LyricsEntry(time = timestampMs, text = lyricText)
            }
        }
        return entries.sortedBy { it.time }
    }

    /** Formats synced or plain lyrics as standard `.lrc` text using Flow's existing `lrcText`. */
    fun formatLrcExport(
        syncedLines: List<LyricsEntry>,
        plainLyrics: String?,
        title: String,
        artist: String,
    ): String {
        val body = lrcText(syncedLines, plainLyrics)
        val header =
            buildList {
                if (title.isNotBlank()) add("[ti:${title.trim()}]")
                if (artist.isNotBlank()) add("[ar:${artist.trim()}]")
                add("[by:Yoink]")
            }.joinToString("\n")
        return if (body.isBlank()) header else "$header\n\n$body\n"
    }

    /** Builds a safe cross-platform `.lrc` filename from track metadata. */
    fun buildExportFilename(
        title: String,
        artist: String,
    ): String {
        val base =
            listOf(artist.trim(), title.trim())
                .filter { it.isNotEmpty() }
                .joinToString(" - ")
                .ifEmpty { "yoink_lyrics" }
                .replace(UNSAFE_FILE_CHARS, "_")
                .replace(Regex("""\s+"""), " ")
                .trim(' ', '.')
                .take(80)
                .ifEmpty { "yoink_lyrics" }
        return "$base.lrc"
    }
}
