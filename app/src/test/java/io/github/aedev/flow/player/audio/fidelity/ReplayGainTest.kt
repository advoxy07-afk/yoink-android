package io.github.aedev.flow.player.audio.fidelity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ReplayGainTest {
    @Test
    fun `parses gain strings and peak values cleanly`() {
        assertEquals(-6.54f, ReplayGainCalculator.parseGainDb("-6.54 dB")!!, 0.001f)
        assertEquals(2.1f, ReplayGainCalculator.parseGainDb("+2,1dB")!!, 0.001f)
        assertNull(ReplayGainCalculator.parseGainDb("invalid"))
        assertEquals(0.94f, ReplayGainCalculator.parsePeak("0.94")!!, 0.001f)
        assertNull(ReplayGainCalculator.parsePeak("0"))
    }

    @Test
    fun `peak caps positive gain to avoid clipping`() {
        val tags = ReplayGainTags(trackGainDb = 5.0f, trackPeak = 0.89125f) // ~1.0 dB headroom
        val gain = ReplayGainCalculator.computeGainDb(tags, ReplayGainMode.TRACK, preampDb = 2.0f)!!
        assertTrue(gain < 1.05f && gain > 0.95f)
    }

    @Test
    fun `smart mode prefers album gain and falls back to track gain`() {
        val both = ReplayGainTags(trackGainDb = -4f, albumGainDb = -7f)
        assertEquals(-7f, ReplayGainCalculator.computeGainDb(both, ReplayGainMode.SMART)!!, 0.001f)
        val trackOnly = ReplayGainTags(trackGainDb = -4f)
        assertEquals(-4f, ReplayGainCalculator.computeGainDb(trackOnly, ReplayGainMode.SMART)!!, 0.001f)
        assertNull(ReplayGainCalculator.computeGainDb(both, ReplayGainMode.OFF))
    }

    @Test
    fun `parses vorbis comment block for replaygain tags`() {
        val out = ByteArrayOutputStream()
        fun writeU32(v: Int) {
            out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array())
        }
        val vendor = "YoinkTest".toByteArray(Charsets.UTF_8)
        writeU32(vendor.size)
        out.write(vendor)
        val comments =
            listOf(
                "ARTIST=Test",
                "REPLAYGAIN_TRACK_GAIN=-5.25 dB",
                "REPLAYGAIN_TRACK_PEAK=0.98",
                "REPLAYGAIN_ALBUM_GAIN=-3.50 dB",
            )
        writeU32(comments.size)
        comments.forEach {
            val b = it.toByteArray(Charsets.UTF_8)
            writeU32(b.size)
            out.write(b)
        }
        val tags = ReplayGainCalculator.parseVorbisCommentBlock(out.toByteArray())
        assertEquals(-5.25f, tags.trackGainDb!!, 0.001f)
        assertEquals(0.98f, tags.trackPeak!!, 0.001f)
        assertEquals(-3.50f, tags.albumGainDb!!, 0.001f)
    }
}
