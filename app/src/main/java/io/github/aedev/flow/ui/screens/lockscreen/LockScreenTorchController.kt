/*
 * Safe CameraManager torch controller for the Yoink Immersive Lock Screen.
 * Uses CameraManager.setTorchMode (no runtime CAMERA permission required on API 23+)
 * and degrades gracefully when a device has no flash unit or the camera is busy.
 */
package io.github.aedev.flow.ui.screens.lockscreen

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class LockScreenTorchController(context: Context) {
    private val cameraManager: CameraManager? =
        runCatching { context.applicationContext.getSystemService(CameraManager::class.java) }.getOrNull()

    private val torchCameraId: String? = findTorchCameraId(cameraManager)

    private val _isAvailable = MutableStateFlow(torchCameraId != null)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _isTorchOn = MutableStateFlow(false)
    val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var callbackRegistered = false

    private val torchCallback =
        object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == torchCameraId) {
                    _isTorchOn.value = enabled
                    _errorMessage.value = null
                }
            }

            override fun onTorchModeUnavailable(cameraId: String) {
                if (cameraId == torchCameraId) {
                    _isTorchOn.value = false
                }
            }
        }

    fun start() {
        val manager = cameraManager ?: return
        if (torchCameraId == null || callbackRegistered) return
        runCatching {
            manager.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
            callbackRegistered = true
        }.onFailure {
            _isAvailable.value = false
        }
    }

    fun stop() {
        if (!callbackRegistered) return
        runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
        callbackRegistered = false
    }

    fun toggle() {
        val manager = cameraManager
        val cameraId = torchCameraId
        if (manager == null || cameraId == null) {
            _errorMessage.value = "Flashlight unavailable on this device"
            return
        }
        val next = !_isTorchOn.value
        try {
            manager.setTorchMode(cameraId, next)
            _isTorchOn.value = next
            _errorMessage.value = null
        } catch (e: CameraAccessException) {
            _errorMessage.value =
                when (e.reason) {
                    CameraAccessException.CAMERA_IN_USE,
                    CameraAccessException.MAX_CAMERAS_IN_USE,
                    -> "Flashlight in use by another app"
                    CameraAccessException.CAMERA_DISCONNECTED -> "Flashlight unavailable"
                    else -> "Could not toggle flashlight"
                }
        } catch (_: SecurityException) {
            _errorMessage.value = "Flashlight permission denied"
        } catch (_: IllegalArgumentException) {
            _isAvailable.value = false
            _errorMessage.value = "Flashlight unavailable on this device"
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    companion object {
        private fun findTorchCameraId(manager: CameraManager?): String? {
            if (manager == null) return null
            return runCatching {
                val ids = manager.cameraIdList
                ids.firstOrNull { id ->
                    val chars = manager.getCameraCharacteristics(id)
                    chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                        chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                } ?: ids.firstOrNull { id ->
                    manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
            }.getOrNull()
        }
    }
}
