package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.DisplaySettings
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AppPreferences
import com.example.domain.model.FullDiagnosticReport
import com.example.ui.PhoneCareUiState
import com.example.ui.components.HealthScoreGauge
import com.example.ui.components.ProgressMetricBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.batteryHealthColor
import com.example.ui.components.storageConditionColor
import com.example.ui.components.thermalConditionColor
import com.example.ui.navigation.AppDestination
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    state: PhoneCareUiState,
    preferences: AppPreferences,
    latestReport: FullDiagnosticReport?,
    onNavigate: (AppDestination) -> Unit,
    onRunFullScan: () -> Unit,
    onOpenReport: (FullDiagnosticReport) -> Unit,
    onOpenStorageMonitor: () -> Unit = { onNavigate(AppDestination.DEVICE_MONITOR) },
    modifier: Modifier = Modifier,
) {
    val semantic = PhoneCareColors.semantic
    val device = state.deviceSpec
    val battery = state.battery
    val storage = state.storage
    val thermal = state.thermal

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero Device Health Card
        item {
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_hero_diagnostics)
            } else null

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.linearGradient(listOf(semantic.heroStart, semantic.heroEnd)),
                    ),
            ) {
                AsyncImage(
                    model = R.drawable.img_hero_diagnostics,
                    contentDescription = stringResource(R.string.cd_hero_banner),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    alpha = 0.34f,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    semantic.heroStart.copy(alpha = 0.92f),
                                    semantic.heroStart.copy(alpha = 0.50f),
                                ),
                            ),
                        ),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusPill(
                                text = state.oemProfile?.displayName ?: "Detecting Device",
                                color = semantic.cyanAccent,
                            )
                            Text(
                                text = if (device != null) "${device.manufacturer} ${device.model}" else "Initializing…",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (device != null) {
                                    "Android ${device.androidVersion} · API ${device.sdkVersion} · ${device.cpuCoreCount} Cores"
                                } else "Reading system specs",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                            )
                        }
                        HealthScoreGauge(
                            score = state.liveHealthScore,
                            size = 114.dp,
                            label = "Score",
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = onRunFullScan,
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("dashboard_smart_scan_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = semantic.cyanAccent,
                                contentColor = Color(0xFF00252A),
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CleaningServices,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(
                                    text = "Smart Scan",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Scan junk files and analyze storage",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF00252A).copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Surface(
                            onClick = { onNavigate(AppDestination.DEVICE_INFO) },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.height(54.dp).testTag("dashboard_device_specs_button"),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Specs", style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                        }
                    }

                    if (state.lastScanMessage != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = semantic.healthy,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = state.lastScanMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f),
                            )
                        }
                    }
                }
            }
        }

        // Core Telemetry Grid (Battery Health, Temp, Current, Storage, RAM, Thermal)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Live Telemetry",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TelemetryMiniCard(
                        title = "Battery",
                        value = battery?.let { "${it.percentage}%" } ?: "—",
                        subtitle = battery?.healthRating?.label ?: "Reading",
                        accent = battery?.let { batteryHealthColor(it.healthRating) } ?: semantic.info,
                        icon = Icons.Outlined.BatteryChargingFull,
                        onClick = { onNavigate(AppDestination.BATTERY_CARE) },
                        modifier = Modifier.weight(1f).testTag("tile_battery"),
                    )
                    TelemetryMiniCard(
                        title = "Current Flow",
                        value = FormatUtils.formatCurrentMa(battery?.currentNowMa),
                        subtitle = battery?.statusLabel ?: "Checking",
                        accent = if (battery?.isCharging == true) semantic.cyanAccent else MaterialTheme.colorScheme.primary,
                        icon = Icons.Rounded.Bolt,
                        onClick = { onNavigate(AppDestination.BATTERY_CARE) },
                        modifier = Modifier.weight(1f).testTag("tile_current"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TelemetryMiniCard(
                        title = "Battery Temp",
                        value = FormatUtils.formatTemperature(battery?.temperatureC, preferences.tempUnit),
                        subtitle = thermal?.thermalCondition?.label ?: "Checking",
                        accent = thermal?.let { thermalConditionColor(it.thermalCondition) } ?: semantic.healthy,
                        icon = Icons.Outlined.DeviceThermostat,
                        onClick = { onNavigate(AppDestination.TEMPERATURE) },
                        modifier = Modifier.weight(1f).testTag("tile_temperature"),
                    )
                    TelemetryMiniCard(
                        title = "Storage",
                        value = storage?.let { "${it.usagePercentage.roundToInt()}%" } ?: "—",
                        subtitle = storage?.condition?.label ?: "Reading",
                        accent = storage?.let { storageConditionColor(it.condition) } ?: semantic.info,
                        icon = Icons.Outlined.Storage,
                        onClick = onOpenStorageMonitor,
                        modifier = Modifier.weight(1f).testTag("tile_storage"),
                    )
                }
            }
        }

        // RAM & Storage Bars Card
        if (device != null && storage != null) {
            item {
                val ramUsedBytes = (device.totalRamBytes - device.availableRamBytes).coerceAtLeast(0L)
                val ramProgress = if (device.totalRamBytes > 0L) ramUsedBytes.toFloat() / device.totalRamBytes else 0f
                SectionCard {
                    Text("Resource Pressure", style = MaterialTheme.typography.titleMedium)
                    ProgressMetricBar(
                        label = "RAM (${FormatUtils.formatBytes(ramUsedBytes)} / ${FormatUtils.formatBytes(device.totalRamBytes)})",
                        valueText = "${(ramProgress * 100).roundToInt()}%",
                        progress = ramProgress,
                        color = if (device.lowMemory) semantic.warning else MaterialTheme.colorScheme.primary,
                    )
                    ProgressMetricBar(
                        label = "Internal Storage (${FormatUtils.formatBytes(storage.availableBytes)} free)",
                        valueText = "${storage.usagePercentage.roundToInt()}%",
                        progress = storage.usagePercentage / 100f,
                        color = storageConditionColor(storage.condition),
                    )
                }
            }
        }

        // Diagnostic Shortcuts
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Diagnostic Center",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                val shortcuts = listOf(
                    Triple("Battery Care", Icons.Outlined.BatteryChargingFull, AppDestination.BATTERY_CARE),
                    Triple("Temperature", Icons.Outlined.DeviceThermostat, AppDestination.TEMPERATURE),
                    Triple("Display Test", Icons.Outlined.DisplaySettings, AppDestination.DISPLAY_DIAGNOSTICS),
                    Triple("Hardware Test", Icons.Outlined.Memory, AppDestination.HARDWARE_TEST),
                    Triple("Sensor Test", Icons.Outlined.Sensors, AppDestination.SENSOR_TEST),
                    Triple("System Check", Icons.Outlined.VerifiedUser, AppDestination.SYSTEM_DIAGNOSTICS),
                    Triple("Device Specs", Icons.Outlined.PhoneAndroid, AppDestination.DEVICE_INFO),
                    Triple("Repair Guide", Icons.Outlined.Build, AppDestination.REPAIR_ASSISTANT),
                )
                shortcuts.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { (label, icon, dest) ->
                            Surface(
                                onClick = { onNavigate(dest) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .testTag("shortcut_${dest.route}"),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Latest Diagnostic Report
        item {
            SectionCard(
                onClick = {
                    if (latestReport != null) onOpenReport(latestReport)
                    else onNavigate(AppDestination.REPORTS)
                },
                modifier = Modifier.testTag("latest_report_card"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Last Diagnostic Report", style = MaterialTheme.typography.titleMedium)
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (latestReport == null) {
                    Text(
                        text = "No saved reports yet. Open Reports to generate and store your first device health report locally.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Score ${latestReport.overallScore}/100 · ${FormatUtils.formatTimestamp(latestReport.timestampMs)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = latestReport.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        StatusPill(
                            text = if (latestReport.criticalCount > 0) "${latestReport.criticalCount} Critical"
                            else if (latestReport.warningCount > 0) "${latestReport.warningCount} Warn"
                            else "Healthy",
                            color = if (latestReport.criticalCount > 0) semantic.critical
                            else if (latestReport.warningCount > 0) semantic.warning
                            else semantic.healthy,
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TelemetryMiniCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            StatusPill(text = subtitle, color = accent)
        }
    }
}
