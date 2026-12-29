/*
 * Pure-Kotlin monotonic frame-driven lyric playhead inspired by ReChord's LyricClock (GPL-3.0).
 * Eliminates 1 Hz stepping so synchronized lyrics and Poster highlights glide smoothly.
 */
package io.github.aedev.flow.ui.components.musicplayer.rechord

import io.github.aedev.flow.data.lyrics.LyricsEntry
import kotlin.math.abs

class ReChordLyricClock {
    private var anchorPosMs: Long = 0L
    private var anchorNanos: Long = 0L
    private var lastReportedMs: Long = 0L
    private var isPlaying: Boolean = false
    private var rate: Float = 1.0f

    fun sync(
        reportedPositionMs: Long,
        playing: Boolean,
        playbackRate: Float = 1.0f,
        nowNanos: Long = System.nanoTime(),
        discontinuity: Boolean = false,
    ) {
        rate = playbackRate.coerceIn(0.5f, 2.5f)
        val clamped = reportedPositionMs.coerceAtLeast(0L)
        if (discontinuity || abs(clamped - lastReportedMs) > 1_200L || !playing) {
            anchorPosMs = clamped
            anchorNanos = nowNanos
            lastReportedMs = clamped
            isPlaying = playing
            return
        }
        val extrapolated = currentMs(nowNanos)
        // Never drift backward on minor player polling jitter.
        if (clamped >= extrapolated - 120L) {
            anchorPosMs = maxOf(clamped, extrapolated)
            anchorNanos = nowNanos
        }
        lastReportedMs = clamped
        isPlaying = playing
    }

    fun currentMs(nowNanos: Long = System.nanoTime()): Long {
        if (!isPlaying || anchorNanos == 0L) return anchorPosMs
        val elapsedMs = (nowNanos - anchorNanos).coerceAtLeast(0L) / 1_000_000L
        return anchorPosMs + (elapsedMs * rate).toLong()
    }
}

/**
 * Pure helper to binary-search the active lyric line index given playback position + sync offset.
 */
fun findActiveLyricIndex(
    lines: List<LyricsEntry>,
    positionMs: Long,
    offsetMs: Long = 0L,
): Int {
    if (lines.isEmpty()) return -1
    val adjusted = positionMs + offsetMs
    if (adjusted < lines.first().time) return -1
    var lo = 0
    var hi = lines.lastIndex
    var ans = 0
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (lines[mid].time <= adjusted) {
            ans = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return ans
}
