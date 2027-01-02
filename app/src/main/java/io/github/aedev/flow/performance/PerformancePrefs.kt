/*
 * Yoink Performance Centre preferences and pure display-mode / frame-metrics
 * math helpers. Stored in independent SharedPreferences ("yoink_performance_prefs")
 * so Flow video preferences and Room schemas stay untouched.
 */
package io.github.aedev.flow.performance

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.ceil

enum class RefreshRateTarget(
    val label: String,
    val shortLabel: String,
    val targetHz: Float?,
) {
    AUTO("Automatic", "Auto", null),
    HZ_60("60 Hz", "60 Hz", 60f),
    HZ_90("90 Hz", "90 Hz", 90f),
    HZ_120("120 Hz", "120 Hz", 120f),
}

enum class PerformanceProfile(
    val label: String,
    val subtitle: String,
    val recommendedRefreshRate: RefreshRateTarget,
    val reduceDynamicBlur: Boolean,
    val optionalBackgroundWork: Boolean,
) {
    SMOOTHNESS(
        label = "Smoothness",
        subtitle = "High refresh rate & full fluid effects",
        recommendedRefreshRate = RefreshRateTarget.HZ_120,
        reduceDynamicBlur = false,
        optionalBackgroundWork = true,
    ),
    BALANCED(
        label = "Balanced",
        subtitle = "Adaptive refresh rate with balanced battery",
        recommendedRefreshRate = RefreshRateTarget.AUTO,
        reduceDynamicBlur = false,
        optionalBackgroundWork = true,
    ),
    BATTERY_SAVER(
        label = "Battery Saver",
        subtitle = "60 Hz, lighter blur & minimal background work",
        recommendedRefreshRate = RefreshRateTarget.HZ_60,
        reduceDynamicBlur = true,
        optionalBackgroundWork = false,
    ),
}

data class DisplayModeSpec(
    val modeId: Int,
    val widthPx: Int,
    val heightPx: Int,
    val refreshRateHz: Float,
)

data class PerformanceSettings(
    val profile: PerformanceProfile = PerformanceProfile.BALANCED,
    val refreshRateTarget: RefreshRateTarget = RefreshRateTarget.AUTO,
    val backgroundOptionalWorkEnabled: Boolean = true,
    val frameDiagnosticsEnabled: Boolean = false,
)

data class FrameDiagnosticsSnapshot(
    val isMonitoring: Boolean = false,
    val isSupported: Boolean = true,
    val totalFrames: Long = 0L,
    val jankyFrames: Long = 0L,
    val lastFrameMs: Float = 0f,
    val p95FrameMs: Float = 0f,
    val targetBudgetMs: Float = 16.67f,
) {
    val jankPercent: Float
        get() = if (totalFrames <= 0L) 0f else (jankyFrames.toFloat() / totalFrames.toFloat()) * 100f
}

object PerformanceMath {
    private const val MODE_RATE_TOLERANCE_HZ = 2.5f

    /**
     * Picks the best supported [DisplayModeSpec] matching the active resolution
     * (`currentWidthPx` × `currentHeightPx`) for [target].
     *
     * Returns `null` when [target] is [RefreshRateTarget.AUTO] or no matching
     * mode is available (letting Android manage refresh rate naturally without
     * unnecessary mode switches).
     */
    fun pickBestDisplayMode(
        supportedModes: List<DisplayModeSpec>,
        target: RefreshRateTarget,
        currentWidthPx: Int,
        currentHeightPx: Int,
    ): DisplayModeSpec? {
        val desiredHz = target.targetHz ?: return null
        if (supportedModes.isEmpty()) return null

        val sameRes = supportedModes.filter { it.widthPx == currentWidthPx && it.heightPx == currentHeightPx }
        val pool = sameRes.ifEmpty { supportedModes }

        // Prefer closest mode within tolerance; otherwise gracefully pick the highest rate <= desiredHz
        val near = pool.minByOrNull { abs(it.refreshRateHz - desiredHz) }
        if (near != null && abs(near.refreshRateHz - desiredHz) <= MODE_RATE_TOLERANCE_HZ) {
            return near
        }
        val atOrBelow = pool.filter { it.refreshRateHz <= desiredHz + 0.5f }.maxByOrNull { it.refreshRateHz }
        return atOrBelow ?: pool.minByOrNull { it.refreshRateHz }
    }

