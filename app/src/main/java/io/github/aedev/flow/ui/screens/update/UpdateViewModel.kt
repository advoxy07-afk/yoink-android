package io.github.aedev.flow.ui.screens.update

import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.update.AppRelease
import io.github.aedev.flow.data.update.ReleaseNotes
import io.github.aedev.flow.data.update.UpdateChannel
import io.github.aedev.flow.data.update.UpdateCheckStatus
import io.github.aedev.flow.data.update.UpdateRepository
import io.github.aedev.flow.data.update.parseReleaseNotes
import io.github.aedev.flow.updater.AppUpdateInstaller
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STOP_TIMEOUT_MS = 5_000L

@Immutable
data class UpdateUiState(
    val release: AppRelease? = null,
    val notes: ReleaseNotes? = null,
    val stage: UpdateStage = UpdateStage.Available,
    val loading: Boolean = false,
    val channel: UpdateChannel = UpdateChannel.STABLE,
    val autoCheckEnabled: Boolean = true,
    val lastCheckMs: Long = 0L,
    val checkStatus: UpdateCheckStatus = UpdateCheckStatus.Idle,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UpdateViewModel
    @Inject
    constructor(
        private val updates: UpdateRepository,
        private val installer: AppUpdateInstaller,
        private val preferences: PlayerPreferences,
    ) : ViewModel() {
        private val canInstall = MutableStateFlow(installer.canInstall())
        private val loading = MutableStateFlow(updates.latest.value == null)

        val state: StateFlow<UpdateUiState> =
            combine(
                combine(
                    updates.latest.flatMapLatest { release ->
                        if (release == null) {
                            flowOf(Triple<AppRelease?, ReleaseNotes?, UpdateStage>(null, null, UpdateStage.Available))
                        } else {
                            val notes = parseReleaseNotes(release.notes)
                            combine(
                                installer.state(release.version, release.apk?.sizeBytes ?: 0L),
                                canInstall,
                                installer.installPhase,
                            ) { download, allowed, install ->
                                Triple(release, notes, updateStage(download, allowed, install))
                            }
                        }
                    },
                    loading,
                    updates.channel,
                ) { tuple, isLoading, ch -> Triple(tuple, isLoading, ch) },
                updates.autoCheckEnabled,
                updates.lastCheckMs,
                updates.checkStatus,
            ) { (tuple, isLoading, ch), autoCheck, lastMs, status ->
                val (release, notes, stage) = tuple
                UpdateUiState(
                    release = release,
                    notes = notes,
                    stage = stage,
                    loading = isLoading && release == null,
                    channel = ch,
                    autoCheckEnabled = autoCheck,
                    lastCheckMs = lastMs,
                    checkStatus = status,
                )
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                UpdateUiState(loading = loading.value),
            )

        init {
            if (loading.value) {
                checkNow()
            }
        }

        fun checkNow() {
            viewModelScope.launch {
                loading.value = true
                runCatching { updates.fetch() }
                loading.value = false
            }
        }

        fun setChannel(channel: UpdateChannel) {
            updates.setChannel(channel)
            checkNow()
        }

        fun setAutoCheckEnabled(enabled: Boolean) {
            updates.setAutoCheckEnabled(enabled)
        }

        /** Runs the primary action offered by the current stage (Download, Pause, Resume, Install, Retry). */
        fun primaryAction() {
            val current = state.value
            val release = current.release ?: return
            when (val stage = current.stage) {
                UpdateStage.Available -> installer.download(release, resume = false)
                is UpdateStage.Downloading -> installer.pause()
                is UpdateStage.Paused -> installer.download(release, resume = true)
                is UpdateStage.Failed -> if (stage.retriesInstall) install(release) else installer.download(release, resume = true)
                UpdateStage.Ready, UpdateStage.Confirming -> install(release)
                else -> Unit
            }
        }

        fun cancelDownload() {
            installer.cancel(state.value.release?.version)
        }

        fun installPermissionIntent(): Intent = installer.installPermissionIntent()

        fun confirmationIntent(): Intent? = installer.confirmationIntent()

        fun skip() {
            val release = state.value.release ?: return
            viewModelScope.launch { updates.skip(release.version) }
            installer.cancel(release.version)
        }

        fun stopOpeningAtLaunch() {
            viewModelScope.launch { preferences.setUpdatePageOnLaunch(false) }
        }

        fun onResume() {
            canInstall.value = installer.canInstall()
            installer.reconcile()
        }

        private fun install(release: AppRelease) {
            viewModelScope.launch { installer.install(release.version) }
        }
    }
