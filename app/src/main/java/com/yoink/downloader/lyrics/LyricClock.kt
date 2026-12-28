/*
 * Monotonic frame-driven lyric playhead inspired by ReChord's LyricClock (GPL-3.0).
 * Eliminates jumpy 300ms ticker stepping for smooth karaoke highlighting.
 */
package com.yoink.downloader.lyrics

class LyricClock {
    private var lastAnchorPosMs: Long = 0L
    private var lastAnchorNano: Long = 0L
    private var lastReportedPosMs: Long = 0L
    private var isPlaying: Boolean = false
    private var playbackRate: Float = 1.0f

    fun sync(
        reportedPositionMs: Long,
        playing: Boolean,
        rate: Float = 1.0f,
        nowNano: Long = System.nanoTime(),
        forceReset: Boolean = false,
    ) {
        playbackRate = rate.coerceIn(0.5f, 2.5f)
        val deltaJump = kotlin.math.abs(reportedPositionMs - lastReportedPosMs)
        if (forceReset || deltaJump > 1_200L || !playing) {
            lastAnchorPosMs = reportedPositionMs.coerceAtLeast(0L)
            lastAnchorNano = nowNano
            lastReportedPosMs = lastAnchorPosMs
            isPlaying = playing
            return
        }
        // Keep playhead monotonic during normal forward playback
        val extrapolated = currentMs(nowNano)
        if (reportedPositionMs >= extrapolated - 120L) {
            lastAnchorPosMs = reportedPositionMs.coerceAtLeast(extrapolated)
            lastAnchorNano = nowNano
        }
        lastReportedPosMs = reportedPositionMs
        isPlaying = playing
    }

    fun currentMs(nowNano: Long = System.nanoTime()): Long {
        if (!isPlaying || lastAnchorNano == 0L) return lastAnchorPosMs
        val dtMs = ((nowNano - lastAnchorNano).coerceAtLeast(0L) / 1_000_000L)
        return lastAnchorPosMs + (dtMs * playbackRate).toLong()
    }
}
