package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AppPreferences
import com.example.data.local.BatteryHistoryEntity
import com.example.domain.model.DataSourceType
import com.example.domain.model.SectorScanMode
import com.example.domain.model.SectorScanSession
import com.example.ui.PhoneCareUiState
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.ProgressMetricBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryLineChart
import com.example.ui.components.batteryHealthColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils

@Composable
fun BatteryCareScreen(
    state: PhoneCareUiState,
    preferences: AppPreferences,
    historyDb: List<BatteryHistoryEntity>,
    sectorScansDb: List<SectorScanSession> = emptyList(),
    onSelectSectorMode: (SectorScanMode) -> Unit = {},
    onStartSectorScan: () -> Unit = {},
    onPauseSectorScan: () -> Unit = {},
    onResumeSectorScan: () -> Unit = {},
    onStopSectorScan: () -> Unit = {},
    onSaveSectorScan: () -> Unit = {},
    onSelectSector: (Int) -> Unit = {},
    onDeleteSectorScan: (Long) -> Unit = {},
    onToggleCompareSectorScan: (Long) -> Unit = {},
    onClearSectorObservations: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Monitor", "Calibration", "History", "Scanner")
    val battery = state.battery
    val semantic = PhoneCareColors.semantic

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    modifier = Modifier.testTag("battery_tab_${title.lowercase()}"),
                    text = { Text(title, maxLines = 1) },
                )
            }
        }

        if (selectedTab == 3) {
            BatterySectorScannerContent(
                state = state,
                preferences = preferences,
                savedScans = sectorScansDb,
                onSelectMode = onSelectSectorMode,
                onStartScan = onStartSectorScan,
                onPauseScan = onPauseSectorScan,
                onResumeScan = onResumeSectorScan,
                onStopScan = onStopSectorScan,
                onSaveScan = onSaveSectorScan,
                onSelectSector = onSelectSector,
                onDeleteScan = onDeleteSectorScan,
                onToggleCompareScan = onToggleCompareSectorScan,
                onClearObservations = onClearSectorObservations,
                modifier = Modifier.fillMaxSize(),
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (battery == null) {
                item {
                    SectionCard {
                        Text("Reading Android BatteryManager…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                return@LazyColumn
            }

            when (selectedTab) {
                0 -> {
                    // Summary Hero Card
                    item {
                        val healthColor = batteryHealthColor(battery.healthRating)
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = "${battery.percentage}%",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 38.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${battery.statusLabel} · ${battery.plugTypeLabel}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusPill(
                                    text = "Health: ${battery.healthRating.label}",
                                    color = healthColor,
                                )
                            }
                            ProgressMetricBar(
                                label = "Charge Level",
                                valueText = battery.chargingTechLabel,
                                progress = battery.percentage / 100f,
                                color = if (battery.isCharging) semantic.cyanAccent else healthColor,
                            )
                        }
                    }

                    // Operating Condition Current Banner
                    item {
                        SectionCard {
                            Text(
                                text = if (battery.isCharging) "Operating Mode: Connected to Charger" else "Operating Mode: Running on Battery",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (battery.isCharging) semantic.cyanAccent else MaterialTheme.colorScheme.primary,
                            )
                            MetricReadoutRow(
                                label = "Instantaneous Current",
                                value = FormatUtils.formatCurrentMa(battery.currentNowMa),
                                valueColor = if (battery.currentNowMa != null) semantic.cyanAccent else semantic.unsupported,
                                sourceBadge = if (battery.currentNowMa != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                label = "Average Current",
                                value = FormatUtils.formatCurrentMa(battery.currentAvgMa),
                                sourceBadge = if (battery.currentAvgMa != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                label = "Current Direction",
                                value = battery.currentDirectionLabel,
                            )
                            MetricReadoutRow(
                                label = "Estimated Power",
                                value = battery.estimatedPowerWatts?.let { "%.2f W".format(it) } ?: "Unavailable",
                                sourceBadge = if (battery.estimatedPowerWatts != null) DataSourceType.ESTIMATED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                label = if (battery.isTimeToFull) "Est. Time to Full" else "Est. Remaining Time",
                                value = FormatUtils.formatDurationMinutes(battery.estimatedTimeMinutes),
                                sourceBadge = if (battery.estimatedTimeMinutes != null) DataSourceType.ESTIMATED else DataSourceType.UNSUPPORTED,
                            )
                        }
                    }

                    // Real-time Charts
                    item {
                        SectionCard {
                            val currentSeries = state.batterySamples.mapNotNull { it.currentMa }
                            TelemetryLineChart(
                                values = currentSeries,
                                lineColor = semantic.cyanAccent,
                                unitLabel = "mA",
                                title = "Real-Time Current Flow",
                                emptyMessage = "Collecting live current samples (or property unsupported by firmware).",
                            )
                            Spacer(Modifier.height(8.dp))
                            val voltageSeries = state.batterySamples.mapNotNull { it.voltageMv }
                            TelemetryLineChart(
                                values = voltageSeries,
                                lineColor = MaterialTheme.colorScheme.primary,
                                unitLabel = "mV",
                                title = "Battery Voltage",
                                emptyMessage = "Waiting for voltage readings…",
                            )
                            Spacer(Modifier.height(8.dp))
                            val tempSeries = state.batterySamples.mapNotNull { s ->
                                s.temperatureC?.let { FormatUtils.convertTemperatureValue(it, preferences.tempUnit) }
                            }
                            TelemetryLineChart(
                                values = tempSeries,
                                lineColor = semantic.warning,
                                unitLabel = preferences.tempUnit.symbol,
                                title = "Battery Temperature Trend",
                                emptyMessage = "Waiting for temperature readings…",
                            )
                        }
                    }

                    // Detailed Hardware Specs
                    item {
                        SectionCard {
                            Text("Battery Diagnostics Details", style = MaterialTheme.typography.titleMedium)
                            MetricReadoutRow("OS Health Status", battery.osHealthLabel, sourceBadge = DataSourceType.MANUFACTURER_REPORTED)
                            MetricReadoutRow(
                                "Voltage",
                                battery.voltageMv?.let { "$it mV (${"%.2f".format(it / 1000f)} V)" } ?: "Unavailable",
                                sourceBadge = if (battery.voltageMv != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                "Temperature",
                                FormatUtils.formatTemperature(battery.temperatureC, preferences.tempUnit),
                                sourceBadge = if (battery.temperatureC != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                "Charge Counter",
                                battery.chargeCounterMah?.let { "$it mAh" } ?: "Unavailable",
                                sourceBadge = if (battery.chargeCounterMah != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                "Design Capacity",
                                battery.estimatedDesignCapacityMah?.let { "$it mAh" } ?: "Unavailable",
                                sourceBadge = battery.estimatedCapacitySource,
                            )
                            MetricReadoutRow(
                                "Cycle Count",
                                battery.cycleCount?.toString() ?: "Unavailable (Android 14+ / OEM)",
                                sourceBadge = if (battery.cycleCount != null) DataSourceType.MANUFACTURER_REPORTED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                "Est. Degradation",
                                battery.estimatedDegradationPct?.let { "%.1f%% wear est.".format(it) } ?: "Needs ≥60% & counter",
                                sourceBadge = if (battery.estimatedDegradationPct != null) DataSourceType.ESTIMATED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow("Chemistry / Tech", battery.technology ?: "Unavailable")
                            MetricReadoutRow("Power Save Mode", if (battery.powerSaveMode) "Active" else "Off")
                        }
                    }

                    item {
                        DisclaimerBanner(
                            text = state.oemProfile?.currentReportingNote
                                ?: "Battery current, charge counter, and cycle count availability depends on your phone manufacturer's kernel implementation.",
                        )
                    }
                }

                1 -> {
                    val cal = state.calibrationAnalysis
                    item {
                        DisclaimerBanner(text = stringResource(R.string.msg_battery_calibration_disclaimer))
                    }
                    if (cal != null) {
                        item {
                            SectionCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Fuel-Gauge Consistency", style = MaterialTheme.typography.titleMedium)
                                    StatusPill(
                                        text = "${cal.accuracyScore}/100 · ${cal.consistencyLabel}",
                                        color = if (cal.accuracyScore >= 80) semantic.healthy else semantic.warning,
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text("Voltage ↔ Percentage Correlation", style = MaterialTheme.typography.titleSmall)
                                Text(cal.voltageStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MetricReadoutRow("Expected Range (${battery.percentage}%)", cal.voltageExpectedRangeMv)
                                MetricReadoutRow(
                                    "Sudden Jump Detected",
                                    if (cal.percentageJumpDetected) "Yes (monitor closely)" else "No jumps observed",
                                    valueColor = if (cal.percentageJumpDetected) semantic.warning else semantic.healthy,
                                )
                            }
                        }

                        item {
                            SectionCard {
                                Text("Sensor & Charging Behavior", style = MaterialTheme.typography.titleMedium)
                                Text(cal.sensorConsistencyNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(cal.chargingBehaviorNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        item {
                            SectionCard {
                                Text("Safe Battery Monitoring Reset Steps", style = MaterialTheme.typography.titleMedium)
                                cal.safeResetSteps.forEachIndexed { idx, step ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = "${idx + 1}.",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = semantic.cyanAccent,
                                        )
                                        Text(step, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }

                        item {
                            SectionCard {
                                Text("Safe Charging Best Practices", style = MaterialTheme.typography.titleMedium)
                                cal.recommendations.forEach { rec ->
                                    Text("• $rec", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (historyDb.isEmpty()) {
                        item {
                            SectionCard {
                                Text("No Battery History Logged Yet", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "PhoneCareCheck saves periodic real telemetry snapshots locally every 15 seconds while open. Keep the app open briefly to build your trend log.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(historyDb.take(40), key = { it.id }) { item ->
                            SectionCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = FormatUtils.formatTimestamp(item.timestampMs),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    StatusPill(
                                        text = "${item.percentage}% · ${item.statusLabel}",
                                        color = if (item.isCharging) semantic.cyanAccent else MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "I: ${FormatUtils.formatCurrentMa(item.currentMa)}",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                    Text(
                                        "V: ${item.voltageMv?.let { "$it mV" } ?: "N/A"}",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                    Text(
                                        "T: ${FormatUtils.formatTemperature(item.temperatureC, preferences.tempUnit)}",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}
