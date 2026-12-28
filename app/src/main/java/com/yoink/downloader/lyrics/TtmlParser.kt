/*
 * Lightweight TTML (Timed Text Markup Language) parser for syllable/line synced lyrics.
 * Inspired by ReChord / Flow (GPL-3.0).
 */
package com.yoink.downloader.lyrics

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

object TtmlParser {

    fun parse(xml: String): ParsedLyrics? {
        if (!xml.contains("<tt", ignoreCase = true) || !xml.contains("<p", ignoreCase = true)) return null
        return runCatching {
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = false
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            val lines = mutableListOf<LyricLine>()
            var inP = false
            var pStartMs = -1L
            val textBuf = StringBuilder()

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        if (parser.name.equals("p", ignoreCase = true)) {
                            inP = true
                            textBuf.setLength(0)
                            val begin = parser.getAttributeValue(null, "begin")
                            pStartMs = parseTtmlTime(begin)
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inP) {
                            textBuf.append(parser.text)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.equals("p", ignoreCase = true) && inP) {
                            val lineText = textBuf.toString()
                                .replace(Regex("""\s+"""), " ")
                                .trim()
                            if (lineText.isNotEmpty() && pStartMs >= 0L) {
                                lines.add(LyricLine(pStartMs, lineText))
                            }
                            inP = false
                            pStartMs = -1L
                        }
                    }
                }
                event = parser.next()
            }

            if (lines.isEmpty()) return null
            val sorted = lines.sortedBy { it.timestampMs }
            ParsedLyrics(
                lines = sorted,
                isSynced = true,
                plainText = sorted.joinToString("\n") { it.text },
            )
        }.getOrNull()
    }

    private fun parseTtmlTime(raw: String?): Long {
        if (raw.isNullOrBlank()) return -1L
        val s = raw.trim()
        if (s.endsWith("ms")) return s.removeSuffix("ms").toDoubleOrNull()?.toLong() ?: -1L
        if (s.endsWith("s")) return ((s.removeSuffix("s").toDoubleOrNull() ?: return -1L) * 1000.0).toLong()
        val parts = s.split(":")
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: 0L
                val m = parts[1].toLongOrNull() ?: 0L
                val sec = parts[2].toDoubleOrNull() ?: 0.0
                ((h * 3600 + m * 60 + sec) * 1000.0).toLong()
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: 0L
                val sec = parts[1].toDoubleOrNull() ?: 0.0
                ((m * 60 + sec) * 1000.0).toLong()
            }
            1 -> ((parts[0].toDoubleOrNull() ?: return -1L) * 1000.0).toLong()
            else -> -1L
        }
    }
}