    /**
     * Returns true if [target] is genuinely backed by a supported display mode
     * within a small hardware tolerance (e.g., 119.88 Hz counts as 120 Hz).
     */
    fun isRefreshRateSupported(
        supportedModes: List<DisplayModeSpec>,
        target: RefreshRateTarget,
        currentWidthPx: Int,
        currentHeightPx: Int,
    ): Boolean {
        val desiredHz = target.targetHz ?: return true
        val sameRes = supportedModes.filter { it.widthPx == currentWidthPx && it.heightPx == currentHeightPx }
        val pool = sameRes.ifEmpty { supportedModes }
        return pool.any { abs(it.refreshRateHz - desiredHz) <= MODE_RATE_TOLERANCE_HZ }
    }

    /**
     * Computes target per-frame deadline in milliseconds from display refresh rate.
     */
    fun frameBudgetMs(refreshRateHz: Float): Float {
        val safeHz = if (refreshRateHz.isNaN() || refreshRateHz < 24f) 60f else refreshRateHz
        return 1000f / safeHz
    }

    /**
     * Computes p95 frame time (ms) from a bounded sample of recent frame durations.
     */
    fun percentile95Ms(samplesMs: List<Float>): Float {
        if (samplesMs.isEmpty()) return 0f
        val sorted = samplesMs.filter { it.isFinite() && it >= 0f }.sorted()
        if (sorted.isEmpty()) return 0f
        val idx = (ceil(sorted.size * 0.95) - 1.0).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}

object PerformancePrefs {
    private const val PREFS_NAME = "yoink_performance_prefs"
    private const val KEY_PROFILE = "profile"
    private const val KEY_REFRESH_TARGET = "refresh_rate_target"
    private const val KEY_BG_OPTIONAL_WORK = "background_optional_work"
    private const val KEY_FRAME_DIAGNOSTICS = "frame_diagnostics_enabled"

    private val _settings = MutableStateFlow(PerformanceSettings())
    val settings: StateFlow<PerformanceSettings> = _settings.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val profile =
                PerformanceProfile.entries.firstOrNull { it.name == sp.getString(KEY_PROFILE, null) }
                    ?: PerformanceProfile.BALANCED
            val target =
                RefreshRateTarget.entries.firstOrNull { it.name == sp.getString(KEY_REFRESH_TARGET, null) }
                    ?: RefreshRateTarget.AUTO
            _settings.value =
                PerformanceSettings(
                    profile = profile,
                    refreshRateTarget = target,
                    backgroundOptionalWorkEnabled = sp.getBoolean(KEY_BG_OPTIONAL_WORK, true),
                    frameDiagnosticsEnabled = sp.getBoolean(KEY_FRAME_DIAGNOSTICS, false),
                )
            loaded = true
        }
    }

    fun update(
        context: Context,
        transform: (PerformanceSettings) -> PerformanceSettings,
    ) {
        ensureLoaded(context)
        val updated = transform(_settings.value)
        _settings.value = updated
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILE, updated.profile.name)
            .putString(KEY_REFRESH_TARGET, updated.refreshRateTarget.name)
            .putBoolean(KEY_BG_OPTIONAL_WORK, updated.backgroundOptionalWorkEnabled)
            .putBoolean(KEY_FRAME_DIAGNOSTICS, updated.frameDiagnosticsEnabled)
            .apply()
    }

    fun resetToDefaults(context: Context) {
        val defaults = PerformanceSettings()
        _settings.value = defaults
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILE, defaults.profile.name)
            .putString(KEY_REFRESH_TARGET, defaults.refreshRateTarget.name)
            .putBoolean(KEY_BG_OPTIONAL_WORK, defaults.backgroundOptionalWorkEnabled)
            .putBoolean(KEY_FRAME_DIAGNOSTICS, defaults.frameDiagnosticsEnabled)
            .apply()
        loaded = true
    }
}
