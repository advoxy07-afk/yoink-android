/*
 * ReplayGain tag parser, peak-limited gain calculator, and preference store for Yoink's
 * music player. Supports:
 *   - FLAC / Vorbis Comment tags (REPLAYGAIN_TRACK_GAIN, REPLAYGAIN_ALBUM_GAIN, *_PEAK)
 *   - ID3v2.3 / ID3v2.4 TXXX frames (case-insensitive)
 *   - MP4 / M4A iTunes freeform atoms (----:com.apple.iTunes:replaygain_*)
 *   - Media3 Metadata entries exposed during playback
 *
 * Peak-limited so positive gain never pushes samples above 0 dBFS.
 * Keeps Flow's YouTube -14 LUFS loudness normalization completely untouched.
 */
package io.github.aedev.flow.player.audio.fidelity

import android.content.Context
import androidx.media3.common.Metadata
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow

enum class ReplayGainMode(val label: String) {
    OFF("Off"),
    TRACK("Track"),
    ALBUM("Album"),
    SMART("Smart (Album when available)"),
}

data class ReplayGainTags(
    val trackGainDb: Float? = null,
    val trackPeak: Float? = null,
    val albumGainDb: Float? = null,
    val albumPeak: Float? = null,
) {
    val isEmpty: Boolean
        get() = trackGainDb == null && albumGainDb == null
}

object ReplayGainCalculator {
    private const val MIN_GAIN_DB = -20f
    private const val MAX_GAIN_DB = 12f

    /** Parses strings like "-6.54 dB", "+1.2dB", or "-3.1" into finite dB floats. */
    fun parseGainDb(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned =
            raw.trim()
                .replace(Regex("(?i)\\s*db$"), "")
                .replace(',', '.')
                .trim()
        return cleaned.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(-40f, 40f)
    }

