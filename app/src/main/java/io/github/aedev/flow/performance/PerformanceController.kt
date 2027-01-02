/*
 * Runtime controller connecting PerformancePrefs to Android Display.Mode,
 * app foreground state (for optional background work gating), and real
 * FrameMetricsMonitor diagnostics.
 *
 * Essential foreground services (Media3 playback, active downloads, and
 * playback notifications) are never interrupted when backgrounded.
 */
package io.github.aedev.flow.performance

import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.Display
import com.music.bitchord.ui.settings.BitChordMusicPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

data class DisplayCapabilities(
    val supportedModes: List<DisplayModeSpec> = emptyList(),
    val currentWidthPx: Int = 0,
    val currentHeightPx: Int = 0,
    val activeRefreshRateHz: Float = 60f,
    val appliedModeId: Int? = null,
)

object PerformanceController {
    private val frameMonitor = FrameMetricsMonitor()
    val frameDiagnostics: StateFlow<FrameDiagnosticsSnapshot> = frameMonitor.snapshot

    private val _displayCapabilities = MutableStateFlow(DisplayCapabilities())
    val displayCapabilities: StateFlow<DisplayCapabilities> = _displayCapabilities.asStateFlow()

    private val _isAppForeground = MutableStateFlow(true)
    val isAppForeground: StateFlow<Boolean> = _isAppForeground.asStateFlow()

    private var activityRef: WeakReference<Activity>? = null
    private var lastAppliedModeId: Int? = null

    fun attachActivity(activity: Activity) {
        PerformancePrefs.ensureLoaded(activity)
        activityRef = WeakReference(activity)
        refreshDisplayCapabilities(activity)
        applyRefreshRate(activity, PerformancePrefs.settings.value.refreshRateTarget)
        syncFrameMonitor(activity)
    }

    fun onActivityStart(activity: Activity) {
        _isAppForeground.value = true
        activityRef = WeakReference(activity)
        refreshDisplayCapabilities(activity)
        applyRefreshRate(activity, PerformancePrefs.settings.value.refreshRateTarget)
        syncFrameMonitor(activity)
    }

    fun onActivityStop(activity: Activity) {
        if (activityRef?.get() === activity) {
            _isAppForeground.value = false
            frameMonitor.stop()
        }
    }

    fun detachActivity(activity: Activity) {
        if (activityRef?.get() === activity) {
            frameMonitor.stop()
            activityRef = null
        }
    }

    /** True when optional (non-playback/non-download) UI or ambient background work may run. */
    fun shouldRunOptionalWork(): Boolean =
        _isAppForeground.value || PerformancePrefs.settings.value.backgroundOptionalWorkEnabled

    fun applyProfile(
        context: Context,
        profile: PerformanceProfile,
    ) {
        PerformancePrefs.update(context) {
            it.copy(
                profile = profile,
                refreshRateTarget = profile.recommendedRefreshRate,
                backgroundOptionalWorkEnabled = profile.optionalBackgroundWork,
            )
        }
        BitChordMusicPrefs.update(context) {
            it.copy(reduceDynamicBlur = profile.reduceDynamicBlur)
        }
        activityRef?.get()?.let { act ->
            applyRefreshRate(act, profile.recommendedRefreshRate)
        }
    }

    fun setRefreshRateTarget(
        context: Context,
        target: RefreshRateTarget,
    ) {
        PerformancePrefs.update(context) { it.copy(refreshRateTarget = target) }
        activityRef?.get()?.let { act ->
            applyRefreshRate(act, target)
        }
    }

    fun setBackgroundOptionalWorkEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        PerformancePrefs.update(context) { it.copy(backgroundOptionalWorkEnabled = enabled) }
    }

    fun setFrameDiagnosticsEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        PerformancePrefs.update(context) { it.copy(frameDiagnosticsEnabled = enabled) }
        activityRef?.get()?.let { act ->
            syncFrameMonitor(act)
        } ?: if (!enabled) {
            frameMonitor.stop()
        } else {
            Unit
        }
    }

    fun resetFrameDiagnostics() {
        frameMonitor.reset()
    }

    fun resetAll(context: Context) {
        PerformancePrefs.resetToDefaults(context)
        BitChordMusicPrefs.update(context) { it.copy(reduceDynamicBlur = false) }
        activityRef?.get()?.let { act ->
            applyRefreshRate(act, RefreshRateTarget.AUTO)
            syncFrameMonitor(act)
        }
    }

    @Suppress("DEPRECATION")
    private fun currentDisplay(activity: Activity): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { activity.display }.getOrNull()
        } else {
            activity.windowManager?.defaultDisplay
        }

    private fun refreshDisplayCapabilities(activity: Activity) {
        val display = currentDisplay(activity) ?: return
        val currentMode = display.mode
        val specs =
            display.supportedModes.map { mode ->
                DisplayModeSpec(
                    modeId = mode.modeId,
                    widthPx = mode.physicalWidth,
                    heightPx = mode.physicalHeight,
                    refreshRateHz = mode.refreshRate,
                )
            }
        frameMonitor.setTargetRefreshRate(currentMode.refreshRate)
        _displayCapabilities.value =
            DisplayCapabilities(
                supportedModes = specs,
                currentWidthPx = currentMode.physicalWidth,
                currentHeightPx = currentMode.physicalHeight,
                activeRefreshRateHz = currentMode.refreshRate,
                appliedModeId = lastAppliedModeId,
            )
    }

    private fun applyRefreshRate(
        activity: Activity,
        target: RefreshRateTarget,
    ) {
        val caps = _displayCapabilities.value
        val desiredMode =
            PerformanceMath.pickBestDisplayMode(
                supportedModes = caps.supportedModes,
                target = target,
                currentWidthPx = caps.currentWidthPx,
                currentHeightPx = caps.currentHeightPx,
            )
        val desiredModeId = desiredMode?.modeId ?: 0
        if (lastAppliedModeId == desiredModeId) return

        val attrs = activity.window?.attributes ?: return
        attrs.preferredDisplayModeId = desiredModeId
        activity.window.attributes = attrs
        lastAppliedModeId = desiredModeId

        val activeHz = desiredMode?.refreshRateHz ?: currentDisplay(activity)?.mode?.refreshRate ?: caps.activeRefreshRateHz
        frameMonitor.setTargetRefreshRate(activeHz)
        _displayCapabilities.value =
            caps.copy(
                activeRefreshRateHz = activeHz,
                appliedModeId = if (desiredModeId == 0) null else desiredModeId,
            )
    }

    private fun syncFrameMonitor(activity: Activity) {
        val enabled = PerformancePrefs.settings.value.frameDiagnosticsEnabled
        if (enabled && _isAppForeground.value) {
            activity.window?.let(frameMonitor::start)
        } else {
            frameMonitor.stop()
        }
    }
}
