/*
 * Dual-pass artwork Palette extractor + LRU cache inspired by ReChord's ArtworkPalette (GPL-3.0).
 * Uses Coil 3 (Flow's image loader) to derive dominant, vibrant, mesh, and readable accent colors.
 */
package io.github.aedev.flow.ui.components.musicplayer.rechord

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

data class ReChordArtworkColors(
    val dominant: Color = Color(0xFF1A162B),
    val accent: Color = Color(0xFFA78BFA),
    val mesh: List<Color> = DefaultReChordMesh,
    val bottomEdge: Color = Color(0xFF0A0B10),
)

val DefaultReChordMesh =
    listOf(
        Color(0xFF2E1A5E),
        Color(0xFF5A3FC0),
        Color(0xFF1F4B6E),
        Color(0xFF141126),
    )

private object ReChordPaletteCache {
    val cache = LruCache<String, ReChordArtworkColors>(96)
}

@Composable
fun rememberReChordArtworkColors(artworkUrl: String?): ReChordArtworkColors {
    val context = LocalContext.current
    var target by remember {
        mutableStateOf(artworkUrl?.let { ReChordPaletteCache.cache.get(it) } ?: ReChordArtworkColors())
    }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            target = ReChordArtworkColors()
            return@LaunchedEffect
        }
        ReChordPaletteCache.cache.get(artworkUrl)?.let { cached ->
            target = cached
            return@LaunchedEffect
        }
        val extracted =
            withContext(Dispatchers.IO) {
                runCatching {
                    val loader = SingletonImageLoader.get(context)
                    val request =
                        ImageRequest
                            .Builder(context)
                            .data(artworkUrl)
                            .size(128)
                            .allowHardware(false)
                            .build()
                    val result = loader.execute(request) as? SuccessResult ?: return@runCatching null
                    val bmp = result.image.toBitmap().copy(Bitmap.Config.ARGB_8888, false)
                    extractDualPassPalette(bmp)
                }.getOrNull()
            }
        if (extracted != null) {
            ReChordPaletteCache.cache.put(artworkUrl, extracted)
            target = extracted
        }
    }

    val dominant by animateColorAsState(target.dominant, tween(320), label = "rcDom")
    val accent by animateColorAsState(target.accent, tween(320), label = "rcAcc")
    val bottom by animateColorAsState(target.bottomEdge, tween(320), label = "rcBot")
    val m0 by animateColorAsState(target.mesh.getOrElse(0) { DefaultReChordMesh[0] }, tween(900), label = "rcM0")
    val m1 by animateColorAsState(target.mesh.getOrElse(1) { DefaultReChordMesh[1] }, tween(900), label = "rcM1")
    val m2 by animateColorAsState(target.mesh.getOrElse(2) { DefaultReChordMesh[2] }, tween(900), label = "rcM2")
    val m3 by animateColorAsState(target.mesh.getOrElse(3) { DefaultReChordMesh[3] }, tween(900), label = "rcM3")

    return ReChordArtworkColors(
        dominant = dominant,
        accent = accent,
        mesh = listOf(m0, m1, m2, m3),
        bottomEdge = bottom,
    )
}

private fun extractDualPassPalette(bitmap: Bitmap): ReChordArtworkColors {
    // Pass 1: clearFilters() avoids dark covers turning muddy maroon.
    val unfiltered = Palette.from(bitmap).clearFilters().maximumColorCount(24).generate()
    // Pass 2: filtered vibrant pass scored by saturation * sqrt(population).
    val filtered = Palette.from(bitmap).maximumColorCount(24).generate()

    val dominantSwatch = unfiltered.dominantSwatch
    val dominantColor = dominantSwatch?.let { Color(it.rgb) } ?: Color(0xFF1A162B)

    val scoredVibrant =
        filtered.swatches
            .maxByOrNull { sw ->
                val hsv = FloatArray(3)
                android.graphics.Color.colorToHSV(sw.rgb, hsv)
                hsv[1] * sqrt(sw.population.toDouble()).toFloat()
            }
            ?: filtered.lightVibrantSwatch
            ?: filtered.vibrantSwatch
            ?: dominantSwatch

    val liftedAccent =
        if (scoredVibrant != null) {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(scoredVibrant.rgb, hsv)
            hsv[1] = hsv[1].coerceAtMost(0.68f)
            hsv[2] = hsv[2].coerceAtLeast(0.86f)
            Color(android.graphics.Color.HSVToColor(hsv))
        } else {
            Color(0xFFF5F5F7)
        }

    val swatches =
        (
            listOfNotNull(
                filtered.vibrantSwatch,
                filtered.darkVibrantSwatch,
                filtered.mutedSwatch,
                filtered.darkMutedSwatch,
                dominantSwatch,
            ) + unfiltered.swatches.take(6)
        ).distinctBy { it.rgb }

    val mesh = swatches.take(4).map { Color(it.rgb) }.toMutableList()
    while (mesh.size < 4) mesh.add(DefaultReChordMesh[mesh.size])

    // Compute mean color of the bottom 12% edge for seamless poster blending.
    val w = bitmap.width
    val h = bitmap.height
    val startY = (h * 0.88f).toInt().coerceIn(0, (h - 1).coerceAtLeast(0))
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0L
    for (y in startY until h) {
        for (x in 0 until w step 2) {
            val px = bitmap.getPixel(x, y)
            rSum += android.graphics.Color.red(px)
            gSum += android.graphics.Color.green(px)
            bSum += android.graphics.Color.blue(px)
            count++
        }
    }
    val bottomEdge =
        if (count > 0) {
            Color(
                red = (rSum / count / 255f).coerceIn(0f, 1f),
                green = (gSum / count / 255f).coerceIn(0f, 1f),
                blue = (bSum / count / 255f).coerceIn(0f, 1f),
            )
        } else {
            dominantColor
        }

    return ReChordArtworkColors(
        dominant = dominantColor,
        accent = liftedAccent,
        mesh = mesh,
        bottomEdge = bottomEdge,
    )
}
