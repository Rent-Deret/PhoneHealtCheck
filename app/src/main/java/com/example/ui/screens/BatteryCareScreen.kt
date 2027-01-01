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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppPreferences
import com.example.data.local.BatteryHistoryEntity
import com.example.domain.engine.BatteryUsageCalculator
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DataSourceType
import com.example.domain.model.SectorRunState
import com.example.domain.model.WarningRegistry
import com.example.ui.PhoneCareUiState
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.DataSourceBadge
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
            modifier = Modifier
                .fillMaxSize()
                .testTag("battery_care_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (battery == null) {
                item {
                    SectionCard {
                        Text("Reading battery telemetry…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                return@LazyColumn
            }

            when (selectedTab) {
                0 -> {
                    val instantPower = BatteryUsageCalculator.calculateInstantPower(
                        voltageMv = battery.voltageMv,
                        currentMa = battery.currentNowMa,
                        isCharging = battery.isCharging,
                    )
                    val powerSeries = BatteryUsageCalculator.calculatePowerSeriesWatts(state.batterySamples)
                    val avgChargePower = BatteryUsageCalculator.calculateAveragePowerWatts(state.batterySamples, charging = true)
                    val avgDischargePower = BatteryUsageCalculator.calculateAveragePowerWatts(state.batterySamples, charging = false)
                    val usageRate = BatteryUsageCalculator.calculateUsageRate(
                        liveSamples = state.batterySamples,
                        historyRecords = historyDb,
                        isCharging = battery.isCharging,
                    )
                    val rateEstimatedMinutes = BatteryUsageCalculator.estimateTimeMinutesFromRate(
                        currentPercentage = battery.percentage,
                        ratePctPerHour = usageRate.ratePctPerHour,
                        isCharging = battery.isCharging,
                    )
                    val displayEstimatedMinutes = battery.estimatedTimeMinutes ?: rateEstimatedMinutes
                    val currentSeries = state.batterySamples.mapNotNull { it.currentMa }
                    val voltageSeries = state.batterySamples.mapNotNull { it.voltageMv }
                    val tempSeries = state.batterySamples.mapNotNull { s ->
                        s.temperatureC?.let { FormatUtils.convertTemperatureValue(it, preferences.tempUnit) }
                    }
                    val hasKnownOsCondition = battery.osHealthLabel.isNotBlank() &&
                        !battery.osHealthLabel.equals("Unknown", ignoreCase = true)

                    // 1. Battery percentage & charging status
                    item(key = "battery_hero") {
                        val accent = if (battery.isCharging) semantic.cyanAccent else batteryHealthColor(battery.healthRating)
                        SectionCard(modifier = Modifier.testTag("battery_status_card")) {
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
                                        fontSize = 36.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${battery.statusLabel} · ${battery.plugTypeLabel}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (hasKnownOsCondition) {
                                    StatusPill(
                                        text = battery.osHealthLabel,
                                        color = if (battery.osHealthLabel.equals("Good", true)) semantic.healthy else semantic.warning,
                                    )
                                } else {
                                    StatusPill(
                                        text = if (battery.isCharging) "Charging" else "On Battery",
                                        color = accent,
                                    )
                                }
                            }
                            ProgressMetricBar(
                                label = if (battery.isCharging) "Charging Mode" else "Charge Level",
                                valueText = battery.chargingTechLabel,
                                progress = battery.percentage / 100f,
                                color = accent,
                            )
                        }
                    }

                    // 2. Voltage, Current, and Temperature (compact 3-column strip)
                    item(key = "battery_core_metrics") {
                        SectionCard(modifier = Modifier.testTag("battery_core_metrics_card")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                BatteryStatTile(
                                    label = "Voltage",
                                    value = battery.voltageMv?.let { "${"%.2f".format(it / 1000f)} V" } ?: "N/A",
                                    subtext = battery.voltageMv?.let { "$it mV" } ?: "Unavailable",
                                    valueColor = if (battery.voltageMv != null) MaterialTheme.colorScheme.onSurface else semantic.unsupported,
                                    modifier = Modifier.weight(1f),
                                )
                                BatteryStatTile(
                                    label = "Current",
                                    value = FormatUtils.formatCurrentMa(battery.currentNowMa),
                                    subtext = if (battery.currentNowMa != null) battery.currentDirectionLabel else "Unavailable",
                                    valueColor = if (battery.currentNowMa != null) semantic.cyanAccent else semantic.unsupported,
                                    modifier = Modifier.weight(1f),
                                )
                                BatteryStatTile(
                                    label = "Temp",
                                    value = FormatUtils.formatTemperature(battery.temperatureC, preferences.tempUnit),
                                    subtext = if (battery.temperatureC != null) "Measured" else "Unavailable",
                                    valueColor = when {
                                        battery.temperatureC == null -> semantic.unsupported
                                        battery.temperatureC >= 42f -> semantic.warning
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (battery.currentAvgMa != null) {
                                MetricReadoutRow(
                                    label = "Average Current",
                                    value = FormatUtils.formatCurrentMa(battery.currentAvgMa),
                                    sourceBadge = DataSourceType.MEASURED,
                                )
                            }
                            if (state.batteryReport?.isStale == true) {
                                Text(
                                    text = "Readings have not updated for over 3 minutes.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.warning,
                                )
                            }
                        }
                    }

                    // 3. Current electrical power consumption / charging power (P = V × I)
                    item(key = "battery_power_card") {
                        SectionCard(modifier = Modifier.testTag("battery_power_card")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bolt,
                                        contentDescription = null,
                                        tint = if (battery.isCharging) semantic.cyanAccent else semantic.info,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = if (battery.isCharging) "Charging Power" else "Power Consumption",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                                DataSourceBadge(
                                    source = if (instantPower != null) DataSourceType.CALCULATED else DataSourceType.UNSUPPORTED,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Text(
                                    text = instantPower?.let {
                                        val sign = if (it.isCharging) "+" else "−"
                                        "$sign${"%.2f".format(it.magnitudeWatts)} W"
                                    } ?: "Unavailable",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 26.sp,
                                    color = when {
                                        instantPower == null -> semantic.unsupported
                                        instantPower.isCharging -> semantic.cyanAccent
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                Text(
                                    text = "P = V × I",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val avgActivePower = if (battery.isCharging) avgChargePower else avgDischargePower
                            if (avgActivePower != null) {
                                MetricReadoutRow(
                                    label = if (battery.isCharging) "Session Avg Charging Power" else "Session Avg Discharge Power",
                                    value = "%.2f W".format(avgActivePower),
                                    sourceBadge = DataSourceType.CALCULATED,
                                )
                            }
                            if (powerSeries.size >= 2) {
                                TelemetryLineChart(
                                    values = powerSeries,
                                    lineColor = if (battery.isCharging) semantic.cyanAccent else semantic.info,
                                    unitLabel = "W",
                                    title = "Power Trend",
                                    emptyMessage = "",
                                    height = 104.dp,
                                )
                            }
                        }
                    }

                    // 4. Battery usage rate & remaining/charging time estimates
                    item(key = "battery_usage_estimates") {
                        SectionCard(modifier = Modifier.testTag("battery_usage_card")) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = semantic.info,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text("Usage & Time Estimates", style = MaterialTheme.typography.titleMedium)
                            }
                            MetricReadoutRow(
                                label = if (battery.isCharging) "Charging Rate" else "Discharge Rate",
                                value = usageRate.ratePctPerHour?.let {
                                    val prefix = if (battery.isCharging) "+" else "−"
                                    "$prefix${"%.1f".format(it)}%/hr"
                                } ?: "Collecting samples",
                                sourceBadge = if (usageRate.hasSufficientData) DataSourceType.CALCULATED else DataSourceType.UNSUPPORTED,
                            )
                            MetricReadoutRow(
                                label = if (battery.isCharging) "Est. Time to Full" else "Est. Remaining Time",
                                value = FormatUtils.formatDurationMinutes(displayEstimatedMinutes),
                                sourceBadge = if (displayEstimatedMinutes != null) DataSourceType.ESTIMATED else DataSourceType.UNSUPPORTED,
                            )
                            if (usageRate.hasSufficientData && usageRate.elapsedMinutes > 0) {
                                Text(
                                    text = "Rate measured over the latest ${usageRate.elapsedMinutes} min (${usageRate.percentageDelta}% change).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // 5. Battery Consumption & Telemetry Trends
                    item(key = "battery_charts") {
                        SectionCard {
                            if (currentSeries.size >= 2) {
                                TelemetryLineChart(
                                    values = currentSeries,
                                    lineColor = semantic.cyanAccent,
                                    unitLabel = "mA",
                                    title = "Current Flow",
                                    emptyMessage = "",
                                    height = 112.dp,
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            TelemetryLineChart(
                                values = voltageSeries,
                                lineColor = MaterialTheme.colorScheme.primary,
                                unitLabel = "mV",
                                title = "Battery Voltage",
                                emptyMessage = "Collecting live voltage samples…",
                                height = 112.dp,
                            )
                            Spacer(Modifier.height(6.dp))
                            TelemetryLineChart(
                                values = tempSeries,
                                lineColor = semantic.warning,
                                unitLabel = preferences.tempUnit.symbol,
                                title = "Battery Temperature",
                                emptyMessage = "Collecting temperature samples…",
                                height = 112.dp,
                            )
                        }
                    }

                    // 6. Additional supported battery info (no unavailable diagnostic property spam)
                    item(key = "battery_additional_info") {
                        val healthCalc = state.batteryReport?.healthCalculation
                        SectionCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BatteryChargingFull,
                                    contentDescription = null,
                                    tint = semantic.healthy,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text("Battery Info", style = MaterialTheme.typography.titleSmall)
                            }
                            battery.technology?.takeIf { it.isNotBlank() }?.let { tech ->
                                MetricReadoutRow("Chemistry", tech)
                            }
                            if (hasKnownOsCondition) {
                                MetricReadoutRow(
                                    "Condition",
                                    battery.osHealthLabel,
                                    sourceBadge = DataSourceType.MANUFACTURER_REPORTED,
                                )
                            }
                            if (healthCalc?.hasReliableHealth == true && healthCalc.healthPercent != null) {
                                MetricReadoutRow(
                                    "Estimated Capacity Health",
                                    "${"%.1f".format(healthCalc.healthPercent)}%",
                                    sourceBadge = healthCalc.source,
                                )
                            }
                            battery.estimatedDesignCapacityMah?.let { cap ->
                                MetricReadoutRow(
                                    "Design Capacity",
                                    "$cap mAh",
                                    sourceBadge = battery.estimatedCapacitySource,
                                )
                            }
                            battery.cycleCount?.let { cycles ->
                                MetricReadoutRow(
                                    "Cycle Count",
                                    "$cycles",
                                    sourceBadge = DataSourceType.MANUFACTURER_REPORTED,
                                )
                            }
                            MetricReadoutRow(
                                "Power Save Mode",
                                if (battery.powerSaveMode) "Active" else "Off",
                            )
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

                    // STAGE 1 — Baseline Measurement (unreliable charge counter & unsupported cycle count removed)
                    item {
                        CalibrationStageHeader(
                            stageNumber = 1,
                            title = "Baseline Measurement",
                            subtitle = "Live hardware snapshot from Android battery service",
                            accent = semantic.info,
                        )
                    }
                    item {
                        SectionCard {
                            MetricReadoutRow(
                                label = "Current Charge",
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
                            if (battery.osHealthLabel.isNotBlank() && !battery.osHealthLabel.equals("Unknown", true)) {
                                MetricReadoutRow(
                                    label = "OS Condition",
                                    value = battery.osHealthLabel,
                                    sourceBadge = DataSourceType.MANUFACTURER_REPORTED,
                                )
                            }
                            battery.cycleCount?.let { cycles ->
                                MetricReadoutRow(
                                    label = "Cycle Count",
                                    value = "$cycles",
                                    sourceBadge = DataSourceType.MANUFACTURER_REPORTED,
                                )
                            }
                        }
                    }

                    // STAGE 2 — Real-Observation Battery Scan
                    item {
                        CalibrationStageHeader(
                            stageNumber = 2,
                            title = "Battery Scan",
                            subtitle = "Multi-sample telemetry observation using real readings",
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

                    // STAGE 4 — Calibration Consistency Analysis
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

                    // STAGE 5 — Final Summary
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
                            if (healthCalc?.hasReliableHealth == true && healthCalc.healthPercent != null) {
                                MetricReadoutRow(
                                    "Estimated Capacity Health",
                                    "${"%.1f".format(healthCalc.healthPercent)}%",
                                )
                            } else if (battery.osHealthLabel.isNotBlank() && !battery.osHealthLabel.equals("Unknown", true)) {
                                MetricReadoutRow("OS Condition", battery.osHealthLabel)
                            }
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
                                text = "PhoneCareCheck aggregates multiple timestamped readings and never forces deep discharge to 0% or claims to physically recalibrate battery chemistry.",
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
                                    "PhoneCareCheck saves periodic real telemetry snapshots locally every 15 seconds while open. Keep the app open briefly to build your consumption log.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(historyDb.take(40), key = { it.id }) { item ->
                            val power = BatteryUsageCalculator.calculateInstantPower(
                                voltageMv = item.voltageMv,
                                currentMa = item.currentMa,
                                isCharging = item.isCharging,
                            )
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
                                        text = power?.let {
                                            val sign = if (it.isCharging) "+" else "−"
                                            "P: $sign${"%.2f".format(it.magnitudeWatts)} W"
                                        } ?: "P: N/A",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (power?.isCharging == true) semantic.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "I: ${FormatUtils.formatCurrentMa(item.currentMa)}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                    Text(
                                        text = "V: ${item.voltageMv?.let { "${"%.2f".format(it / 1000f)} V" } ?: "N/A"}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                    Text(
                                        text = "T: ${FormatUtils.formatTemperature(item.temperatureC, preferences.tempUnit)}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                if (item.anomaliesSummary.isNotBlank()) {
                                    Text(
                                        text = "Note: ${item.anomaliesSummary}",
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
private fun BatteryStatTile(
    label: String,
    value: String,
    subtext: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
            } else "Unavailable",
            sourceBadge = if (voltages.isNotEmpty()) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
        )
        MetricReadoutRow(
            label = "Current Range",
            value = if (currents.isNotEmpty()) {
                "${FormatUtils.formatCurrentMa(currents.min().toInt())} to ${FormatUtils.formatCurrentMa(currents.max().toInt())}"
            } else "Unavailable",
            sourceBadge = if (currents.isNotEmpty()) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
        )
        MetricReadoutRow(
            label = "Temperature Range",
            value = if (temps.isNotEmpty()) {
                "${FormatUtils.formatTemperature(temps.min(), preferences.tempUnit)} – ${FormatUtils.formatTemperature(temps.max(), preferences.tempUnit)}"
            } else "Unavailable",
            sourceBadge = if (temps.isNotEmpty()) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
        )
        MetricReadoutRow(
            label = "Elapsed Scan Time",
            value = "${state.sectorScanElapsedMs / 1000L}s",
        )

        if (samples.size < 3) {
            Text(
                text = "Collecting multi-sample evidence (${samples.size}/3 minimum).",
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
