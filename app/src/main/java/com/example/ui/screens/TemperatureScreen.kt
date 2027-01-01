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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppPreferences
import com.example.domain.model.DataSourceType
import com.example.domain.model.WarningRegistry
import com.example.ui.PhoneCareUiState
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryLineChart
import com.example.ui.components.thermalConditionColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils

@Composable
fun TemperatureScreen(
    state: PhoneCareUiState,
    preferences: AppPreferences,
    modifier: Modifier = Modifier,
) {
    val thermal = state.thermal
    val semantic = PhoneCareColors.semantic

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (thermal == null) {
            item {
                SectionCard { Text("Reading thermal telemetry…") }
            }
            return@LazyColumn
        }

        item {
            val statusColor = thermalConditionColor(thermal.thermalCondition)
            val isOverThreshold = (thermal.batteryTempC ?: 0f) >= preferences.thermalWarningThresholdC
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.DeviceThermostat, contentDescription = null, tint = statusColor)
                        Text("Thermal Monitor", style = MaterialTheme.typography.titleLarge)
                    }
                    StatusPill(text = thermal.thermalCondition.label, color = statusColor)
                }
                Text(
                    text = FormatUtils.formatTemperature(thermal.batteryTempC, preferences.tempUnit),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp,
                    color = if (isOverThreshold) semantic.warning else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = buildString {
                        append("Battery sensor")
                        append(if (thermal.isCharging) " · Charging" else " · Discharging")
                        if (isOverThreshold) append(" · Above alert threshold")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOverThreshold) semantic.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SectionCard {
                val values = state.liveBatteryTempHistory.map {
                    FormatUtils.convertTemperatureValue(it, preferences.tempUnit)
                }
                TelemetryLineChart(
                    values = values,
                    lineColor = semantic.warning,
                    unitLabel = preferences.tempUnit.symbol,
                    title = "Real-Time Battery Temperature",
                    emptyMessage = "Collecting temperature samples…",
                )
            }
        }

        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Available Thermal Sources", style = MaterialTheme.typography.titleMedium)
                    ContextualWarningIconButton(warning = WarningRegistry.thermalSelinux)
                }
                MetricReadoutRow(
                    label = "Battery Temperature",
                    value = FormatUtils.formatTemperature(thermal.batteryTempC, preferences.tempUnit),
                    sourceBadge = if (thermal.batteryTempC != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                )
                MetricReadoutRow(
                    label = "CPU Temperature",
                    value = FormatUtils.formatTemperature(thermal.cpuTempC, preferences.tempUnit),
                    valueColor = if (thermal.cpuTempC != null) MaterialTheme.colorScheme.onSurface else semantic.unsupported,
                    sourceBadge = thermal.cpuTempSource,
                )
                MetricReadoutRow(
                    label = "GPU Temperature",
                    value = FormatUtils.formatTemperature(thermal.gpuTempC, preferences.tempUnit),
                    valueColor = if (thermal.gpuTempC != null) MaterialTheme.colorScheme.onSurface else semantic.unsupported,
                    sourceBadge = thermal.gpuTempSource,
                )
                MetricReadoutRow(
                    label = "OS Thermal Status",
                    value = thermal.thermalCondition.label,
                    sourceBadge = if (thermal.thermalStatusCode >= 0) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                )
                MetricReadoutRow(
                    label = "Thermal Headroom (10s)",
                    value = thermal.thermalHeadroom?.let { "%.2f×".format(it) } ?: "Unavailable (API 30+ / OEM)",
                    sourceBadge = if (thermal.thermalHeadroom != null) DataSourceType.ESTIMATED else DataSourceType.UNSUPPORTED,
                )
            }
        }

        if (thermal.zones.isNotEmpty()) {
            item {
                SectionCard {
                    Text("Exposed Kernel Thermal Zones", style = MaterialTheme.typography.titleMedium)
                    thermal.zones.forEach { zone ->
                        MetricReadoutRow(
                            label = zone.name,
                            value = FormatUtils.formatTemperature(zone.temperatureC, preferences.tempUnit),
                            sourceBadge = zone.source,
                        )
                    }
                }
            }
        }

        item {
            SectionCard {
                Text("Cooling & Thermal Safety Tips", style = MaterialTheme.typography.titleMedium)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• Keep battery temperatures below 38–40 °C while fast charging.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("• Avoid running navigation or 3D games simultaneously on a hot charger.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("• Never place an overheating phone in a refrigerator or freezer (condensation damages electronics).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
