@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.aedev.flow.ui.screens.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.ui.components.layout.LocalFlowBottomInsets
import io.github.aedev.flow.ui.components.shared.FlowActionButton
import io.github.aedev.flow.ui.components.shared.FlowMaxContentWidth

private val BarPadding = 20.dp
private val BarSpacing = 12.dp
private const val PERCENT = 100

/** Context-aware action bar supporting Download, Pause, Resume, Cancel, Verify, Permission, Install & Retry. */
@Composable
internal fun UpdateActionBar(
    stage: UpdateStage,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth().padding(bottom = LocalFlowBottomInsets.current.contentBottom),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.widthIn(max = FlowMaxContentWidth).fillMaxWidth().padding(BarPadding),
            horizontalArrangement = Arrangement.spacedBy(BarSpacing, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val secondaryLabel =
                when (stage) {
                    is UpdateStage.Downloading, is UpdateStage.Paused -> stringResource(R.string.cancel)
                    else -> stringResource(R.string.update_not_now)
                }
            TextButton(
                onClick = onSecondary,
                enabled = stage !is UpdateStage.Installing,
                modifier = Modifier.heightIn(min = ButtonDefaults.MediumContainerHeight),
            ) {
                Text(secondaryLabel)
            }
            val action = stage.action()
            val fill =
                when (stage) {
                    is UpdateStage.Downloading -> stage.progress ?: 0f
                    is UpdateStage.Paused -> stage.progress ?: 0f
                    is UpdateStage.Installing -> stage.progress ?: 0f
                    else -> null
                }
            FlowActionButton(
                text = action.label(),
                onClick = onPrimary,
                enabled = action.enabled,
                leading = action.icon,
                progress = fill?.let { { it } },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private class StageAction(
    val textOverride: String? = null,
    val labelRes: Int = 0,
    val icon: ImageVector?,
    val enabled: Boolean = true,
    val percent: Int? = null,
) {
    @Composable
    fun label(): String =
        when {
            textOverride != null -> textOverride
            percent != null -> stringResource(labelRes, percent)
            else -> stringResource(labelRes)
        }
}

private fun UpdateStage.action(): StageAction =
    when (this) {
        UpdateStage.Available -> {
            StageAction(labelRes = R.string.update_action_download, icon = Icons.Outlined.Download)
        }

        is UpdateStage.Downloading -> {
            val text = progress?.let { "Pause (${(it * PERCENT).toInt()}%)" } ?: "Pause"
            StageAction(textOverride = text, icon = Icons.Outlined.Pause)
        }

        is UpdateStage.Paused -> {
            val text = progress?.let { "Resume (${(it * PERCENT).toInt()}%)" } ?: "Resume"
            StageAction(textOverride = text, icon = Icons.Outlined.PlayArrow)
        }

        UpdateStage.Verifying -> {
            StageAction(labelRes = R.string.update_action_verifying, icon = Icons.Outlined.VerifiedUser, enabled = false)
        }

        UpdateStage.NeedsPermission -> {
            StageAction(labelRes = R.string.update_action_allow, icon = Icons.AutoMirrored.Outlined.OpenInNew)
        }

        UpdateStage.Ready -> {
            StageAction(labelRes = R.string.update_action_install, icon = Icons.Outlined.InstallMobile)
        }

        UpdateStage.Confirming -> {
            StageAction(labelRes = R.string.update_action_finish, icon = Icons.Outlined.InstallMobile)
        }

        is UpdateStage.Installing -> {
            StageAction(labelRes = R.string.update_action_installing, icon = null, enabled = false)
        }

        is UpdateStage.Failed -> {
            StageAction(labelRes = R.string.action_retry, icon = Icons.Outlined.Refresh)
        }
    }
