package io.github.aedev.flow.ui.screens.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.aedev.flow.MainActivity
import io.github.aedev.flow.data.local.AppFontPreferences
import io.github.aedev.flow.data.local.LocalDataManager
import io.github.aedev.flow.performance.PerformancePrefs
import io.github.aedev.flow.player.EnhancedMusicPlayerManager
import io.github.aedev.flow.service.LockScreenPlayerLauncher
import io.github.aedev.flow.ui.startup.FlowTheme
import io.github.aedev.flow.ui.startup.themeSettings
import io.github.aedev.flow.ui.utils.AppMotionScale
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Yoink's immersive full-screen music player displayed over Android's native lock screen.
 * Never replaces or bypasses the system keyguard (PIN/pattern/password/biometric);
 * unlocking or launching Yoink always routes through [KeyguardManager.requestDismissKeyguard].
 */
@AndroidEntryPoint
class LockScreenPlayerActivity : ComponentActivity() {
    @Inject
    lateinit var appFontPreferences: AppFontPreferences

    @Inject
    lateinit var motionScale: AppMotionScale

    private val torchController by lazy { LockScreenTorchController(this) }

    private val screenEvents =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                if (intent.action == Intent.ACTION_USER_PRESENT || !keyguardLocked()) finish()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LockScreenPrefs.ensureLoaded(applicationContext)
        PerformancePrefs.ensureLoaded(applicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val screenFilter =
            IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_ON)
            }
        ContextCompat.registerReceiver(this, screenEvents, screenFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        observeKeepScreenAwake()
        finishWhenMusicStops()
        torchController.start()

        val theme = LocalDataManager(applicationContext).themeSettings(appFontPreferences)
        motionScale.install(this)
        setContent {
            val settings = theme.collectAsState(initial = null).value ?: return@setContent
            FlowTheme(settings) {
                LockScreenPlayerScreen(
                    torchController = torchController,
                    onUnlock = ::unlock,
                    onOpenApp = ::unlockAndOpenYoink,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        torchController.start()
        finishIfUnlocked()
    }

    override fun onStop() {
        torchController.stop()
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) finishIfUnlocked()
    }

    override fun onDestroy() {
        torchController.stop()
        runCatching { unregisterReceiver(screenEvents) }
        super.onDestroy()
    }

    private fun observeKeepScreenAwake() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                LockScreenPrefs.settings
                    .map { it.keepScreenAwake }
                    .distinctUntilChanged()
                    .collect { keepAwake ->
                        if (keepAwake) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
            }
        }
    }

    private fun finishWhenMusicStops() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(EnhancedMusicPlayerManager.currentTrack, LockScreenPlayerLauncher.serviceAlive) { track, alive ->
                    track == null || !alive
                }.collect { stopped -> if (stopped) finish() }
            }
        }
    }

    private fun keyguardLocked() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun finishIfUnlocked() {
        val interactive = getSystemService(PowerManager::class.java)?.isInteractive == true
        if (interactive && !keyguardLocked()) finish()
    }

    private fun unlock() {
        if (!keyguardLocked()) {
            finish()
            return
        }
        val keyguard = getSystemService(KeyguardManager::class.java) ?: run {
            finish()
            return
        }
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = finish()

                override fun onDismissError() {
                    if (!keyguardLocked()) finish()
                }
            },
        )
    }

    private fun unlockAndOpenYoink() {
        val launchApp: () -> Unit = {
            val intent =
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("open_music_player", true)
                }
            runCatching { startActivity(intent) }
            finish()
        }
        if (!keyguardLocked()) {
            launchApp()
            return
        }
        val keyguard = getSystemService(KeyguardManager::class.java) ?: run {
            finish()
            return
        }
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = launchApp()

                override fun onDismissError() {
                    if (!keyguardLocked()) launchApp()
                }
            },
        )
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, LockScreenPlayerActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
