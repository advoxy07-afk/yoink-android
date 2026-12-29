/*
 * Adapted from BitChord (https://github.com/TeamBitChord/BitChord)
 * ArtworkMeshBackdrop.kt — GPL-3.0 License.
 */
package com.music.bitchord.ui.player

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.ColorUtils
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.LinkedHashMap
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

private const val MESH_GRID = 6
private const val MESH_TEX = 64
private const val MESH_SAMPLE_PX = 96
private const val MESH_BLUR_PASSES = 3
private const val MESH_BLUR_RADIUS = 6
private const val MESH_VIBRANCE = 1.12f
private const val MESH_FLOOR = 0.045f

private const val FULL_BLUR_SOURCE_PX = 96
private const val FULL_BLUR_PASSES = 4
private const val FULL_BLUR_RADIUS = 5
private const val CACHE_LIMIT = 48

@Immutable
class BitChordArtworkMesh internal constructor(
    internal val image: ImageBitmap,
    internal val blurred: ImageBitmap,
    internal val bottomEdgeColor: Color,
)

private val meshCacheLock = Any()
private val bitChordMeshCache =
    object : LinkedHashMap<String, BitChordArtworkMesh>(CACHE_LIMIT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BitChordArtworkMesh>?): Boolean =
            size > CACHE_LIMIT
    }

fun cachedBitChordMesh(url: String?): BitChordArtworkMesh? {
    if (url.isNullOrBlank()) return null
    return synchronized(meshCacheLock) { bitChordMeshCache[url] }
}

private fun putCachedMesh(url: String, mesh: BitChordArtworkMesh) {
    synchronized(meshCacheLock) { bitChordMeshCache[url] = mesh }
}

/**
 * Loads BitChord's authentic rotated-below-seam bilinear artwork mesh and pre-blurred
 * full-artwork backdrop off the main thread, cached by URL.
 */
@Composable
fun rememberBitChordArtworkMesh(
    url: String?,
    seed: Int = url?.hashCode() ?: 0,
): BitChordArtworkMesh? {
    val context = LocalContext.current
    var current by remember { mutableStateOf(cachedBitChordMesh(url)) }

    LaunchedEffect(url, seed) {
        if (url.isNullOrBlank()) {
            current = null
            return@LaunchedEffect
        }
        cachedBitChordMesh(url)?.let {
            current = it
            return@LaunchedEffect
        }
        val request =
            ImageRequest
                .Builder(context)
                .data(url)
                .size(MESH_SAMPLE_PX)
                .allowHardware(false)
                .build()
        val result = runCatching { SingletonImageLoader.get(context).execute(request) }.getOrNull()
        val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@LaunchedEffect
        val built =
            withContext(Dispatchers.Default) {
                buildBitChordMesh(bitmap, seed)
            }
        putCachedMesh(url, built)
        current = built
    }

    return current
}

/**
 * Draws BitChord's dynamic artwork-derived backdrop with a smooth crossfade when tracks change.
 * Uses pre-blurred/bilinear texture sampling (zero live RenderEffect overhead).
 */
@Composable
fun BitChordArtworkBackdrop(
    mesh: BitChordArtworkMesh?,
    modifier: Modifier = Modifier,
    darkScrimAlpha: Float = 0.24f,
    useFullBlur: Boolean = true,
) {
    var previous by remember { mutableStateOf<BitChordArtworkMesh?>(null) }
    var shown by remember { mutableStateOf(mesh) }
    val fade = remember { Animatable(1f) }

    LaunchedEffect(mesh) {
        if (mesh == null) {
            previous = shown
            shown = null
            fade.snapTo(1f)
            return@LaunchedEffect
        }
        if (mesh !== shown) {
            previous = shown
            shown = mesh
            fade.snapTo(0f)
            fade.animateTo(1f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
            previous = null
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF0A0A0D))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
            val prev = previous
            val curr = shown
            val t = fade.value
            if (prev != null && t < 1f) {
                drawImage(
                    image = if (useFullBlur) prev.blurred else prev.image,
                    dstOffset = IntOffset.Zero,
                    dstSize = dstSize,
                    alpha = 1f,
                    filterQuality = FilterQuality.Low,
                )
            }
            if (curr != null) {
                drawImage(
                    image = if (useFullBlur) curr.blurred else curr.image,
                    dstOffset = IntOffset.Zero,
                    dstSize = dstSize,
                    alpha = if (prev != null) t else 1f,
                    filterQuality = FilterQuality.Low,
                )
            }
            // Subtle BitChord top/bottom legibility gradient preserving rich artwork color
            drawRect(
                brush =
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = (darkScrimAlpha * 0.7f).coerceIn(0f, 0.7f)),
                        0.45f to Color.Black.copy(alpha = (darkScrimAlpha * 0.85f).coerceIn(0f, 0.75f)),
                        1.0f to Color.Black.copy(alpha = (darkScrimAlpha + 0.14f).coerceIn(0f, 0.82f)),
                    ),
            )
        }
    }
}