    /** Parses linear peak amplitudes (e.g. "0.94231") ensuring positive finite values. */
    fun parsePeak(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(',', '.')
        return cleaned.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f && it <= 10f }
    }

    /** Computes peak-limited playback gain in dB for the chosen mode and preamp. */
    fun computeGainDb(
        tags: ReplayGainTags,
        mode: ReplayGainMode,
        preampDb: Float = 0f,
    ): Float? {
        if (mode == ReplayGainMode.OFF || tags.isEmpty) return null
        val (selectedGain, selectedPeak) =
            when (mode) {
                ReplayGainMode.OFF -> return null
                ReplayGainMode.TRACK -> tags.trackGainDb to tags.trackPeak
                ReplayGainMode.ALBUM -> (tags.albumGainDb ?: tags.trackGainDb) to (tags.albumPeak ?: tags.trackPeak)
                ReplayGainMode.SMART ->
                    if (tags.albumGainDb != null) {
                        tags.albumGainDb to tags.albumPeak
                    } else {
                        tags.trackGainDb to tags.trackPeak
                    }
            }
        val rawGain = (selectedGain ?: return null) + preampDb
        val peakCapDb =
            if (selectedPeak != null && selectedPeak > 0f) {
                (-20.0 * log10(selectedPeak.toDouble())).toFloat()
            } else {
                MAX_GAIN_DB
            }
        return min(rawGain, peakCapDb).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB) + 0f
    }

    fun dbToLinear(gainDb: Float?): Float = gainDb?.let { 10.0.pow(it / 20.0).toFloat() } ?: 1f

    /** Builds [ReplayGainTags] from arbitrary key/value pairs (Vorbis, ID3 TXXX, MP4 freeform). */
    fun fromTagPairs(pairs: Iterable<Pair<String, String>>): ReplayGainTags {
        var trackGain: Float? = null
        var trackPeak: Float? = null
        var albumGain: Float? = null
        var albumPeak: Float? = null
        for ((k, v) in pairs) {
            when (k.trim().uppercase()) {
                "REPLAYGAIN_TRACK_GAIN", "RG_TRACK_GAIN" -> if (trackGain == null) trackGain = parseGainDb(v)
                "REPLAYGAIN_TRACK_PEAK", "RG_TRACK_PEAK" -> if (trackPeak == null) trackPeak = parsePeak(v)
                "REPLAYGAIN_ALBUM_GAIN", "RG_ALBUM_GAIN" -> if (albumGain == null) albumGain = parseGainDb(v)
                "REPLAYGAIN_ALBUM_PEAK", "RG_ALBUM_PEAK" -> if (albumPeak == null) albumPeak = parsePeak(v)
            }
        }
        return ReplayGainTags(trackGain, trackPeak, albumGain, albumPeak)
    }

    /** Extracts ReplayGain tags directly from Media3 [Metadata] entries emitted on track load. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun fromMedia3Metadata(metadata: Metadata?): ReplayGainTags {
        if (metadata == null) return ReplayGainTags()
        val pairs = mutableListOf<Pair<String, String>>()
        for (i in 0 until metadata.length()) {
            when (val entry = metadata[i]) {
                is VorbisComment -> pairs.add(entry.key to entry.value)
                is TextInformationFrame -> {
                    val desc = entry.description
                    val value = entry.values.firstOrNull()
                    if (!desc.isNullOrBlank() && !value.isNullOrBlank() && entry.id.equals("TXXX", ignoreCase = true)) {
                        pairs.add(desc to value)
                    }
                }
            }
        }
        return fromTagPairs(pairs)
    }

    /**
     * Parses Vorbis comment blocks straight out of a local FLAC header (fast O(header), no native libs).
     * Returns empty tags for non-FLAC files (which Media3 metadata inspection handles during playback).
     */
    fun parseFlacFileHeader(file: File): ReplayGainTags {
        if (!file.exists() || !file.isFile || file.length() < 8) return ReplayGainTags()
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val magic = ByteArray(4)
                if (raf.read(magic) != 4 || String(magic, Charsets.US_ASCII) != "fLaC") {
                    return@use ReplayGainTags()
                }
                while (raf.filePointer + 4 <= raf.length()) {
                    val header = raf.read()
                    if (header < 0) break
                    val isLast = (header and 0x80) != 0
                    val blockType = header and 0x7F
                    val length = ((raf.read() and 0xFF) shl 16) or ((raf.read() and 0xFF) shl 8) or (raf.read() and 0xFF)
                    if (length < 0 || raf.filePointer + length > raf.length()) break
                    if (blockType == 4 && length <= 2 * 1024 * 1024) { // VORBIS_COMMENT
                        val block = ByteArray(length)
                        raf.readFully(block)
                        return@use parseVorbisCommentBlock(block)
                    }
                    raf.seek(raf.filePointer + length)
                    if (isLast) break
                }
                ReplayGainTags()
            }
        }.getOrDefault(ReplayGainTags())
    }

    internal fun parseVorbisCommentBlock(block: ByteArray): ReplayGainTags {
        if (block.size < 8) return ReplayGainTags()
        var pos = 0
        val vendorLen = readU32LE(block, pos)
        pos += 4
        if (vendorLen < 0 || pos + vendorLen + 4 > block.size) return ReplayGainTags()
        pos += vendorLen
        val commentCount = readU32LE(block, pos)
        pos += 4
        if (commentCount < 0 || commentCount > 10_000) return ReplayGainTags()
        val pairs = ArrayList<Pair<String, String>>(min(commentCount, 64))
        repeat(commentCount) {
            if (pos + 4 > block.size) return@repeat
            val len = readU32LE(block, pos)
            pos += 4
            if (len < 0 || pos + len > block.size) return@repeat
            val entry = String(block, pos, len, Charsets.UTF_8)
            pos += len
            val eq = entry.indexOf('=')
            if (eq > 0 && eq < entry.length - 1) {
                val key = entry.substring(0, eq)
                if (key.startsWith("REPLAYGAIN_", ignoreCase = true)) {
                    pairs.add(key to entry.substring(eq + 1))
                }
            }
        }
        return fromTagPairs(pairs)
    }

    private fun readU32LE(
        bytes: ByteArray,
        offset: Int,
    ): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
}

object ReplayGainStore {
    private const val PREFS_NAME = "yoink_replaygain"
    private const val KEY_MODE = "mode"
    private const val KEY_PREAMP = "preamp_db"

    private val _mode = MutableStateFlow(ReplayGainMode.OFF)
    val mode: StateFlow<ReplayGainMode> = _mode.asStateFlow()

    private val _preampDb = MutableStateFlow(0f)
    val preampDb: StateFlow<Float> = _preampDb.asStateFlow()

    private val _activeGainDb = MutableStateFlow<Float?>(null)
    val activeGainDb: StateFlow<Float?> = _activeGainDb.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _mode.value = ReplayGainMode.entries.firstOrNull { it.name == sp.getString(KEY_MODE, null) } ?: ReplayGainMode.OFF
        _preampDb.value = sp.getFloat(KEY_PREAMP, 0f).coerceIn(-12f, 12f)
        loaded = true
    }

    fun setMode(
        context: Context,
        mode: ReplayGainMode,
    ) {
        _mode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode.name).apply()
    }

    fun setPreampDb(
        context: Context,
        preampDb: Float,
    ) {
        val clamped = preampDb.coerceIn(-12f, 12f)
        _preampDb.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_PREAMP, clamped).apply()
    }

    fun publishActiveGainDb(gainDb: Float?) {
        _activeGainDb.value = gainDb
    }
}
