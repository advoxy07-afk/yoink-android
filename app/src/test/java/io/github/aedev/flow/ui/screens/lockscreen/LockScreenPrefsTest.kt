package io.github.aedev.flow.ui.screens.lockscreen

import io.github.aedev.flow.data.lyrics.LyricsEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LockScreenPrefsTest {
    @Test
    fun clampBackgroundDarknessHandlesBoundsAndNonFinite() {
        assertEquals(LockScreenLogic.MIN_DARKNESS, LockScreenLogic.clampBackgroundDarkness(-1f), 0.0001f)
        assertEquals(LockScreenLogic.MAX_DARKNESS, LockScreenLogic.clampBackgroundDarkness(2.5f), 0.0001f)
        assertEquals(LockScreenLogic.DEFAULT_DARKNESS, LockScreenLogic.clampBackgroundDarkness(Float.NaN), 0.0001f)
        assertEquals(LockScreenLogic.DEFAULT_DARKNESS, LockScreenLogic.clampBackgroundDarkness(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(0.45f, LockScreenLogic.clampBackgroundDarkness(0.45f), 0.0001f)
    }

    @Test
    fun clampArtworkSaturationHandlesBoundsAndNonFinite() {
        assertEquals(LockScreenLogic.MIN_SATURATION, LockScreenLogic.clampArtworkSaturation(-0.5f), 0.0001f)
        assertEquals(LockScreenLogic.MAX_SATURATION, LockScreenLogic.clampArtworkSaturation(3.0f), 0.0001f)
        assertEquals(LockScreenLogic.DEFAULT_SATURATION, LockScreenLogic.clampArtworkSaturation(Float.NaN), 0.0001f)
        assertEquals(LockScreenLogic.DEFAULT_SATURATION, LockScreenLogic.clampArtworkSaturation(Float.NEGATIVE_INFINITY), 0.0001f)
        assertEquals(1.2f, LockScreenLogic.clampArtworkSaturation(1.2f), 0.0001f)
    }

    @Test
    fun shouldArmLauncherMatchesAllStates() {
        assertFalse(LockScreenLogic.shouldArmLauncher(enabled = false, isPlaying = true, showWhilePaused = true, hasTrack = true))
        assertTrue(LockScreenLogic.shouldArmLauncher(enabled = true, isPlaying = true, showWhilePaused = false, hasTrack = false))
        assertTrue(LockScreenLogic.shouldArmLauncher(enabled = true, isPlaying = false, showWhilePaused = true, hasTrack = true))
        assertFalse(LockScreenLogic.shouldArmLauncher(enabled = true, isPlaying = false, showWhilePaused = true, hasTrack = false))
        assertFalse(LockScreenLogic.shouldArmLauncher(enabled = true, isPlaying = false, showWhilePaused = false, hasTrack = true))
    }

    @Test
    fun reducedMotionAndAnimatedArtworkRules() {
        assertFalse(LockScreenLogic.effectiveReducedMotion(userReduced = false, batterySaverActive = false))
        assertTrue(LockScreenLogic.effectiveReducedMotion(userReduced = true, batterySaverActive = false))
        assertTrue(LockScreenLogic.effectiveReducedMotion(userReduced = false, batterySaverActive = true))

        assertTrue(LockScreenLogic.shouldPlayAnimatedArtwork(settingEnabled = true, ambientDisplay = false, reducedMotion = false))
        assertFalse(LockScreenLogic.shouldPlayAnimatedArtwork(settingEnabled = false, ambientDisplay = false, reducedMotion = false))
        assertFalse(LockScreenLogic.shouldPlayAnimatedArtwork(settingEnabled = true, ambientDisplay = true, reducedMotion = false))
        assertFalse(LockScreenLogic.shouldPlayAnimatedArtwork(settingEnabled = true, ambientDisplay = false, reducedMotion = true))
    }

    @Test
    fun artworkAspectRatioSwitchesBetweenTallAndSquare() {
        assertEquals(0.75f, LockScreenLogic.artworkAspectRatio(tallArtwork = true), 0.0001f)
        assertEquals(1.0f, LockScreenLogic.artworkAspectRatio(tallArtwork = false), 0.0001f)
    }

    @Test
    fun activeLyricIndexRespectsTimestampsAndOffset() {
        val lines =
            listOf(
                LyricsEntry(time = 1_000L, text = "First"),
                LyricsEntry(time = 4_000L, text = "Second"),
                LyricsEntry(time = 9_000L, text = "Third"),
            )
        assertEquals(-1, LockScreenLogic.activeLyricIndex(emptyList(), 5_000L, 0L))
        assertEquals(-1, LockScreenLogic.activeLyricIndex(lines, 500L, 0L))
        assertEquals(0, LockScreenLogic.activeLyricIndex(lines, 1_000L, 0L))
        assertEquals(0, LockScreenLogic.activeLyricIndex(lines, 3_999L, 0L))
        assertEquals(1, LockScreenLogic.activeLyricIndex(lines, 4_000L, 0L))
        assertEquals(2, LockScreenLogic.activeLyricIndex(lines, 15_000L, 0L))
        // Offset shifts effective lookup position
        assertEquals(0, LockScreenLogic.activeLyricIndex(lines, 4_500L, 1_000L))
        assertEquals(2, LockScreenLogic.activeLyricIndex(lines, 8_500L, -1_000L))
    }

    @Test
    fun formatClockTimeHandles12And24HourEdgeCases() {
        assertEquals("00:05", LockScreenLogic.formatClockTime(0, 5, is24Hour = true, locale = Locale.US))
        assertEquals("12:05", LockScreenLogic.formatClockTime(0, 5, is24Hour = false, locale = Locale.US))
        assertEquals("12:30", LockScreenLogic.formatClockTime(12, 30, is24Hour = false, locale = Locale.US))
        assertEquals("9:29", LockScreenLogic.formatClockTime(21, 29, is24Hour = false, locale = Locale.US))
        assertEquals("21:29", LockScreenLogic.formatClockTime(21, 29, is24Hour = true, locale = Locale.US))
        assertEquals("9:00", LockScreenLogic.formatClockTime(9, -5, is24Hour = false, locale = Locale.US))
        assertEquals("9:59", LockScreenLogic.formatClockTime(9, 99, is24Hour = false, locale = Locale.US))
    }

    @Test
    fun transitionDurationDisablesWhenAutoOffOrReduced() {
        assertEquals(520, LockScreenLogic.clampTransitionDurationMs(autoTransitions = true, reducedMotion = false))
        assertEquals(0, LockScreenLogic.clampTransitionDurationMs(autoTransitions = false, reducedMotion = false))
        assertEquals(0, LockScreenLogic.clampTransitionDurationMs(autoTransitions = true, reducedMotion = true))
    }
}
