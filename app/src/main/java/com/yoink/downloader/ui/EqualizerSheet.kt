package com.yoink.downloader.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yoink.downloader.designsystem.YoinkChipButton
import com.yoink.downloader.playback.AudioEnhancementState
import com.yoink.downloader.playback.EqPresets

private val BAND_LABELS = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    state: AudioEnhancementState,
    onUpdate: (AudioEnhancementState) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Audio & Equalizer",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Device AudioEffect DSP · ${if (state.enabled) "Active" else "Bypassed"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = { onUpdate(state.copy(enabled = it)) },
                )
            }

            // Preset chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EqPresets.ALL.forEach { preset ->
                    YoinkChipButton(
                        label = preset.name,
                        selected = state.presetName == preset.name,
                        onClick = {
                            onUpdate(
                                state.copy(
                                    enabled = true,
                                    presetName = preset.name,
                                    bandsMb = preset.bandsMb,
                                )
                            )
                        },
                    )
                }
            }

            // 5-band sliders
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "EQUALIZER BANDS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BAND_LABELS.forEachIndexed { idx, label ->
                    val currentMb = state.bandsMb.getOrElse(idx) { 0 }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                        Slider(
                            value = currentMb.toFloat(),
                            onValueChange = { v ->
                                val next = state.bandsMb.toMutableList()
                                while (next.size < 5) next.add(0)
                                next[idx] = v.toInt()
                                onUpdate(state.copy(enabled = true, presetName = "Custom", bandsMb = next))
                            },
                            valueRange = -1000f..1000f,
                            enabled = state.enabled,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${if (currentMb >= 0) "+" else ""}${currentMb / 100} dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }

            // Bass Boost, Virtualizer, Loudness
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ENHANCEMENTS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                EffectSliderRow(
                    label = "Bass Boost",
                    value = state.bassBoost / 1000f,
                    valueText = "${state.bassBoost / 10}%",
                    enabled = state.enabled,
                    onValueChange = { onUpdate(state.copy(bassBoost = (it * 1000).toInt())) },
                )
                EffectSliderRow(
                    label = "Spatial Virtualizer",
                    value = state.virtualizer / 1000f,
                    valueText = "${state.virtualizer / 10}%",
                    enabled = state.enabled,
                    onValueChange = { onUpdate(state.copy(virtualizer = (it * 1000).toInt())) },
                )
                EffectSliderRow(
                    label = "Loudness Normalization",
                    value = state.loudnessGainMb / 1200f,
                    valueText = "+${String.format("%.1f", state.loudnessGainMb / 100f)} dB",
                    enabled = state.enabled,
                    onValueChange = { onUpdate(state.copy(loudnessGainMb = (it * 1200).toInt())) },
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun EffectSliderRow(
    label: String,
    value: Float,
    valueText: String,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(text = valueText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}
