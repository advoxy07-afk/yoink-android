package io.github.aedev.flow.player.audio.fidelity

import io.github.aedev.flow.data.sources.AudioQualityTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFidelityTest {
    @Test
    fun `reports hi-res flac honestly without claiming bit-perfect when usb dac driver is absent`() {
        val report =
            AudioFidelityEvaluator.evaluate(
                AudioSignalSnapshot(
                    sourceName = "My HiFi Addon",
                    mimeType = "audio/flac",
                    sampleRateHz = 96_000,
                    bitDepth = 24,
                    channelCount = 2,
                    outputDeviceName = "USB Audio DAC",
                    outputDeviceIsUsbDac = true,
                    hasExclusiveUsbDacDriver = false,
                ),
            )
        assertEquals(AudioQualityTier.HI_RES_LOSSLESS, report.tier)
        assertEquals("Hi-Res · 24-bit / 96 kHz", report.badgeLabel)
        assertFalse(report.isVerifiedBitPerfect)
        assertTrue(report.blockers.any { it.contains("AudioFlinger") })
    }

    @Test
    fun `never marks lossy opus stream as lossless`() {
        val report =
            AudioFidelityEvaluator.evaluate(
                AudioSignalSnapshot(
                    sourceName = "YouTube Music",
                    mimeType = "audio/opus",
                    containerMimeType = "audio/webm",
                    sampleRateHz = 48_000,
                    bitrateBps = 132_000,
                    channelCount = 2,
                    eqOrDspActive = true,
                    outputDeviceIsBluetooth = true,
                ),
            )
        assertEquals(AudioQualityTier.STANDARD, report.tier)
        assertFalse(report.tier.isLossless)
        assertFalse(report.isVerifiedBitPerfect)
        assertTrue(report.blockers.any { it.contains("lossy") })
        assertTrue(report.blockers.any { it.contains("Equalizer") })
        assertTrue(report.blockers.any { it.contains("Bluetooth") })
    }

    @Test
    fun `marks bit-perfect only when every single requirement is satisfied`() {
        val report =
            AudioFidelityEvaluator.evaluate(
                AudioSignalSnapshot(
                    sourceName = "Local FLAC",
                    mimeType = "audio/flac",
                    sampleRateHz = 44_100,
                    bitDepth = 16,
                    channelCount = 2,
                    eqOrDspActive = false,
                    playbackSpeedChanged = false,
                    outputDeviceIsBluetooth = false,
                    outputDeviceIsUsbDac = true,
                    hasExclusiveUsbDacDriver = true,
                ),
            )
        assertEquals(AudioQualityTier.LOSSLESS, report.tier)
        assertTrue(report.isVerifiedBitPerfect)
        assertTrue(report.blockers.isEmpty())
    }
}
