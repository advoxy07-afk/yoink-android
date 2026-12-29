package io.github.aedev.flow.ui.screens.settings.appearance.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.R
import io.github.aedev.flow.ui.components.settings.SettingsPage
import io.github.aedev.flow.ui.components.settings.SettingsTarget
import io.github.aedev.flow.ui.components.settings.group
import io.github.aedev.flow.ui.components.settings.switch
import io.github.aedev.flow.ui.components.settings.toggleGroup
import io.github.aedev.flow.ui.components.shared.FlowToggleOption
import io.github.aedev.flow.ui.screens.settings.index.ThemeIndex
import io.github.aedev.flow.ui.theme.FlowPalettes
import io.github.aedev.flow.ui.theme.ThemeMode
import io.github.aedev.flow.ui.theme.ThemeVariant

/**
 * Yoink's single signature theme (matching the dark slate-indigo / lavender palette)
 * with Follow System, Dark, and Light mode only.
 */
@Composable
internal fun ThemeScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
    onNavigate: (SettingsTarget) -> Unit,
    viewModel: ThemeViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isSystemDark = isSystemInDarkTheme()

    val modeOptions =
        listOf(
            FlowToggleOption(ThemeVariant.DARK, stringResource(R.string.appearance_variant_dark)),
            FlowToggleOption(ThemeVariant.LIGHT, stringResource(R.string.appearance_variant_light)),
        )
    val previewVariant =
        when {
            settings.followsSystem -> if (isSystemDark) ThemeVariant.DARK else ThemeVariant.LIGHT
            settings.variant == ThemeVariant.LIGHT -> ThemeVariant.LIGHT
            else -> ThemeVariant.DARK
        }
    val paletteColors = FlowPalettes.forMode(ThemeMode.CATPPUCCIN).colorsFor(previewVariant)

    SettingsPage(
        title = stringResource(R.string.settings_item_theme),
        onBack = onBack,
        highlight = highlight,
    ) {
        item("theme.preview") {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(paletteColors.background)
                        .border(1.dp, paletteColors.outline, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (previewVariant == ThemeVariant.DARK) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                    contentDescription = null,
                    tint = paletteColors.primary,
                    modifier = Modifier.size(28.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (previewVariant == ThemeVariant.DARK) "Yoink Dark" else "Yoink Light",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = paletteColors.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (settings.followsSystem) "Following system appearance" else "Applied across Yoink",
                        style = MaterialTheme.typography.bodySmall,
                        color = paletteColors.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(paletteColors.primary, paletteColors.secondary, paletteColors.surface).forEach { swatch ->
                        Box(
                            modifier =
                                Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(0.5.dp, Color.White.copy(alpha = 0.2f), CircleShape),
                        )
                    }
                }
            }
        }
        group(key = "theme.mode") {
            switch(
                ThemeIndex.followSystem,
                checked = settings.followsSystem,
                onCheckedChange = { viewModel.setFollowSystem(it, isSystemDark) },
            )
            if (!settings.followsSystem) {
                toggleGroup(
                    ThemeIndex.style,
                    modeOptions,
                    if (settings.variant == ThemeVariant.LIGHT) ThemeVariant.LIGHT else ThemeVariant.DARK,
                    { variant ->
                        viewModel.setTheme(ThemeMode.CATPPUCCIN)
                        viewModel.setVariant(variant)
                    },
                )
            }
        }
    }
}
