package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppPreferences
import com.example.domain.engine.BatterySectorDiagnosticEngine
import com.example.domain.model.BatterySectorReport
import com.example.domain.model.DataSourceType
import com.example.domain.model.SectorAnomalySeverity
import com.example.domain.model.SectorRunState
import com.example.domain.model.SectorScanMode
import com.example.domain.model.SectorScanSession
import com.example.domain.model.SectorStatus
import com.example.ui.PhoneCareUiState
import com.example.ui.components.DataSourceBadge
import com.example.domain.model.WarningRegistry
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.ProgressMetricBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils

@Composable
fun BatterySectorScannerContent(
    state: PhoneCareUiState,
    preferences: AppPreferences,
    savedScans: List<SectorScanSession>,
    onSelectMode: (SectorScanMode) -> Unit,
    onStartScan: () -> Unit,
    onPauseScan: () -> Unit,
    onResumeScan: () -> Unit,
    onStopScan: () -> Unit,
    onSaveScan: () -> Unit,
    onSelectSector: (Int) -> Unit,
    onDeleteScan: (Long) -> Unit,
    onToggleCompareScan: (Long) -> Unit,
    onClearObservations: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = PhoneCareColors.semantic
    val battery = state.battery
    val sectors = state.sectorReports
    val completedCount = sectors.count {
        it.status in setOf(
            SectorStatus.HEALTHY,
            SectorStatus.WARNING,
            SectorStatus.DEGRADED,
            SectorStatus.CRITICAL,
        )
    }
    val warningCount = sectors.count { it.status == SectorStatus.WARNING }
    val anomalyCount = sectors.count { it.status == SectorStatus.DEGRADED || it.status == SectorStatus.CRITICAL }
    val awaitingCount = sectors.size - completedCount
    val selectedSector = sectors.firstOrNull { it.sectorNumber == state.selectedSectorNumber }
        ?: sectors.firstOrNull()

    val isScanning = state.sectorRunState == SectorRunState.SCANNING
    val isPaused = state.sectorRunState == SectorRunState.PAUSED
    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Reset active sector observations?") },
            text = {
                Text("This clears current collected sector observations so you can start fresh. Saved scan sessions in history remain untouched.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearObservations()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Reset Active Data") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header & Overview
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Battery Sector Scanner", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "10 virtual SoC diagnostic ranges (0–100%)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusPill(
                        text = state.sectorRunState.label,
                        color = when (state.sectorRunState) {
                            SectorRunState.SCANNING -> semantic.cyanAccent
                            SectorRunState.PAUSED -> semantic.warning
                            SectorRunState.COMPLETED -> semantic.healthy
                            else -> semantic.unsupported
                        },
                    )
                }

                ProgressMetricBar(
                    label = "Sector Coverage ($completedCount/${BatterySectorDiagnosticEngine.TOTAL_SECTORS} evaluated)",
                    valueText = "${state.sectorObservationCount} samples",
                    progress = completedCount.toFloat() / BatterySectorDiagnosticEngine.TOTAL_SECTORS.toFloat(),
                    color = if (anomalyCount > 0) semantic.serious else if (warningCount > 0) semantic.warning else semantic.cyanAccent,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScannerStatPill("Done", "$completedCount", semantic.healthy, Modifier.weight(1f))
                    ScannerStatPill("Warn", "$warningCount", semantic.warning, Modifier.weight(1f))
                    ScannerStatPill("Anomaly", "$anomalyCount", semantic.critical, Modifier.weight(1f))
                    ScannerStatPill("Waiting", "$awaitingCount", semantic.unsupported, Modifier.weight(1f))
                }

                if (state.sectorScanElapsedMs > 0L) {
                    Text(
                        text = "Scan session elapsed: ${formatElapsed(state.sectorScanElapsedMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Mode Selector & Controls
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Scan Mode", style = MaterialTheme.typography.titleMedium)
                    ContextualWarningIconButton(warning = WarningRegistry.batterySectorInfo)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SectorScanMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.sectorScanMode == mode,
                            onClick = { onSelectMode(mode) },
                            enabled = !isScanning,
                            label = {
                                Text(
                                    when (mode) {
                                        SectorScanMode.QUICK -> "Quick"
                                        SectorScanMode.STANDARD -> "Standard"
                                        SectorScanMode.FULL -> "Full"
                                    },
                                    maxLines = 1,
                                )
                            },
                            modifier = Modifier.testTag("sector_mode_${mode.name.lowercase()}"),
                        )
                    }
                }
                Text(
                    text = state.sectorScanMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when {
                        isScanning -> {
                            Button(
                                onClick = onPauseScan,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("sector_pause_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pause")
                            }
                            OutlinedButton(
                                onClick = onStopScan,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("sector_stop_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stop & Save")
                            }
                        }
                        isPaused -> {
                            Button(
                                onClick = onResumeScan,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("sector_resume_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Resume")
                            }
                            OutlinedButton(
                                onClick = onStopScan,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("sector_stop_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stop & Save")
                            }
                        }
                        else -> {
                            Button(
                                onClick = onStartScan,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("sector_start_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (state.sectorScanMode == SectorScanMode.QUICK) "Run Quick Scan" else "Start Scan",
                                    maxLines = 1,
                                )
                            }
                            OutlinedButton(
                                onClick = onSaveScan,
                                enabled = state.sectorObservationCount > 0,
                                modifier = Modifier.height(48.dp).testTag("sector_save_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Outlined.Save, contentDescription = "Save scan session", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                if (state.sectorObservationCount > 0 && !isScanning) {
                    TextButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.align(Alignment.End).testTag("sector_reset_button"),
                    ) {
                        Text("Reset Active Observations")
                    }
                }

                state.sectorScanMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.cyanAccent,
                    )
                }
            }
        }

        // HDD-Inspired 2x5 Virtual Sector Surface Map
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Virtual Sector Map", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap sector for details",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val currentSocSector = battery?.let { BatterySectorDiagnosticEngine.sectorNumberForSoc(it.percentage) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sectors.chunked(5).forEach { rowSectors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowSectors.forEach { sector ->
                                SectorMapTile(
                                    sector = sector,
                                    isSelected = sector.sectorNumber == selectedSector?.sectorNumber,
                                    isActiveLive = isScanning && sector.sectorNumber == currentSocSector,
                                    onClick = { onSelectSector(sector.sectorNumber) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Compact color legend
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LegendDot("Healthy", semantic.healthy)
                    LegendDot("Warn", semantic.warning)
                    LegendDot("Degraded", semantic.serious)
                    LegendDot("Critical", semantic.critical)
                    LegendDot("Scan/Data", semantic.cyanAccent)
                }
            }
        }

        // Live Current Measurements Card
        if (battery != null) {
            item {
                val liveSector = BatterySectorDiagnosticEngine.sectorNumberForSoc(battery.percentage)
                SectionCard {
                    Text(
                        text = "Live Reading · ${BatterySectorDiagnosticEngine.labelForSector(liveSector)} (${BatterySectorDiagnosticEngine.rangeLabelForSector(liveSector)})",
                        style = MaterialTheme.typography.titleSmall,
                        color = semantic.cyanAccent,
                    )
                    MetricReadoutRow(
                        label = "Voltage",
                        value = battery.voltageMv?.let { "$it mV" } ?: "Unavailable",
                        sourceBadge = if (battery.voltageMv != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                    )
                    MetricReadoutRow(
                        label = "Current",
                        value = FormatUtils.formatCurrentMa(battery.currentNowMa),
                        sourceBadge = if (battery.currentNowMa != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                    )
                    MetricReadoutRow(
                        label = "Temperature",
                        value = FormatUtils.formatTemperature(battery.temperatureC, preferences.tempUnit),
                        sourceBadge = if (battery.temperatureC != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                    )
                    MetricReadoutRow(
                        label = "Status / Direction",
                        value = "${battery.statusLabel} · ${battery.currentDirectionLabel}",
                    )
                }
            }
        }

        // Selected Sector Detailed Diagnostic Panel
        if (selectedSector != null) {
            item {
                SectorDetailCard(
                    sector = selectedSector,
                    preferences = preferences,
                )
            }
        }

        // Supplemental Battery Health Indicators (does NOT replace existing Battery Health)
        item {
            val sup = state.sectorSupplement
            SectionCard {
                Text("Supplemental Battery Health Insights", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Derived from real scanner observations to supplement—not replace—Battery Care health estimation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MetricReadoutRow("Voltage Stability", sup.voltageStabilityLabel)
                MetricReadoutRow("Charging Consistency", sup.chargingConsistencyLabel)
                MetricReadoutRow("Discharging Consistency", sup.dischargingConsistencyLabel)
                MetricReadoutRow("Percentage Consistency", sup.percentageConsistencyLabel)
                MetricReadoutRow(
                    label = "Est. Internal Resistance",
                    value = sup.estimatedInternalResistanceMohm?.let { "$it mΩ" } ?: "Needs paired ΔV/ΔI data",
                    sourceBadge = if (sup.estimatedInternalResistanceMohm != null) DataSourceType.ESTIMATED else DataSourceType.UNSUPPORTED,
                )
                Text(
                    text = sup.capacityDegradationNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Scan Session Comparison Card (when 2 scans selected)
        val scanA = savedScans.firstOrNull { it.id == state.compareScanAId }
        val scanB = savedScans.firstOrNull { it.id == state.compareScanBId }
        if (scanA != null && scanB != null) {
            item {
                SectionCard(borderColor = semantic.cyanAccent) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.CompareArrows, contentDescription = null, tint = semantic.cyanAccent)
                        Text("Scan Comparison", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Metric", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.2f))
                        Text(FormatUtils.formatTimestamp(scanA.endedAtMs), style = MaterialTheme.typography.labelSmall, color = semantic.cyanAccent, modifier = Modifier.weight(1f))
                        Text(FormatUtils.formatTimestamp(scanB.endedAtMs), style = MaterialTheme.typography.labelSmall, color = semantic.healthy, modifier = Modifier.weight(1f))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ComparisonRow("Completed", "${scanA.completedSectors}/10", "${scanB.completedSectors}/10")
                    ComparisonRow("Warnings", "${scanA.warningSectors}", "${scanB.warningSectors}")
                    ComparisonRow("Anomalies", "${scanA.anomalySectors}", "${scanB.anomalySectors}")
                    ComparisonRow("Samples", "${scanA.totalObservations}", "${scanB.totalObservations}")
                    ComparisonRow("Stability", scanA.supplement.voltageStabilityLabel, scanB.supplement.voltageStabilityLabel)
                }
            }
        }

        // Saved Scan History
        item {
            Text(
                text = "Saved Sector Scan History (${savedScans.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        if (savedScans.isEmpty()) {
            item {
                SectionCard {
                    Text(
                        "No saved sector scans yet. Stop & Save a scan session to build a history and compare runs over time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(savedScans, key = { "scan_${it.id}" }) { session ->
                val isSelectedCompare = session.id == state.compareScanAId || session.id == state.compareScanBId
                SectionCard(
                    borderColor = if (isSelectedCompare) semantic.cyanAccent else MaterialTheme.colorScheme.outlineVariant,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${session.mode.label} · ${FormatUtils.formatTimestamp(session.endedAtMs)}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "${session.completedSectors}/10 sectors · ${session.totalObservations} samples · ${formatElapsed(session.durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDeleteScan(session.id) }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "Delete scan session",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(session.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (savedScans.size >= 2) {
                        OutlinedButton(
                            onClick = { onToggleCompareScan(session.id) },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(if (isSelectedCompare) "Selected for Compare" else "Compare")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun sectorColor(status: SectorStatus): Color {
    val semantic = PhoneCareColors.semantic
    return when (status) {
        SectorStatus.HEALTHY -> semantic.healthy
        SectorStatus.WARNING -> semantic.warning
        SectorStatus.DEGRADED -> semantic.serious
        SectorStatus.CRITICAL -> semantic.critical
        SectorStatus.SCANNING -> semantic.cyanAccent
        SectorStatus.INSUFFICIENT_DATA -> MaterialTheme.colorScheme.primary
        SectorStatus.NOT_SCANNED -> semantic.unsupported
    }
}

@Composable
private fun SectorMapTile(
    sector: BatterySectorReport,
    isSelected: Boolean,
    isActiveLive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val baseColor = sectorColor(sector.status)
    val animatedFill by animateColorAsState(
        targetValue = if (sector.status == SectorStatus.NOT_SCANNED) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            baseColor.copy(alpha = 0.22f)
        },
        label = "sector_fill",
    )

    val pulseAlpha = if (isActiveLive) {
        val transition = rememberInfiniteTransition(label = "sector_pulse")
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "sector_border_alpha",
        ).value
    } else {
        if (isSelected) 1f else 0.45f
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(68.dp)
            .testTag("sector_tile_${sector.sectorNumber}"),
        shape = RoundedCornerShape(12.dp),
        color = animatedFill,
        border = BorderStroke(
            width = if (isSelected || isActiveLive) 2.dp else 1.dp,
            color = baseColor.copy(alpha = pulseAlpha),
        ),
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "S%02d".format(sector.sectorNumber),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = if (sector.status == SectorStatus.NOT_SCANNED) MaterialTheme.colorScheme.onSurfaceVariant else baseColor,
                maxLines = 1,
            )
            Text(
                text = sector.socRangeLabel,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(baseColor),
            )
        }
    }
}

@Composable
private fun SectorDetailCard(
    sector: BatterySectorReport,
    preferences: AppPreferences,
) {
    val semantic = PhoneCareColors.semantic
    val color = sectorColor(sector.status)

    SectionCard(modifier = Modifier.testTag("sector_detail_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${sector.label} (${sector.socRangeLabel})", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Confidence: ${sector.confidence.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(text = sector.status.label, color = color)
        }
        Text(sector.resultSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        MetricReadoutRow("Observations", "${sector.observationCount}")
        MetricReadoutRow(
            "Average Voltage",
            sector.avgVoltageMv?.let { "$it mV" } ?: "Insufficient Data",
            sourceBadge = if (sector.avgVoltageMv != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
        )
        MetricReadoutRow(
            "Voltage Fluctuation",
            sector.voltageFluctuationMv?.let { "±$it mV spread" } ?: "Needs ≥2 readings",
        )
        MetricReadoutRow(
            "Average Current",
            FormatUtils.formatCurrentMa(sector.avgCurrentMa),
            sourceBadge = if (sector.avgCurrentMa != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
        )
        if (sector.avgChargingCurrentMa != null) {
            MetricReadoutRow("Avg Charging Current", FormatUtils.formatCurrentMa(sector.avgChargingCurrentMa))
        }
        if (sector.avgDischargingCurrentMa != null) {
            MetricReadoutRow("Avg Discharging Current", FormatUtils.formatCurrentMa(sector.avgDischargingCurrentMa))
        }
        MetricReadoutRow(
            "Temperature Range",
            if (sector.tempMinC != null && sector.tempMaxC != null) {
                "${FormatUtils.formatTemperature(sector.tempMinC, preferences.tempUnit)} – ${FormatUtils.formatTemperature(sector.tempMaxC, preferences.tempUnit)}"
            } else "Unavailable",
        )
        MetricReadoutRow("Charging Interruptions", "${sector.chargingInterruptions}")
        MetricReadoutRow(
            "Charge Counter Δ",
            sector.chargeCounterDeltaMah?.let { "${if (it > 0) "+" else ""}$it mAh" } ?: "Unavailable",
            sourceBadge = if (sector.chargeCounterDeltaMah != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
        )
        MetricReadoutRow(
            "Est. Internal Resistance",
            sector.estimatedInternalResistanceMohm?.let { "$it mΩ" } ?: "Needs paired ΔV/ΔI",
            sourceBadge = if (sector.estimatedInternalResistanceMohm != null) DataSourceType.ESTIMATED else DataSourceType.UNSUPPORTED,
        )
        MetricReadoutRow(
            "Anomalies Detected",
            "${sector.anomalyCount}",
            valueColor = if (sector.anomalyCount > 0) semantic.warning else semantic.healthy,
        )

        if (sector.anomalies.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("Detected Findings", style = MaterialTheme.typography.titleSmall)
            sector.anomalies.forEach { anomaly ->
                val aColor = when (anomaly.severity) {
                    SectorAnomalySeverity.NORMAL -> semantic.healthy
                    SectorAnomalySeverity.MINOR_DEGRADATION -> semantic.info
                    SectorAnomalySeverity.WARNING -> semantic.warning
                    SectorAnomalySeverity.SEVERE_ANOMALY -> semantic.serious
                    SectorAnomalySeverity.CRITICAL -> semantic.critical
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(text = anomaly.severity.label, color = aColor)
                        DataSourceBadge(source = anomaly.sourceType)
                    }
                    Text(anomaly.title, style = MaterialTheme.typography.titleSmall, color = aColor)
                    Text(anomaly.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ScannerStatPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.12f),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = color,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ComparisonRow(label: String, valueA: String, valueB: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.2f))
        Text(valueA, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(valueB, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun formatElapsed(ms: Long): String {
    val totalSec = ms / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val hrs = mins / 60L
    return when {
        hrs > 0 -> "%dh %02dm %02ds".format(hrs, mins % 60L, secs)
        mins > 0 -> "%dm %02ds".format(mins, secs)
        else -> "%ds".format(secs)
    }
}
