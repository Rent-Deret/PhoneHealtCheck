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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AppPreferences
import com.example.data.local.BatteryHistoryEntity
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DataSourceType
import com.example.domain.model.SectorRunState
import com.example.domain.model.SourceConfidence
import com.example.domain.model.WarningRegistry
import com.example.ui.PhoneCareUiState
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.ExpandableMeasuredMetricRow
import com.example.ui.components.KernelAccessMatrixCard
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.ProgressMetricBar
import com.example.ui.components.SectionCard
import com.example.ui.components.SourceConfidenceBadge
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
    onStartBatteryScan: () -> Unit = {},
    onPauseBatteryScan: () -> Unit = {},
    onResumeBatteryScan: () -> Unit = {},
    onStopBatteryScan: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Monitor", "Calibration", "History")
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

                    // Detailed Hardware Specs (Expandable multi-layer source + confidence metadata)
                    item {
                        val report = state.batteryReport
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Battery Diagnostics Details", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Tap any row",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (report != null && !report.healthCalculation.hasReliableHealth) {
                                Text(
                                    text = report.healthCalculation.displayStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = semantic.warning,
                                )
                            }
                            if (report != null && report.metrics.isNotEmpty()) {
                                report.metrics.forEachIndexed { idx, metric ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    }
                                    ExpandableMeasuredMetricRow(metric = metric)
                                }
                            } else {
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
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            MetricReadoutRow("Chemistry / Tech", battery.technology ?: "Unavailable")
                            MetricReadoutRow("Power Save Mode", if (battery.powerSaveMode) "Active" else "Off")
                        }
                    }

                    // Layer 2 Read-Only Linux Kernel Probe Matrix
                    if (state.kernelSnapshot.probes.isNotEmpty()) {
                        item {
                            KernelAccessMatrixCard(
                                snapshot = state.kernelSnapshot,
                                infoWarning = WarningRegistry.batteryKernelAccess(state.oemProfile?.currentReportingNote),
                            )
                        }
                    } else {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Kernel & Hardware Access",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                ContextualWarningIconButton(
                                    warning = WarningRegistry.batteryKernelAccess(state.oemProfile?.currentReportingNote),
                                )
                            }
                        }
                    }
                }

                1 -> {
                    val cal = state.calibrationAnalysis
                    val chargingSamples = state.batterySamples.filter { it.isCharging }
                    val dischargingSamples = state.batterySamples.filter { !it.isCharging }
                    val avgChargeMa = chargingSamples.mapNotNull { it.currentMa }.takeIf { it.isNotEmpty() }?.average()?.toInt()
                    val avgDischargeMa = dischargingSamples.mapNotNull { it.currentMa }.takeIf { it.isNotEmpty() }?.average()?.toInt()
                    val anomalies = state.batteryReport?.anomalies.orEmpty()

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Calibration Diagnostics",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            ContextualWarningIconButton(warning = WarningRegistry.batteryCalibration)
                        }
                    }

                    // STAGE 1 — Baseline Measurement
                    item {
                        CalibrationStageHeader(
                            stageNumber = 1,
                            title = "Baseline Measurement",
                            subtitle = "Live hardware snapshot from Android BatteryManager",
                            accent = semantic.info,
                        )
                    }
                    item {
                        SectionCard {
                            MetricReadoutRow(
                                label = "Current Charge (SoC)",
                                value = "${battery.percentage}% (${battery.statusLabel})",
                                sourceBadge = DataSourceType.MEASURED,
                            )
                            MetricReadoutRow(
                                label = "Baseline Voltage",
                                value = battery.voltageMv?.let { "$it mV" } ?: "Unavailable",
                                sourceBadge = if (battery.voltageMv != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                label = "Baseline Current",
                                value = FormatUtils.formatCurrentMa(battery.currentNowMa),
                                valueColor = if (battery.currentNowMa != null) semantic.cyanAccent else semantic.unsupported,
                                sourceBadge = if (battery.currentNowMa != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                label = "Battery Temperature",
                                value = FormatUtils.formatTemperature(battery.temperatureC, preferences.tempUnit),
                                sourceBadge = if (battery.temperatureC != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                label = "OS Health Flag",
                                value = battery.osHealthLabel,
                                sourceBadge = DataSourceType.MANUFACTURER_REPORTED,
                            )
                            MetricReadoutRow(
                                label = "Charge Counter",
                                value = battery.chargeCounterMah?.let { "$it mAh" } ?: "Unavailable",
                                sourceBadge = if (battery.chargeCounterMah != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                label = "Cycle Count",
                                value = battery.cycleCount?.toString() ?: "Unsupported by OS/OEM",
                                sourceBadge = if (battery.cycleCount != null) DataSourceType.MANUFACTURER_REPORTED else DataSourceType.UNSUPPORTED,
                            )
                        }
                    }

                    // STAGE 2 — Real-Observation Battery Scan (no virtual block grid)
                    item {
                        CalibrationStageHeader(
                            stageNumber = 2,
                            title = "Battery Scan",
                            subtitle = "Multi-sample telemetry observation using real Android APIs",
                            accent = semantic.cyanAccent,
                        )
                    }
                    item {
                        BatteryScanPanel(
                            state = state,
                            battery = battery,
                            savedHistoryCount = historyDb.size,
                            preferences = preferences,
                            anomalies = anomalies,
                            onStart = onStartBatteryScan,
                            onPause = onPauseBatteryScan,
                            onResume = onResumeBatteryScan,
                            onStop = onStopBatteryScan,
                        )
                    }

                    // STAGE 3 — Charging & Discharging Analysis
                    item {
                        CalibrationStageHeader(
                            stageNumber = 3,
                            title = "Charging & Discharging Analysis",
                            subtitle = "Session current stability and sensor behavior",
                            accent = semantic.healthy,
                        )
                    }
                    item {
                        SectionCard {
                            Text("Sensor & Charging Behavior", style = MaterialTheme.typography.titleMedium)
                            MetricReadoutRow("Charging Samples", "${chargingSamples.size} live points")
                            MetricReadoutRow(
                                "Avg Charging Current",
                                avgChargeMa?.let { FormatUtils.formatCurrentMa(it) } ?: "No charging samples yet",
                            )
                            MetricReadoutRow("Discharging Samples", "${dischargingSamples.size} live points")
                            MetricReadoutRow(
                                "Avg Discharging Current",
                                avgDischargeMa?.let { FormatUtils.formatCurrentMa(it) } ?: "No discharge samples yet",
                            )
                            if (cal != null) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text(cal.sensorConsistencyNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(cal.chargingBehaviorNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    // STAGE 4 — Calibration Consistency Analysis (preserves all existing Calibration guidance)
                    item {
                        CalibrationStageHeader(
                            stageNumber = 4,
                            title = "Calibration Consistency Analysis",
                            subtitle = "Voltage ↔ percentage correlation & safe calibration steps",
                            accent = semantic.warning,
                        )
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

                    // STAGE 5 — Final Diagnostic Report
                    item {
                        val totalRealSamples = state.batterySamples.size + state.sectorObservationCount + historyDb.size
                        val overallTone = when {
                            anomalies.size >= 2 -> semantic.serious
                            anomalies.isNotEmpty() -> semantic.warning
                            totalRealSamples >= 3 -> semantic.healthy
                            else -> semantic.unsupported
                        }
                        CalibrationStageHeader(
                            stageNumber = 5,
                            title = "Final Diagnostic Report",
                            subtitle = "Combined calibration & real observation summary",
                            accent = overallTone,
                        )
                    }
                    item {
                        val totalRealSamples = state.batterySamples.size + state.sectorObservationCount + historyDb.size
                        val healthCalc = state.batteryReport?.healthCalculation
                        val overallTone = when {
                            anomalies.size >= 2 -> semantic.serious
                            anomalies.isNotEmpty() -> semantic.warning
                            totalRealSamples >= 3 -> semantic.healthy
                            else -> semantic.unsupported
                        }
                        val verdictLabel = when {
                            anomalies.size >= 2 -> "Multiple Anomalies"
                            anomalies.isNotEmpty() -> "Anomaly Observed"
                            totalRealSamples < 3 -> "Collecting More Samples"
                            else -> "Stable Observations"
                        }
                        SectionCard(borderColor = overallTone.copy(alpha = 0.55f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Battery Diagnostic Summary", style = MaterialTheme.typography.titleMedium)
                                StatusPill(text = verdictLabel, color = overallTone)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MetricReadoutRow(
                                "Fuel-Gauge Score",
                                cal?.let { "${it.accuracyScore}/100 (${it.consistencyLabel})" } ?: "Calculating…",
                            )
                            MetricReadoutRow(
                                "Health Assessment",
                                healthCalc?.displayStatus ?: battery.healthRating.label,
                            )
                            MetricReadoutRow(
                                "Real Samples (Session / Saved)",
                                "${state.batterySamples.size} / ${state.sectorObservationCount + historyDb.size}",
                            )
                            MetricReadoutRow(
                                "Anomalies Detected",
                                if (anomalies.isEmpty()) "None in observed data" else "${anomalies.size} issue(s)",
                                valueColor = if (anomalies.isEmpty()) semantic.healthy else semantic.warning,
                            )
                            Text(
                                text = "PhoneCareCheck aggregates multiple timestamped Android BatteryManager readings and never forces deep discharge to 0% or draws conclusions from a single sample.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Counter: ${item.chargeCounterMah?.let { "$it mAh" } ?: "N/A"} · ${item.sourceName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val conf = runCatching { SourceConfidence.valueOf(item.confidenceName) }
                                        .getOrDefault(SourceConfidence.UNAVAILABLE)
                                    SourceConfidenceBadge(confidence = conf)
                                }
                                if (item.anomaliesSummary.isNotBlank()) {
                                    Text(
                                        text = "Anomaly: ${item.anomaliesSummary}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.warning,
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

@Composable
private fun CalibrationStageHeader(
    stageNumber: Int,
    title: String,
    subtitle: String,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = accent.copy(alpha = 0.16f),
        ) {
            Text(
                text = "STAGE $stageNumber",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = accent,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BatteryScanPanel(
    state: PhoneCareUiState,
    battery: BatteryTelemetry,
    savedHistoryCount: Int,
    preferences: AppPreferences,
    anomalies: List<String>,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    val semantic = PhoneCareColors.semantic
    val runState = state.sectorRunState
    val isScanning = runState == SectorRunState.SCANNING
    val isPaused = runState == SectorRunState.PAUSED
    val samples = state.batterySamples
    val minSoc = samples.minOfOrNull { it.percentage }
    val maxSoc = samples.maxOfOrNull { it.percentage }
    val voltages = samples.mapNotNull { it.voltageMv }
    val currents = samples.mapNotNull { it.currentMa }
    val temps = samples.mapNotNull { it.temperatureC }
    val lastTimestamp = samples.lastOrNull()?.timestampMs ?: battery.timestampMs

    val statusColor = when (runState) {
        SectorRunState.SCANNING -> semantic.cyanAccent
        SectorRunState.PAUSED -> semantic.warning
        SectorRunState.COMPLETED -> semantic.healthy
        SectorRunState.STOPPED, SectorRunState.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    SectionCard(borderColor = if (isScanning) semantic.cyanAccent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Real-Observation Battery Scan", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Last updated: ${FormatUtils.formatTimeShort(lastTimestamp)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                text = when (runState) {
                    SectorRunState.SCANNING -> "Scanning"
                    SectorRunState.PAUSED -> "Paused"
                    SectorRunState.COMPLETED -> "Recorded"
                    SectorRunState.STOPPED -> "Stopped"
                    SectorRunState.IDLE -> "Idle"
                },
                color = statusColor,
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

        MetricReadoutRow(
            label = "Session / Saved Observations",
            value = "${samples.size} live · ${state.sectorObservationCount + savedHistoryCount} stored",
            sourceBadge = DataSourceType.MEASURED,
        )
        MetricReadoutRow(
            label = "Observed SoC Span",
            value = if (minSoc != null && maxSoc != null) "$minSoc% – $maxSoc%" else "${battery.percentage}%",
        )
        MetricReadoutRow(
            label = "Voltage Range",
            value = if (voltages.isNotEmpty()) {
                "${voltages.min().toInt()} – ${voltages.max().toInt()} mV"
            } else "Unsupported / Unavailable",
            sourceBadge = if (voltages.isNotEmpty()) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
        )
        MetricReadoutRow(
            label = "Current Range",
            value = if (currents.isNotEmpty()) {
                "${FormatUtils.formatCurrentMa(currents.min().toInt())} to ${FormatUtils.formatCurrentMa(currents.max().toInt())}"
            } else "Unsupported / Unavailable",
            sourceBadge = if (currents.isNotEmpty()) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
        )
        MetricReadoutRow(
            label = "Temperature Range",
            value = if (temps.isNotEmpty()) {
                "${FormatUtils.formatTemperature(temps.min(), preferences.tempUnit)} – ${FormatUtils.formatTemperature(temps.max(), preferences.tempUnit)}"
            } else "Unsupported / Unavailable",
            sourceBadge = if (temps.isNotEmpty()) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
        )
        MetricReadoutRow(
            label = "Elapsed Scan Time",
            value = "${state.sectorScanElapsedMs / 1000L}s",
        )

        if (samples.size < 3) {
            Text(
                text = "Collecting multi-sample evidence (${samples.size}/3 minimum). A single measurement is never treated as a final battery diagnosis.",
                style = MaterialTheme.typography.bodySmall,
                color = semantic.warning,
            )
        }

        if (anomalies.isNotEmpty()) {
            anomalies.forEach { anomaly ->
                Text(
                    text = "• $anomaly",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.warning,
                )
            }
        }

        state.sectorScanMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                isScanning -> {
                    OutlinedButton(
                        onClick = onPause,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("battery_scan_pause_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Pause")
                    }
                    Button(
                        onClick = onStop,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("battery_scan_stop_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Stop & Save")
                    }
                }
                isPaused -> {
                    Button(
                        onClick = onResume,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("battery_scan_resume_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Resume")
                    }
                    OutlinedButton(
                        onClick = onStop,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("battery_scan_stop_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Stop & Save")
                    }
                }
                else -> {
                    Button(
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("battery_scan_start_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Start Battery Scan")
                    }
                }
            }
        }
    }
}

