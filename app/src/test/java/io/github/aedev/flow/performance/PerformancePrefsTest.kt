package io.github.aedev.flow.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformancePrefsTest {
    private val modes120 =
        listOf(
            DisplayModeSpec(modeId = 1, widthPx = 1080, heightPx = 2400, refreshRateHz = 60.0f),
            DisplayModeSpec(modeId = 2, widthPx = 1080, heightPx = 2400, refreshRateHz = 90.0f),
            DisplayModeSpec(modeId = 3, widthPx = 1080, heightPx = 2400, refreshRateHz = 119.88f),
            DisplayModeSpec(modeId = 4, widthPx = 720, heightPx = 1600, refreshRateHz = 60.0f),
        )

    private val modes60Only =
        listOf(
            DisplayModeSpec(modeId = 1, widthPx = 1080, heightPx = 2340, refreshRateHz = 60.0f),
        )

    @Test
    fun autoReturnsNullToAvoidUnnecessaryModeSwitching() {
        assertNull(PerformanceMath.pickBestDisplayMode(modes120, RefreshRateTarget.AUTO, 1080, 2400))
    }

    @Test
    fun pickBestDisplayModeMatchesResolutionAndTolerance() {
        val picked120 = PerformanceMath.pickBestDisplayMode(modes120, RefreshRateTarget.HZ_120, 1080, 2400)
        assertEquals(3, picked120?.modeId)

        val picked90 = PerformanceMath.pickBestDisplayMode(modes120, RefreshRateTarget.HZ_90, 1080, 2400)
        assertEquals(2, picked90?.modeId)

        val picked60 = PerformanceMath.pickBestDisplayMode(modes120, RefreshRateTarget.HZ_60, 1080, 2400)
        assertEquals(1, picked60?.modeId)
    }

    @Test
    fun unsupportedHighRefreshFallsBackGracefully() {
        assertFalse(PerformanceMath.isRefreshRateSupported(modes60Only, RefreshRateTarget.HZ_120, 1080, 2340))
        assertTrue(PerformanceMath.isRefreshRateSupported(modes60Only, RefreshRateTarget.HZ_60, 1080, 2340))
        assertTrue(PerformanceMath.isRefreshRateSupported(modes60Only, RefreshRateTarget.AUTO, 1080, 2340))

        val fallback = PerformanceMath.pickBestDisplayMode(modes60Only, RefreshRateTarget.HZ_120, 1080, 2340)
        assertEquals(1, fallback?.modeId)
        assertNull(PerformanceMath.pickBestDisplayMode(emptyList(), RefreshRateTarget.HZ_120, 1080, 2340))
    }

    @Test
    fun frameBudgetAndP95HandleEdgeCases() {
        assertEquals(16.666f, PerformanceMath.frameBudgetMs(60f), 0.01f)
        assertEquals(8.333f, PerformanceMath.frameBudgetMs(120f), 0.01f)
        assertEquals(16.666f, PerformanceMath.frameBudgetMs(Float.NaN), 0.01f)

        assertEquals(0f, PerformanceMath.percentile95Ms(emptyList()), 0.0001f)
        val samples = (1..20).map { it.toFloat() }
        assertEquals(19f, PerformanceMath.percentile95Ms(samples), 0.0001f)
    }

    @Test
    fun jankPercentGuardsZeroFrames() {
        assertEquals(0f, FrameDiagnosticsSnapshot(totalFrames = 0L, jankyFrames = 0L).jankPercent, 0.0001f)
        assertEquals(5f, FrameDiagnosticsSnapshot(totalFrames = 100L, jankyFrames = 5L).jankPercent, 0.0001f)
    }
}
