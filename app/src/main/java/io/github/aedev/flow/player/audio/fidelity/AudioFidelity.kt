/*
 * Honest real-time audio fidelity & signal-path inspector for Yoink.
 *
 * Reads the actually selected Media3 audio track Format, active DSP/EQ processing state,
 * audio offload state, and active Android output device type. Never labels a lossy stream
 * as lossless, and never claims bit-perfect output unless every condition is actually verified
 * (direct USB/exclusive DAC path is NOT bundled in Yoink's standard Media3 build).
 */
package io.github.aedev.flow.player.audio.fidelity

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import io.github.aedev.flow.data.sources.AudioQualityTier

/** Pure value snapshot of the currently playing audio stream and Android signal path. */
data class AudioSignalSnapshot(
    val sourceName: String = "YouTube Music",
    val mimeType: String? = null,
    val codecs: String? = null,
    val containerMimeType: String? = null,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val bitrateBps: Int = 0,
    val channelCount: Int = 0,
    val eqOrDspActive: Boolean = false,
    val playbackSpeedChanged: Boolean = false,
    val offloadAllowed: Boolean = false,
    val outputDeviceName: String = "Device Speaker",
    val outputDeviceIsUsbDac: Boolean = false,
    val outputDeviceIsBluetooth: Boolean = false,
    val hasExclusiveUsbDacDriver: Boolean = false,
    val ffmpegDecoderAvailable: Boolean = false,
    val replayGainDb: Float? = null,
)

