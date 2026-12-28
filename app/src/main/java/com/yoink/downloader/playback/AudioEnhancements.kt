/*
 * Native Android AudioEffect equalizer, bass boost, virtualizer, and loudness manager.
 * Presets inspired by ReChord's EqualizerPreset (GPL-3.0).
 */
package com.yoink.downloader.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer

data class EqPreset(
    val name: String,
    val bandsMb: List<Int>, // 5 normalized bands in millibels (-1000..1000 approx)
)

object EqPresets {
    val ALL: List<EqPreset> = listOf(
        EqPreset("Flat", listOf(0, 0, 0, 0, 0)),
        EqPreset("Acoustic", listOf(300, 150, 50, 200, 250)),
        EqPreset("Bass Boost", listOf(650, 400, 0, 0, 0)),
        EqPreset("Vocal", listOf(-200, 100, 450, 300, 0)),
        EqPreset("Treble Boost", listOf(0, 0, 100, 400, 600)),
        EqPreset("Electronic", listOf(500, 250, -100, 250, 450)),
        EqPreset("Rock", listOf(450, 200, -150, 250, 450)),
        EqPreset("Hip-Hop", listOf(600, 350, -100, 100, 250)),
        EqPreset("Jazz", listOf(300, 100, -150, 150, 350)),
        EqPreset("Classical", listOf(350, 150, -100, 200, 400)),
        EqPreset("Late Night", listOf(250, 50, 0, 150, -150)),
    )

    fun parseBands(csv: String): List<Int> {
        val parsed = csv.split(",").mapNotNull { it.trim().toIntOrNull() }
        return if (parsed.size >= 5) parsed.take(5) else listOf(0, 0, 0, 0, 0)
    }

    fun formatBands(bands: List<Int>): String = bands.joinToString(",")
}

data class AudioEnhancementState(
    val enabled: Boolean = false,
    val presetName: String = "Flat",
    val bandsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val bassBoost: Int = 0,     // 0..1000
    val virtualizer: Int = 0,   // 0..1000
    val loudnessGainMb: Int = 0, // 0..1200
    val attachedSessionId: Int = 0,
    val supported: Boolean = true,
)

/**
 * Safely attaches Android AudioEffects to ExoPlayer's audioSessionId.
 * Fails gracefully on emulators/devices where OEM effects aren't available.
 */
class AudioEnhancementManager {
    private var sessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var currentState = AudioEnhancementState()

    fun attach(newSessionId: Int) {
        if (newSessionId == 0 || newSessionId == sessionId) return
        release()
        sessionId = newSessionId
        runCatching { equalizer = Equalizer(0, sessionId) }
        runCatching { bassBoost = BassBoost(0, sessionId) }
        runCatching { virtualizer = Virtualizer(0, sessionId) }
        runCatching { loudness = LoudnessEnhancer(sessionId) }
        apply(currentState)
    }

    fun apply(state: AudioEnhancementState) {
        currentState = state.copy(attachedSessionId = sessionId)
        val enabled = state.enabled

        runCatching {
            equalizer?.let { eq ->
                eq.enabled = enabled
                val count = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minLvl = range.getOrNull(0)?.toInt() ?: -1500
                val maxLvl = range.getOrNull(1)?.toInt() ?: 1500
                for (i in 0 until count) {
                    val normIdx = ((i.toFloat() / (count - 1).coerceAtLeast(1)) * (state.bandsMb.lastIndex))
                        .toInt().coerceIn(0, state.bandsMb.lastIndex)
                    val target = state.bandsMb[normIdx].coerceIn(minLvl, maxLvl).toShort()
                    eq.setBandLevel(i.toShort(), target)
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = enabled && state.bassBoost > 0
                if (bb.strengthSupported) {
                    bb.setStrength(state.bassBoost.coerceIn(0, 1000).toShort())
                }
            }
        }
        runCatching {
            virtualizer?.let { v ->
                v.enabled = enabled && state.virtualizer > 0
                if (v.strengthSupported) {
                    v.setStrength(state.virtualizer.coerceIn(0, 1000).toShort())
                }
            }
        }
        runCatching {
            loudness?.let { ln ->
                ln.enabled = enabled && state.loudnessGainMb > 0
                ln.setTargetGain(state.loudnessGainMb.coerceIn(0, 1200))
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudness = null
        sessionId = 0
    }
}
