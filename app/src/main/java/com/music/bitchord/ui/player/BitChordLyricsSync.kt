/*
 * Pure synchronization, interpolation, and formatting helpers for Yoink's
 * native BitChord synchronized lyrics panel. Zero Compose/Android imports so
 * every edge case can be unit tested directly on the JVM.
 */
package com.music.bitchord.ui.player

import io.github.aedev.flow.data.lyrics.LyricsEntry
import java.util.Locale
import kotlin.math.abs

internal object BitChordLyricsSync {
    const val SEEK_JUMP_THRESHOLD_MS: Long = 1_500L
    const val MANUAL_SCROLL_GRACE_MS: Long = 3_500L
    const val OFFSET_STEP_FINE_MS: Long = 100L
    const val OFFSET_STEP_COARSE_MS: Long = 500L

    /**
     * Smoothly computes how far playback has progressed through a single word
     * timestamp window (`0f` before [wordStartMs], `1f` at or after [wordEndMs]).
     * Falls back cleanly to binary state when duration is missing or invalid.
     */
    fun wordFillFraction(
        positionMs: Long,
        wordStartMs: Long,
        wordEndMs: Long,
    ): Float {
        if (positionMs < wordStartMs) return 0f
        if (wordEndMs <= wordStartMs) return 1f
        if (positionMs >= wordEndMs) return 1f
        return ((positionMs - wordStartMs).toFloat() / (wordEndMs - wordStartMs).toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Determines whether a jump between two consecutive effective positions
     * represents an intentional seek or skip rather than normal forward playback.
     */
    fun isSeekJump(
        previousPosMs: Long,
        currentPosMs: Long,
        thresholdMs: Long = SEEK_JUMP_THRESHOLD_MS,
    ): Boolean = abs(currentPosMs - previousPosMs) >= thresholdMs

    /**
     * Decides if the lyrics list should auto-scroll to [activeIndex].
     */
    fun shouldScrollToActive(
        activeIndex: Int,
        lastScrolledIndex: Int,
        lineCount: Int,
        userBrowsing: Boolean,
        autoScrollEnabled: Boolean,
    ): Boolean {
        if (!autoScrollEnabled || userBrowsing) return false
        if (lineCount <= 0 || activeIndex < 0 || activeIndex >= lineCount) return false
        return activeIndex != lastScrolledIndex
    }

    /**
     * Maps an active lyric index to the item index placed at the top of the
     * viewport so the active line sits comfortably near upper-middle.
     */
    fun scrollTargetIndex(activeIndex: Int): Int = (activeIndex - 1).coerceAtLeast(0)

    /**
     * Extracts readable non-blank lines from unsynced plain lyrics text.
     */
    fun splitPlainLyrics(plainLyrics: String?): List<String> =
        plainLyrics
            ?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toList()
            .orEmpty()

    /**
     * Formats the sync offset in seconds (e.g. `0.0s`, `+0.2s`, `-0.5s`).
     */
    fun formatOffsetLabel(offsetMs: Long): String {
        val seconds = offsetMs / 1000.0
        return when {
            offsetMs > 0L -> String.format(Locale.US, "+%.1fs", seconds)
            offsetMs < 0L -> String.format(Locale.US, "%.1fs", seconds)
            else -> "0.0s"
        }
    }

    /**
     * Builds clean plain-text lyrics payload suitable for Android `ACTION_SEND`.
     */
    fun formatShareLyricsText(
        title: String,
        artist: String,
        lines: List<LyricsEntry>,
        plainLyrics: String?,
        maxLines: Int = 40,
    ): String {
        val bodyLines =
            when {
                lines.isNotEmpty() -> lines.mapNotNull { it.text.trim().takeIf(String::isNotEmpty) }
                else -> splitPlainLyrics(plainLyrics)
            }.take(maxLines.coerceAtLeast(1))

        val header =
            buildString {
                append(title.trim().ifEmpty { "Unknown Track" })
                val trimmedArtist = artist.trim()
                if (trimmedArtist.isNotEmpty()) {
                    append(" — ")
                    append(trimmedArtist)
                }
            }
        if (bodyLines.isEmpty()) return header
        return buildString {
            appendLine(header)
            appendLine()
            bodyLines.forEach { appendLine(it) }
            appendLine()
            append("Shared from Yoink")
        }
    }
}