/** Honest evaluated report shown in the Now Playing quality pill and signal-path sheet. */
data class AudioFidelityReport(
    val tier: AudioQualityTier,
    val badgeLabel: String,
    val codecLabel: String,
    val containerLabel: String,
    val sampleRateLabel: String,
    val bitDepthLabel: String,
    val bitrateLabel: String,
    val channelLabel: String,
    val outputDeviceName: String,
    val sourceName: String,
    val ffmpegDecoderAvailable: Boolean,
    val replayGainLabel: String,
    val isVerifiedBitPerfect: Boolean,
    val bitPerfectVerdict: String,
    val blockers: List<String>,
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object AudioFidelityEvaluator {
    private val LOSSLESS_TOKENS = setOf("flac", "alac", "wav", "pcm", "aiff", "aif", "wv", "ape", "dsf", "dff", "dsd")

    fun evaluate(snapshot: AudioSignalSnapshot): AudioFidelityReport {
        val rawMime = snapshot.mimeType.orEmpty().lowercase()
        val rawCodec = snapshot.codecs.orEmpty().lowercase()
        val rawContainer = snapshot.containerMimeType.orEmpty().lowercase()

        val codecLabel = resolveCodecLabel(rawMime, rawCodec)
        val containerLabel = resolveContainerLabel(rawContainer, rawMime)
        val isAtmos = rawMime.contains("eac3-joc") || rawCodec.contains("ec+3") || rawCodec.contains("joc")
        val isLossless =
            !isAtmos && (
                rawMime.contains("flac") ||
                    rawMime.contains("alac") ||
                    rawMime.contains("x-wav") ||
                    rawMime.contains("wav") ||
                    rawMime.contains("pcm") ||
                    rawMime.contains("raw") ||
                    rawMime.contains("aiff") ||
                    rawMime.contains("dsd") ||
                    rawCodec.substringBefore('.').trim() in LOSSLESS_TOKENS
            )

        val effectiveBitDepth = snapshot.bitDepth.takeIf { it > 0 } ?: 0
        val effectiveRate = snapshot.sampleRateHz.takeIf { it > 0 } ?: 0
        val bitrateKbps = if (snapshot.bitrateBps > 0) snapshot.bitrateBps / 1000 else 0

        val tier =
            when {
                isAtmos -> AudioQualityTier.DOLBY_ATMOS
                isLossless && (effectiveBitDepth > 16 || effectiveRate > 48_000) -> AudioQualityTier.HI_RES_LOSSLESS
                isLossless -> AudioQualityTier.LOSSLESS
                bitrateKbps >= 256 -> AudioQualityTier.HIGH_QUALITY
                bitrateKbps > 0 || rawMime.isNotBlank() || rawCodec.isNotBlank() -> AudioQualityTier.STANDARD
                else -> AudioQualityTier.UNKNOWN
            }

        val badgeLabel =
            when (tier) {
                AudioQualityTier.HI_RES_LOSSLESS ->
                    if (effectiveBitDepth > 0 && effectiveRate > 0) {
                        "Hi-Res · $effectiveBitDepth-bit / ${formatSampleRate(effectiveRate)}"
                    } else {
                        "Hi-Res Lossless"
                    }
                AudioQualityTier.LOSSLESS ->
                    if (effectiveBitDepth > 0 && effectiveRate > 0) {
                        "Lossless · $effectiveBitDepth-bit / ${formatSampleRate(effectiveRate)}"
                    } else {
                        "Lossless"
                    }
                AudioQualityTier.DOLBY_ATMOS -> "Dolby Atmos"
                AudioQualityTier.HIGH_QUALITY -> if (bitrateKbps > 0) "$codecLabel · ${bitrateKbps} kbps" else "High Quality"
                AudioQualityTier.STANDARD -> if (bitrateKbps > 0) "$codecLabel · ${bitrateKbps} kbps" else codecLabel.ifBlank { "Standard" }
                AudioQualityTier.UNKNOWN -> "Detecting…"
            }

        val blockers = mutableListOf<String>()
        if (!isLossless) {
            blockers.add("Source stream is lossy ($codecLabel).")
        }
        if (snapshot.eqOrDspActive) {
            blockers.add("Equalizer / DSP processing is modifying the audio signal.")
        }
        if (snapshot.playbackSpeedChanged) {
            blockers.add("Playback speed or pitch adjustment is active.")
        }
        if (snapshot.outputDeviceIsBluetooth) {
            blockers.add("Output is routed over Bluetooth (lossy wireless transport).")
        }
        if (!snapshot.hasExclusiveUsbDacDriver) {
            blockers.add("Audio passes through Android AudioFlinger mixer (no exclusive USB DAC driver bundled).")
        }

        val verifiedBitPerfect =
            isLossless &&
                !snapshot.eqOrDspActive &&
                !snapshot.playbackSpeedChanged &&
                !snapshot.outputDeviceIsBluetooth &&
                snapshot.outputDeviceIsUsbDac &&
                snapshot.hasExclusiveUsbDacDriver

        val verdict =
            if (verifiedBitPerfect) {
                "Verified bit-perfect output"
            } else {
                "Not bit-perfect — standard Android audio path"
            }

        val rgLabel =
            snapshot.replayGainDb?.let {
                String.format(java.util.Locale.US, "%+.1f dB", it)
            } ?: "Off"

        return AudioFidelityReport(
            tier = tier,
            badgeLabel = badgeLabel,
            codecLabel = codecLabel.ifBlank { "Unknown" },
            containerLabel = containerLabel.ifBlank { "Stream" },
            sampleRateLabel = if (effectiveRate > 0) formatSampleRate(effectiveRate) else "Unknown",
            bitDepthLabel = if (effectiveBitDepth > 0) "$effectiveBitDepth-bit" else if (isLossless) "Unknown" else "Lossy (float)",
            bitrateLabel = if (bitrateKbps > 0) "$bitrateKbps kbps" else "Variable / Unknown",
            channelLabel =
                when (snapshot.channelCount) {
                    1 -> "Mono (1.0)"
                    2 -> "Stereo (2.0)"
                    6 -> "5.1 Surround"
                    8 -> "7.1 Surround"
                    else -> if (snapshot.channelCount > 0) "${snapshot.channelCount} ch" else "Unknown"
                },
            outputDeviceName = snapshot.outputDeviceName,
            sourceName = snapshot.sourceName,
            ffmpegDecoderAvailable = snapshot.ffmpegDecoderAvailable,
            replayGainLabel = rgLabel,
            isVerifiedBitPerfect = verifiedBitPerfect,
            bitPerfectVerdict = verdict,
            blockers = blockers,
        )
    }

    fun pcmEncodingToBitDepth(pcmEncoding: Int): Int =
        when (pcmEncoding) {
            C.ENCODING_PCM_8BIT -> 8
            C.ENCODING_PCM_16BIT -> 16
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> 32
            C.ENCODING_PCM_FLOAT -> 32
            else -> 0
        }

    fun extractActiveAudioFormat(player: Player?): Format? {
        if (player == null) return null
        val groups = player.currentTracks.groups
        for (group in groups) {
            if (group.type == C.TRACK_TYPE_AUDIO && group.isSelected) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        return group.getTrackFormat(i)
                    }
                }
            }
        }
        return null
    }

    fun isFfmpegDecoderAvailable(): Boolean =
        runCatching { androidx.media3.decoder.ffmpeg.FfmpegLibrary.isAvailable() }.getOrDefault(false)

    fun buildSnapshotFromAndroid(
        context: Context,
        player: Player?,
        sourceName: String,
        eqOrDspActive: Boolean,
        playbackSpeedChanged: Boolean,
        offloadAllowed: Boolean,
        fallbackSampleRateHz: Int = 0,
        fallbackBitDepth: Int = 0,
        fallbackBitrateKbps: Int = 0,
        replayGainDb: Float? = null,
    ): AudioSignalSnapshot {
        val fmt = extractActiveAudioFormat(player)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val outputs = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        val external =
            outputs.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
            }
        val isUsb =
            external?.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                external?.type == AudioDeviceInfo.TYPE_USB_HEADSET
        val isBt =
            external?.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                external?.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                external?.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
        val deviceName =
            external?.productName?.toString()?.takeIf { it.isNotBlank() }
                ?: when (external?.type) {
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headphones"
                    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Audio Device"
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth Audio"
                    else -> "Device Speaker"
                }

        val sampleRate = fmt?.sampleRate?.takeIf { it > 0 } ?: fallbackSampleRateHz
        val bitDepth = fmt?.pcmEncoding?.let(::pcmEncodingToBitDepth)?.takeIf { it > 0 } ?: fallbackBitDepth
        val bitrateBps =
            fmt?.bitrate?.takeIf { it > 0 }
                ?: fmt?.peakBitrate?.takeIf { it > 0 }
                ?: if (fallbackBitrateKbps > 0) fallbackBitrateKbps * 1000 else 0

        return AudioSignalSnapshot(
            sourceName = sourceName,
            mimeType = fmt?.sampleMimeType,
            codecs = fmt?.codecs,
            containerMimeType = fmt?.containerMimeType,
            sampleRateHz = sampleRate,
            bitDepth = bitDepth,
            bitrateBps = bitrateBps,
            channelCount = fmt?.channelCount?.takeIf { it > 0 } ?: 0,
            eqOrDspActive = eqOrDspActive,
            playbackSpeedChanged = playbackSpeedChanged,
            offloadAllowed = offloadAllowed,
            outputDeviceName = deviceName,
            outputDeviceIsUsbDac = isUsb,
            outputDeviceIsBluetooth = isBt,
            // Yoink does not bundle BitChord's GPL-3.0-only Rust USB DAC driver / DSD native libs.
            hasExclusiveUsbDacDriver = false,
            ffmpegDecoderAvailable = isFfmpegDecoderAvailable(),
            replayGainDb = replayGainDb,
        )
    }

    private fun formatSampleRate(hz: Int): String =
        if (hz % 1000 == 0) {
            "${hz / 1000} kHz"
        } else {
            val khz = hz / 1000.0
            String.format(java.util.Locale.US, "%.1f kHz", khz)
        }

    private fun resolveCodecLabel(
        mime: String,
        codec: String,
    ): String =
        when {
            mime.contains("flac") || codec.startsWith("flac") -> "FLAC"
            mime.contains("alac") || codec.startsWith("alac") -> "ALAC"
            mime.contains("opus") || codec.startsWith("opus") -> "Opus"
            mime.contains("vorbis") -> "Vorbis"
            mime.contains("eac3-joc") || codec.contains("joc") -> "Dolby Atmos (E-AC-3 JOC)"
            mime.contains("eac3") -> "E-AC-3"
            mime.contains("ac3") -> "AC-3"
            mime.contains("mp4a") || codec.startsWith("mp4a") -> "AAC"
            mime.contains("mpeg") -> "MP3"
            mime.contains("wav") || mime.contains("pcm") || mime.contains("raw") -> "PCM"
            mime.contains("dsd") -> "DSD"
            codec.isNotBlank() -> codec.uppercase()
            mime.isNotBlank() -> mime.substringAfter('/').uppercase()
            else -> ""
        }

    private fun resolveContainerLabel(
        container: String,
        mime: String,
    ): String =
        when {
            container.contains("webm") -> "WebM"
            container.contains("mp4") || container.contains("m4a") -> "MP4"
            container.contains("matroska") -> "MKV"
            container.contains("flac") || mime.contains("flac") -> "FLAC"
            container.contains("ogg") -> "Ogg"
            container.contains("wav") -> "WAV"
            container.contains("mpeg") -> "MP3"
            else -> container.substringAfter('/').uppercase()
        }
}
