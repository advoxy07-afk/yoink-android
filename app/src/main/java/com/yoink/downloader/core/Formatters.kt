package com.yoink.downloader.core

import java.util.Locale

object Formatters {
    fun formatBytes(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return "Unknown size"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var idx = 0
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        return if (idx == 0 || value >= 100.0) {
            String.format(Locale.US, "%.0f %s", value, units[idx])
        } else {
            String.format(Locale.US, "%.1f %s", value, units[idx])
        }
    }

    fun formatDuration(totalSeconds: Int): String {
        if (totalSeconds <= 0) return "--:--"
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun formatEta(seconds: Long?): String {
        if (seconds == null || seconds <= 0L) return "--"
        val s = seconds.toInt()
        return if (s >= 3600) {
            String.format(Locale.US, "%dh %dm", s / 3600, (s % 3600) / 60)
        } else if (s >= 60) {
            String.format(Locale.US, "%dm %ds", s / 60, s % 60)
        } else {
            "${s}s"
        }
    }

    fun resolutionBadge(height: Int?): String = when {
        height == null || height <= 0 -> "Auto"
        height >= 2160 -> "4K"
        height >= 1440 -> "1440p"
        height >= 1080 -> "1080p"
        height >= 720 -> "720p"
        else -> "${height}p"
    }

    fun sanitizeTemplate(template: String): String {
        val cleaned = template.trim()
        if (cleaned.isEmpty() || cleaned.contains("..")) return "%(title).180B.%(ext)s"
        return cleaned
    }
}
