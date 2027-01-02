/*
 * Real Android Window.OnFrameMetricsAvailableListener monitor (API 24+).
 * Reports measured frame durations, jank count, and p95 frame time against
 * the active display refresh budget — never fabricates FPS numbers.
 */
package io.github.aedev.flow.performance

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

internal class FrameMetricsMonitor {
    private val _snapshot =
        MutableStateFlow(
            FrameDiagnosticsSnapshot(
                isMonitoring = false,
                isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N,
            ),
        )
    val snapshot: StateFlow<FrameDiagnosticsSnapshot> = _snapshot.asStateFlow()

    private val lock = Any()
    private val recentSamplesMs = ArrayDeque<Float>(MAX_SAMPLES)
    private var totalFrames = 0L
    private var jankyFrames = 0L
    private var budgetMs = 16.67f

    private var handlerThread: HandlerThread? = null
    private var listener: Window.OnFrameMetricsAvailableListener? = null
    private var attachedWindow: WeakReference<Window>? = null

    fun setTargetRefreshRate(refreshRateHz: Float) {
        synchronized(lock) {
            budgetMs = PerformanceMath.frameBudgetMs(refreshRateHz)
            _snapshot.value = _snapshot.value.copy(targetBudgetMs = budgetMs)
        }
    }

    fun start(window: Window) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        stop()
        val thread = HandlerThread("YoinkFrameMetrics").apply { start() }
        val handler = Handler(thread.looper)
        val frameListener =
            Window.OnFrameMetricsAvailableListener { _, metrics, dropCountSinceLast ->
                val totalNs = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
                if (totalNs <= 0L) return@OnFrameMetricsAvailableListener
                val frameMs = totalNs / 1_000_000f
                synchronized(lock) {
                    totalFrames += 1L + dropCountSinceLast.coerceAtLeast(0).toLong()
                    if (frameMs > budgetMs * 1.10f) {
                        jankyFrames++
                    }
                    if (recentSamplesMs.size >= MAX_SAMPLES) {
                        recentSamplesMs.removeFirst()
                    }
                    recentSamplesMs.addLast(frameMs)
                    val p95 = PerformanceMath.percentile95Ms(recentSamplesMs.toList())
                    _snapshot.value =
                        FrameDiagnosticsSnapshot(
                            isMonitoring = true,
                            isSupported = true,
                            totalFrames = totalFrames,
                            jankyFrames = jankyFrames,
                            lastFrameMs = frameMs,
                            p95FrameMs = p95,
                            targetBudgetMs = budgetMs,
                        )
                }
            }
        runCatching {
            window.addOnFrameMetricsAvailableListener(frameListener, handler)
            handlerThread = thread
            listener = frameListener
            attachedWindow = WeakReference(window)
            _snapshot.value = _snapshot.value.copy(isMonitoring = true, isSupported = true)
        }.onFailure {
            thread.quitSafely()
        }
    }

    fun stop() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val win = attachedWindow?.get()
            val lst = listener
            if (win != null && lst != null) {
                runCatching { win.removeOnFrameMetricsAvailableListener(lst) }
            }
        }
        handlerThread?.quitSafely()
        handlerThread = null
        listener = null
        attachedWindow = null
        _snapshot.value = _snapshot.value.copy(isMonitoring = false)
    }

    fun reset() {
        synchronized(lock) {
            totalFrames = 0L
            jankyFrames = 0L
            recentSamplesMs.clear()
            _snapshot.value =
                _snapshot.value.copy(
                    totalFrames = 0L,
                    jankyFrames = 0L,
                    lastFrameMs = 0f,
                    p95FrameMs = 0f,
                )
        }
    }

    companion object {
        private const val MAX_SAMPLES = 240
    }
}
