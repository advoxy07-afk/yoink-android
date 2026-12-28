/*
 * Lightweight TTML (Timed Text Markup Language) parser for syllable/line synced lyrics.
 * Uses standard javax.xml.parsers.DocumentBuilderFactory so it works identically on Android
 * and JVM unit tests (with XXE protections enabled). Inspired by ReChord / Flow (GPL-3.0).
 */
package com.yoink.downloader.lyrics

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

object TtmlParser {

    fun parse(xml: String): ParsedLyrics? {
        if (!xml.contains("<tt", ignoreCase = true) || !xml.contains("<p", ignoreCase = true)) return null
        return runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
            val nodes = doc.getElementsByTagName("p")

            val lines = mutableListOf<LyricLine>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val begin = el.getAttribute("begin")
                val startMs = parseTtmlTime(begin)
                val lineText = el.textContent
                    .orEmpty()
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                if (lineText.isNotEmpty() && startMs >= 0L) {
                    lines.add(LyricLine(startMs, lineText))
                }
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
