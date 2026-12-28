package com.yoink.downloader.core

/**
 * Analyzes real yt-dlp format metadata to produce honest selectable choices
 * plus a smart RECOMMENDED pick (best balance of quality, compatibility, and file size).
 * Never invents resolutions that were not returned by the source.
 */
object FormatRecommender {

    fun buildChoices(
        formats: List<YtDlpFormat>,
        preferredContainer: VideoContainer = VideoContainer.MP4,
        preferredAudio: AudioFormat = AudioFormat.M4A,
    ): List<FormatChoice> {
        val videoFormats = formats.filter { it.hasVideo && (it.height ?: 0) >= 144 }
        val audioFormats = formats.filter { !it.hasVideo && it.hasAudio }

        val bestAudioSize = audioFormats.maxByOrNull { it.abr ?: it.tbr ?: 0.0 }?.estimatedBytes ?: 0L
        val results = mutableListOf<FormatChoice>()

        if (videoFormats.isNotEmpty()) {
            // Group by distinct height and pick best candidate per resolution
            val byHeight = videoFormats
                .groupBy { it.height!! }
                .toSortedMap(compareByDescending { it })

            val highestHeight = byHeight.keys.first()
            val lowestHeight = byHeight.keys.last()
            val balancedHeight = when {
                byHeight.containsKey(1080) -> 1080
                byHeight.containsKey(720) -> 720
                else -> highestHeight
            }

            byHeight.forEach { (height, group) ->
                val chosen = group.sortedWith(
                    compareByDescending<YtDlpFormat> { it.ext.equals(preferredContainer.ext, true) }
                        .thenByDescending { it.hasAudio }
                        .thenByDescending { it.tbr ?: 0.0 }
                ).first()

                val estTotal = chosen.estimatedBytes?.let {
                    if (chosen.hasAudio) it else it + bestAudioSize
                }

                val badge = Formatters.resolutionBadge(height)
                val ext = preferredContainer.ext.uppercase()
                val rec = when (height) {
                    balancedHeight -> RecommendationKind.RECOMMENDED
                    highestHeight -> RecommendationKind.BEST_QUALITY
                    lowestHeight -> RecommendationKind.SMALLEST
                    else -> RecommendationKind.CUSTOM
                }

                val selector = if (chosen.hasAudio) {
                    chosen.formatId
                } else {
                    "bestvideo[height<=$height]+bestaudio/best[height<=$height]/best"
                }

                val detailParts = buildList {
                    add("$badge $ext")
                    if (chosen.fps != null && chosen.fps >= 48.0) add("${chosen.fps.toInt()}fps")
                    if (estTotal != null) add(Formatters.formatBytes(estTotal))
                    if (!chosen.hasAudio) add("auto-merged audio")
                }

                results.add(
                    FormatChoice(
                        id = "v-$height-${preferredContainer.ext}",
                        label = "$badge $ext",
                        detail = detailParts.joinToString(" · "),
                        kind = MediaKind.VIDEO,
                        selector = selector,
                        container = ext,
                        height = height,
                        estimatedBytes = estTotal,
                        recommendation = rec,
                    )
                )
            }
        } else {
            // Fallback only when yt-dlp didn't expose separate height rows
            results.add(
                FormatChoice(
                    id = "v-best-${preferredContainer.ext}",
                    label = "Best Available ${preferredContainer.label}",
                    detail = "Highest quality permitted by source",
                    kind = MediaKind.VIDEO,
                    selector = "bestvideo+bestaudio/best",
                    container = preferredContainer.label,
                    recommendation = RecommendationKind.RECOMMENDED,
                )
            )
        }

        // Audio-only options
        val bestAudio = audioFormats.maxByOrNull { it.abr ?: it.tbr ?: 0.0 }
        val audioExt = preferredAudio.ext.uppercase()
        results.add(
            FormatChoice(
                id = "a-${preferredAudio.ext}",
                label = "${preferredAudio.label}",
                detail = buildString {
                    append(bestAudio?.abr?.let { "${it.toInt()} kbps" } ?: "Best audio")
                    bestAudio?.estimatedBytes?.let { append(" · ${Formatters.formatBytes(it)}") }
                },
                kind = MediaKind.AUDIO,
                selector = if (preferredAudio == AudioFormat.M4A) {
                    "bestaudio[ext=m4a]/bestaudio/best"
                } else {
                    "bestaudio/best"
                },
                container = audioExt,
                estimatedBytes = bestAudio?.estimatedBytes,
                recommendation = RecommendationKind.AUDIO_ONLY,
                audioFormat = preferredAudio,
                audioBitrateKbps = bestAudio?.abr?.toInt()?.coerceIn(96, 320) ?: 192,
            )
        )

        if (preferredAudio != AudioFormat.MP3) {
            results.add(
                FormatChoice(
                    id = "a-mp3",
                    label = "MP3 (192 kbps)",
                    detail = "Universal audio compatibility",
                    kind = MediaKind.AUDIO,
                    selector = "bestaudio/best",
                    container = "MP3",
                    recommendation = RecommendationKind.CUSTOM,
                    audioFormat = AudioFormat.MP3,
                    audioBitrateKbps = 192,
                )
            )
        }
        if (preferredAudio != AudioFormat.OPUS) {
            results.add(
                FormatChoice(
                    id = "a-opus",
                    label = "OPUS (Efficient)",
                    detail = "Smallest high-clarity audio",
                    kind = MediaKind.AUDIO,
                    selector = "bestaudio/best",
                    container = "OPUS",
                    recommendation = RecommendationKind.CUSTOM,
                    audioFormat = AudioFormat.OPUS,
                    audioBitrateKbps = 160,
                )
            )
        }

        return results.sortedBy {
            when (it.recommendation) {
                RecommendationKind.RECOMMENDED -> 0
                RecommendationKind.BEST_QUALITY -> 1
                RecommendationKind.AUDIO_ONLY -> 2
                RecommendationKind.SMALLEST -> 3
                RecommendationKind.CUSTOM -> 4
            }
        }
    }
}
