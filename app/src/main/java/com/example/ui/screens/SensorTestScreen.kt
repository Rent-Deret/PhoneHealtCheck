package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.PhoneCareUiState
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import java.util.Locale

@Composable
fun SensorTestScreen(
    state: PhoneCareUiState,
    categoryLabel: (Int) -> String,
    onSelectSensor: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = PhoneCareColors.semantic
    val activeSensor = state.sensors.firstOrNull { it.type == state.activeSensorType }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Active Live Sensor Card
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeSensor?.let { categoryLabel(it.type) } ?: "Select a Sensor",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (activeSensor != null) {
                            Text(
                                text = "${activeSensor.name} · ${activeSensor.vendor}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    StatusPill(
                        text = if (state.activeSensorReading != null) "LIVE" else "WAIT",
                        color = if (state.activeSensorReading != null) semantic.healthy else semantic.warning,
                    )
                }

                val reading = state.activeSensorReading
                if (reading == null) {
                    Text(
                        text = "Move, tilt, or cover the sensor to trigger events. Some sensors (like step counter or proximity) only emit values when state changes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    reading.values.take(6).forEachIndexed { idx, value ->
                        val axisLabel = when (idx) {
                            0 -> "Axis X / Value 0"
                            1 -> "Axis Y / Value 1"
                            2 -> "Axis Z / Value 2"
                            else -> "Value $idx"
                        }
                        MetricReadoutRow(
                            label = axisLabel,
                            value = String.format(Locale.US, "%.4f", value),
                            valueColor = semantic.cyanAccent,
                        )
                    }
                    MetricReadoutRow(
                        label = "Reported Accuracy",
                        value = when (reading.accuracy) {
                            3 -> "High"
                            2 -> "Medium"
                            1 -> "Low"
                            else -> "Unreliable / N/A"
                        },
                    )
                }
            }
        }

        item {
            Text(
                text = "Detected Sensors (${state.sensors.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        if (state.sensors.isEmpty()) {
            item {
                SectionCard {
                    Text("No sensors reported by Android SensorManager on this device.")
                }
            }
        } else {
            items(state.sensors, key = { "${it.type}_${it.name}" }) { sensor ->
                val isSelected = sensor.type == state.activeSensorType
                SectionCard(
                    onClick = { onSelectSensor(sensor.type) },
                    containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    borderColor = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    modifier = Modifier.testTag("sensor_item_${sensor.type}"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(categoryLabel(sensor.type), style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${sensor.name} · ${sensor.vendor}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isSelected) {
                            StatusPill(text = "Active", color = semantic.cyanAccent)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Range: ${String.format(Locale.US, "%.1f", sensor.maxRange)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Power: ${String.format(Locale.US, "%.2f", sensor.powerMa)} mA",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