private fun buildBitChordMesh(source: Bitmap, seed: Int): BitChordArtworkMesh {
    val sw = source.width.coerceAtLeast(1)
    val sh = source.height.coerceAtLeast(1)
    val argb = IntArray(sw * sh)
    source.getPixels(argb, 0, sw, 0, 0, sw, sh)

    // 1. Average artwork into MESH_GRID x MESH_GRID cells (exact BitChord ArtworkMeshBackdrop math)
    val cols = MESH_GRID
    val rows = MESH_GRID
    val red = LongArray(cols * rows)
    val green = LongArray(cols * rows)
    val blue = LongArray(cols * rows)
    val count = IntArray(cols * rows)

    for (y in 0 until sh) {
        val cy = ((y * rows) / sh).coerceIn(0, rows - 1)
        for (x in 0 until sw) {
            val cx = ((x * cols) / sw).coerceIn(0, cols - 1)
            val p = argb[y * sw + x]
            val idx = cy * cols + cx
            red[idx] += (p shr 16) and 0xFF
            green[idx] += (p shr 8) and 0xFF
            blue[idx] += p and 0xFF
            count[idx]++
        }
    }

    // Flip vertically so bottom-edge colors sit on row 0 (seam directly below top artwork!)
    val grid = IntArray(cols * rows)
    for (r in 0 until rows) {
        val srcRow = rows - 1 - r
        for (c in 0 until cols) {
            val srcCell = srcRow * cols + c
            val n = count[srcCell].coerceAtLeast(1)
            grid[r * cols + c] =
                packArgb(
                    (red[srcCell] / n).toInt(),
                    (green[srcCell] / n).toInt(),
                    (blue[srcCell] / n).toInt(),
                ).lifted()
        }
    }

    // Seam row mean color (used directly behind the hero artwork dissolve!)
    var er = 0L
    var eg = 0L
    var eb = 0L
    for (c in 0 until cols) {
        val p = grid[c]
        er += (p shr 16) and 0xFF
        eg += (p shr 8) and 0xFF
        eb += p and 0xFF
    }
    val bottomEdgeColor = Color(packArgb((er / cols).toInt(), (eg / cols).toInt(), (eb / cols).toInt()))

    val texels = grid.rotatedBelowSeam(cols, rows, seed).resampled(cols, rows, MESH_TEX)
    val scratch = IntArray(texels.size)
    repeat(MESH_BLUR_PASSES) {
        boxBlurPass(texels, scratch, MESH_TEX, MESH_TEX, MESH_BLUR_RADIUS, horizontal = true)
        boxBlurPass(scratch, texels, MESH_TEX, MESH_TEX, MESH_BLUR_RADIUS, horizontal = false)
    }
    val meshBitmap = Bitmap.createBitmap(texels, MESH_TEX, MESH_TEX, Bitmap.Config.ARGB_8888)

    // 2. Pre-blurred full artwork bitmap (exact BitChord rememberFullArtworkBlurImage approach)
    val blurSrc = Bitmap.createScaledBitmap(source, FULL_BLUR_SOURCE_PX, FULL_BLUR_SOURCE_PX, true)
    val blurPixels = IntArray(FULL_BLUR_SOURCE_PX * FULL_BLUR_SOURCE_PX)
    blurSrc.getPixels(blurPixels, 0, FULL_BLUR_SOURCE_PX, 0, 0, FULL_BLUR_SOURCE_PX, FULL_BLUR_SOURCE_PX)
    val blurScratch = IntArray(blurPixels.size)
    repeat(FULL_BLUR_PASSES) {
        boxBlurPass(blurPixels, blurScratch, FULL_BLUR_SOURCE_PX, FULL_BLUR_SOURCE_PX, FULL_BLUR_RADIUS, horizontal = true)
        boxBlurPass(blurScratch, blurPixels, FULL_BLUR_SOURCE_PX, FULL_BLUR_SOURCE_PX, FULL_BLUR_RADIUS, horizontal = false)
    }
    // Slightly enrich luminance floor so covers don't turn muddy pure black
    for (i in blurPixels.indices) {
        blurPixels[i] = blurPixels[i].lifted()
    }
    val blurredBitmap = Bitmap.createBitmap(blurPixels, FULL_BLUR_SOURCE_PX, FULL_BLUR_SOURCE_PX, Bitmap.Config.ARGB_8888)

    return BitChordArtworkMesh(
        image = meshBitmap.asImageBitmap(),
        blurred = blurredBitmap.asImageBitmap(),
        bottomEdgeColor = bottomEdgeColor,
    )
}

/** Exact BitChord cyclic rotation below seam row (breaks mirror symmetry without mosaic patching). */
private fun IntArray.rotatedBelowSeam(cols: Int, rows: Int, seed: Int): IntArray {
    if (rows <= 1) return this
    val random = Random(seed)
    val mirror = random.nextBoolean()
    val shift = random.nextInt(cols)
    val out = copyOf()
    for (row in 1 until rows) {
        val base = row * cols
        for (x in 0 until cols) {
            val src = if (mirror) cols - 1 - x else x
            out[base + x] = this[base + (src + shift) % cols]
        }
    }
    return out
}

private fun IntArray.resampled(cols: Int, rows: Int, size: Int): IntArray {
    val out = IntArray(size * size)
    for (ty in 0 until size) {
        val fy = (ty + 0.5f) / size * rows - 0.5f
        val y0 = floor(fy).toInt().coerceIn(0, rows - 1)
        val y1 = (y0 + 1).coerceAtMost(rows - 1)
        val wy = smoothstep(fy - y0)
        for (tx in 0 until size) {
            val fx = (tx + 0.5f) / size * cols - 0.5f
            val x0 = floor(fx).toInt().coerceIn(0, cols - 1)
            val x1 = (x0 + 1).coerceAtMost(cols - 1)
            val wx = smoothstep(fx - x0)
            val top = lerpArgb(this[y0 * cols + x0], this[y0 * cols + x1], wx)
            val bottom = lerpArgb(this[y1 * cols + x0], this[y1 * cols + x1], wx)
            out[ty * size + tx] = lerpArgb(top, bottom, wy)
        }
    }
    return out
}

internal fun boxBlurPass(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val outer = if (horizontal) height else width
    val inner = if (horizontal) width else height
    val span = radius * 2 + 1
    for (o in 0 until outer) {
        var rSum = 0
        var gSum = 0
        var bSum = 0
        for (k in -radius..radius) {
            val idx = if (horizontal) o * width + k.coerceIn(0, inner - 1) else k.coerceIn(0, inner - 1) * width + o
            val p = src[idx]
            rSum += (p shr 16) and 0xFF
            gSum += (p shr 8) and 0xFF
            bSum += p and 0xFF
        }
        for (i in 0 until inner) {
            val outIdx = if (horizontal) o * width + i else i * width + o
            dst[outIdx] = packArgb(rSum / span, gSum / span, bSum / span)

            val removeCoord = (i - radius).coerceIn(0, inner - 1)
            val addCoord = (i + radius + 1).coerceIn(0, inner - 1)
            val remIdx = if (horizontal) o * width + removeCoord else removeCoord * width + o
            val addIdx = if (horizontal) o * width + addCoord else addCoord * width + o
            val pr = src[remIdx]
            val pa = src[addIdx]
            rSum += ((pa shr 16) and 0xFF) - ((pr shr 16) and 0xFF)
            gSum += ((pa shr 8) and 0xFF) - ((pr shr 8) and 0xFF)
            bSum += (pa and 0xFF) - (pr and 0xFF)
        }
    }
}

private fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private fun lerpArgb(from: Int, to: Int, t: Float): Int {
    if (t <= 0f) return from
    if (t >= 1f) return to
    val r = (((from shr 16) and 0xFF) + (((to shr 16) and 0xFF) - ((from shr 16) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
    val g = (((from shr 8) and 0xFF) + (((to shr 8) and 0xFF) - ((from shr 8) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
    val b = ((from and 0xFF) + ((to and 0xFF) - (from and 0xFF)) * t).roundToInt().coerceIn(0, 255)
    return packArgb(r, g, b)
}

private fun packArgb(red: Int, green: Int, blue: Int): Int =
    (0xFF shl 24) or (red.coerceIn(0, 255) shl 16) or (green.coerceIn(0, 255) shl 8) or blue.coerceIn(0, 255)

private fun Int.lifted(): Int {
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(this, it) }
    hsl[1] = (hsl[1] * MESH_VIBRANCE).coerceAtMost(1f)
    hsl[2] = hsl[2].coerceAtLeast(MESH_FLOOR)
    return ColorUtils.HSLToColor(hsl)
}
