package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppPreferences
import com.example.domain.model.CpuMonitorSnapshot
import com.example.domain.model.DataSourceType
import com.example.domain.model.DeviceMonitorTab
import com.example.domain.model.DeviceMonitorUiState
import com.example.domain.model.GpuMonitorSnapshot
import com.example.domain.model.MemoryJunkReport
import com.example.domain.model.MemoryMonitorSnapshot
import com.example.ui.PhoneCareUiState
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.ProgressMetricBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryLineChart
import com.example.ui.components.storageConditionColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils
import kotlin.math.roundToInt

fun LazyListScope.deviceOverviewTabContent(
    appState: PhoneCareUiState,
    monitorState: DeviceMonitorUiState,
    preferences: AppPreferences,
    onJumpToTab: (DeviceMonitorTab) -> Unit,
) {
    item {
        SystemOverviewSummaryCard(appState = appState, monitorState = monitorState)
    }

    item {
        val semantic = PhoneCareColors.semantic
        val cpu = monitorState.cpu
        val gpu = monitorState.gpu
        val mem = monitorState.memory
        val storage = appState.storage

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PerformanceOverviewCard(
                    title = "CPU",
                    headline = cpu.totalUsagePct?.let { "${"%.1f".format(it)}%" } ?: "Restricted",
                    subtitle = cpu.currentFreqKhz?.let { formatFreqKhz(it) } ?: "${cpu.coreCount} cores",
                    accent = semantic.cyanAccent,
                    icon = Icons.Rounded.Speed,
                    history = cpu.usageHistory,
                    unitLabel = "%",
                    onClick = { onJumpToTab(DeviceMonitorTab.CPU) },
                    modifier = Modifier.weight(1f).testTag("overview_card_cpu"),
                )
                PerformanceOverviewCard(
                    title = "GPU",
                    headline = gpu.utilizationPct?.let { "${"%.1f".format(it)}%" } ?: "Unsupported",
                    subtitle = gpu.architecture,
                    accent = if (gpu.metricsSupported) semantic.info else semantic.unsupported,
                    icon = Icons.Outlined.GraphicEq,
                    history = gpu.usageHistory,
                    unitLabel = "%",
                    onClick = { onJumpToTab(DeviceMonitorTab.GPU) },
                    modifier = Modifier.weight(1f).testTag("overview_card_gpu"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PerformanceOverviewCard(
                    title = "Memory",
                    headline = if (mem.totalBytes > 0L) "${mem.usagePct.roundToInt()}%" else "—",
                    subtitle = if (mem.totalBytes > 0L) {
                        "${FormatUtils.formatBytes(mem.usedBytes)} used"
                    } else "Reading…",
                    accent = if (mem.isLowMemory) semantic.warning else MaterialTheme.colorScheme.primary,
                    icon = Icons.Rounded.Memory,
                    history = mem.usageHistory,
                    unitLabel = "%",
                    onClick = { onJumpToTab(DeviceMonitorTab.MEMORY) },
                    modifier = Modifier.weight(1f).testTag("overview_card_memory"),
                )
                Surface(
                    onClick = { onJumpToTab(DeviceMonitorTab.STORAGE) },
                    modifier = Modifier.weight(1f).testTag("overview_card_storage"),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    val condColor = storage?.let { storageConditionColor(it.condition) } ?: semantic.info
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Storage", style = MaterialTheme.typography.titleSmall)
                            Icon(Icons.Rounded.Storage, contentDescription = null, tint = condColor, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = storage?.let { "${it.usagePercentage.roundToInt()}%" } ?: "—",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (storage != null) {
                            ProgressMetricBar(
                                label = FormatUtils.formatBytes(storage.availableBytes),
                                valueText = "free",
                                progress = storage.usagePercentage / 100f,
                                color = condColor,
                            )
                            Text(
                                text = "Total ${FormatUtils.formatBytes(storage.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    if (monitorState.cpu.temperatureC != null || monitorState.gpu.temperatureC != null) {
        item {
            SectionCard {
                Text("Observed Hardware Temperatures", style = MaterialTheme.typography.titleMedium)
                monitorState.cpu.temperatureC?.let {
                    MetricReadoutRow("CPU Thermal Zone", FormatUtils.formatTemperature(it, preferences.tempUnit), sourceBadge = DataSourceType.MEASURED)
                }
                monitorState.gpu.temperatureC?.let {
                    MetricReadoutRow("GPU Thermal Sensor", FormatUtils.formatTemperature(it, preferences.tempUnit), sourceBadge = DataSourceType.MEASURED)
                }
            }
        }
    }
}

@Composable
private fun PerformanceOverviewCard(
    title: String,
    headline: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    history: List<Float>,
    unitLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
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
                Text(title, style = MaterialTheme.typography.titleSmall)
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Text(
                text = headline,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (history.size >= 2) {
                TelemetryLineChart(
                    values = history,
                    lineColor = accent,
                    unitLabel = unitLabel,
                    title = "",
                    emptyMessage = "",
                    height = 68.dp,
                )
            }
        }
    }
}

fun LazyListScope.cpuMonitorTabContent(
    cpu: CpuMonitorSnapshot,
    preferences: AppPreferences,
) {
    item {
        val semantic = PhoneCareColors.semantic
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("CPU Utilization", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = cpu.modelName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(
                    text = cpu.totalUsagePct?.let { "${"%.1f".format(it)}%" } ?: "Restricted",
                    color = if (cpu.totalUsagePct != null) semantic.cyanAccent else semantic.unsupported,
                )
            }
            TelemetryLineChart(
                values = cpu.usageHistory,
                lineColor = semantic.cyanAccent,
                unitLabel = "%",
                title = "Live Utilization History (/proc/stat delta)",
                emptyMessage = cpu.statusNote,
            )
            MetricReadoutRow("Architecture", cpu.architecture)
            MetricReadoutRow(
                "Logical / Online Cores",
                if (cpu.onlineCoreCount != null) "${cpu.coreCount} / ${cpu.onlineCoreCount} online" else "${cpu.coreCount}",
            )
            MetricReadoutRow(
                "Current / Max Frequency",
                when {
                    cpu.currentFreqKhz != null && cpu.maxFreqKhz != null ->
                        "${formatFreqKhz(cpu.currentFreqKhz)} / ${formatFreqKhz(cpu.maxFreqKhz)}"
                    cpu.currentFreqKhz != null -> formatFreqKhz(cpu.currentFreqKhz)
                    cpu.maxFreqKhz != null -> "Max ${formatFreqKhz(cpu.maxFreqKhz)}"
                    else -> "Unavailable"
                },
                sourceBadge = if (cpu.currentFreqKhz != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            )
            MetricReadoutRow(
                "Load Average (1m 5m 15m)",
                cpu.loadAverage ?: "Unavailable",
                sourceBadge = if (cpu.loadAverage != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            )
            MetricReadoutRow(
                "CPU Temperature",
                FormatUtils.formatTemperature(cpu.temperatureC, preferences.tempUnit),
                sourceBadge = if (cpu.temperatureC != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            )
            Text(
                text = cpu.statusNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    item {
        val semantic = PhoneCareColors.semantic
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("CPU Frequency Activity", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Clock scaling ratio (distinct from actual CPU utilization)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(
                    text = cpu.aggregateFrequencyRatioPct?.let { "${"%.1f".format(it)}%" } ?: "Unavailable",
                    color = if (cpu.aggregateFrequencyRatioPct != null) semantic.info else semantic.unsupported,
                )
            }
            MetricReadoutRow(
                "Current Total Frequency",
                cpu.totalCurrentFreqKhz?.let { formatFreqKhz(it) } ?: "Unavailable",
                sourceBadge = if (cpu.totalCurrentFreqKhz != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            )
            MetricReadoutRow(
                "Maximum Total Frequency",
                cpu.totalMaxFreqKhz?.let { formatFreqKhz(it) } ?: "Unavailable",
                sourceBadge = if (cpu.totalMaxFreqKhz != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            )
            MetricReadoutRow(
                "Aggregate Frequency Ratio",
                cpu.aggregateFrequencyRatioPct?.let { "${"%.1f".format(it)}%" } ?: "Unavailable",
                valueColor = if (cpu.aggregateFrequencyRatioPct != null) semantic.info else semantic.unsupported,
            )
            TelemetryLineChart(
                values = cpu.frequencyHistory,
                lineColor = semantic.info,
                unitLabel = "%",
                title = "Historical Frequency Activity Graph",
                emptyMessage = "Collecting live online core frequency samples from sysfs (if exposed).",
            )
        }
    }

    item {
        val semantic = PhoneCareColors.semantic
        SectionCard {
            Text(
                text = if (cpu.perCoreUsageSupported) "Per-Core Utilization & Frequency" else "Per-Core Frequencies & Activity Ratio",
                style = MaterialTheme.typography.titleMedium,
            )
            if (!cpu.perCoreUsageSupported) {
                Text(
                    text = "Per-core CPU % is never estimated from clock frequency. Frequency ratio shows current clock relative to each core's max clock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            cpu.perCoreInfo.forEach { core ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val freqText = when {
                        core.currentFreqKhz != null && core.maxFreqKhz != null ->
                            "${formatFreqKhz(core.currentFreqKhz)} / ${formatFreqKhz(core.maxFreqKhz)}"
                        core.currentFreqKhz != null -> formatFreqKhz(core.currentFreqKhz)
                        else -> "Freq N/A"
                    }
                    val offlineSuffix = if (core.isOnline == false) " (Offline)" else ""
                    if (core.usagePct != null) {
                        ProgressMetricBar(
                            label = "Core ${core.coreIndex}$offlineSuffix · $freqText (Util)",
                            valueText = "${"%.1f".format(core.usagePct)}%",
                            progress = core.usagePct / 100f,
                            color = semantic.cyanAccent,
                        )
                    } else if (core.frequencyRatioPct != null) {
                        ProgressMetricBar(
                            label = "Core ${core.coreIndex}$offlineSuffix · $freqText (Freq)",
                            valueText = "${"%.1f".format(core.frequencyRatioPct)}%",
                            progress = core.frequencyRatioPct / 100f,
                            color = semantic.info,
                        )
                    } else {
                        MetricReadoutRow(
                            label = "Core ${core.coreIndex}$offlineSuffix",
                            value = freqText,
                        )
                    }
                }
            }
        }
    }
}

fun LazyListScope.gpuMonitorTabContent(
    gpu: GpuMonitorSnapshot,
    preferences: AppPreferences,
) {
    item {
        val semantic = PhoneCareColors.semantic
        SectionCard(borderColor = if (gpu.metricsSupported) semantic.info.copy(alpha = 0.5f) else semantic.warning.copy(alpha = 0.5f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Graphics Processor (GPU)", style = MaterialTheme.typography.titleMedium)
                StatusPill(
                    text = if (gpu.metricsSupported) "Metrics Available" else "Metrics Unsupported",
                    color = if (gpu.metricsSupported) semantic.healthy else semantic.warning,
                )
            }
            MetricReadoutRow("Model / Renderer", gpu.model, sourceBadge = DataSourceType.MANUFACTURER_REPORTED)
            MetricReadoutRow("Vendor", gpu.vendor)
            MetricReadoutRow("Architecture", gpu.architecture)
            MetricReadoutRow("OpenGL ES", gpu.glVersion)
            MetricReadoutRow("Vulkan", gpu.vulkanSupport)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MetricReadoutRow(
                "Utilization",
                gpu.utilizationPct?.let { "${"%.1f".format(it)}%" } ?: "Unsupported",
                sourceBadge = if (gpu.utilizationPct != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            )
            MetricReadoutRow(
                "Frequency",
                gpu.frequencyMhz?.let { "$it MHz" } ?: "Unsupported",
                sourceBadge = if (gpu.frequencyMhz != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            )
            MetricReadoutRow(
                "Temperature",
                FormatUtils.formatTemperature(gpu.temperatureC, preferences.tempUnit),
                sourceBadge = if (gpu.temperatureC != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            )
            gpu.memoryInfo?.let {
                MetricReadoutRow("GPU Memory Pool", it, sourceBadge = DataSourceType.MEASURED)
            }
            if (gpu.usageHistory.size >= 2) {
                TelemetryLineChart(
                    values = gpu.usageHistory,
                    lineColor = semantic.info,
                    unitLabel = "%",
                    title = "GPU Utilization History",
                    emptyMessage = gpu.limitationNote,
                )
            }
            Text(
                text = gpu.limitationNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

fun LazyListScope.memoryMonitorTabContent(
    memory: MemoryMonitorSnapshot,
    junkReport: MemoryJunkReport?,
    isScanningJunk: Boolean,
    onScanMemoryJunk: () -> Unit,
) {
    item {
        val semantic = PhoneCareColors.semantic
        val barColor = if (memory.isLowMemory) semantic.warning else MaterialTheme.colorScheme.primary
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("System Memory (RAM)", style = MaterialTheme.typography.titleMedium)
                StatusPill(
                    text = if (memory.isLowMemory) "Pressure" else "${"%.1f".format(memory.usagePct)}% Used",
                    color = barColor,
                )
            }
            ProgressMetricBar(
                label = "Used ${FormatUtils.formatBytes(memory.usedBytes)} / ${FormatUtils.formatBytes(memory.totalBytes)}",
                valueText = "${FormatUtils.formatBytes(memory.availableBytes)} avail",
                progress = memory.usagePct / 100f,
                color = barColor,
            )
            TelemetryLineChart(
                values = memory.usageHistory,
                lineColor = barColor,
                unitLabel = "%",
                title = "Live Memory Utilization",
                emptyMessage = "Collecting live memory samples…",
            )
            MetricReadoutRow("Total RAM", FormatUtils.formatBytes(memory.totalBytes), sourceBadge = DataSourceType.MEASURED)
            MetricReadoutRow("Used ((Total - Available))", FormatUtils.formatBytes(memory.usedBytes), sourceBadge = DataSourceType.MEASURED)
            MetricReadoutRow("Available", FormatUtils.formatBytes(memory.availableBytes), sourceBadge = DataSourceType.MEASURED)
            MetricReadoutRow("Free (Unused)", memory.freeBytes?.let { FormatUtils.formatBytes(it) } ?: "Unavailable")
            MetricReadoutRow("Reclaimable Cached", memory.cachedBytes?.let { FormatUtils.formatBytes(it) } ?: "Unavailable")
            MetricReadoutRow("Buffers", memory.buffersBytes?.let { FormatUtils.formatBytes(it) } ?: "Unavailable")
            val swapUsed = if (memory.swapTotalBytes != null && memory.swapFreeBytes != null) {
                (memory.swapTotalBytes - memory.swapFreeBytes).coerceAtLeast(0L)
            } else null
            MetricReadoutRow(
                "Swap / ZRAM",
                if (memory.swapTotalBytes != null && swapUsed != null) {
                    "${FormatUtils.formatBytes(swapUsed)} / ${FormatUtils.formatBytes(memory.swapTotalBytes)}"
                } else "Unavailable",
            )
            MetricReadoutRow(
                "PhoneCareCheck Process (PSS)",
                FormatUtils.formatBytes(memory.ownAppPssBytes),
                sourceBadge = DataSourceType.MEASURED,
            )
            Text(
                text = "Source: ${memory.sourceNote}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    item {
        SectionCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = PhoneCareColors.semantic.cyanAccent)
                Text("Memory Optimization Analysis", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "Safely analyzes memory breakdown without force-stopping other apps, deleting personal files, or mislabeling Linux page cache as junk.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onScanMemoryJunk,
                enabled = !isScanningJunk,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("scan_memory_junk_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                if (isScanningJunk) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                    Text("Analyzing Memory…")
                } else {
                    Text("Scan Memory Junk")
                }
            }
            if (junkReport != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(junkReport.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                MetricReadoutRow("Own App Cache", FormatUtils.formatBytes(junkReport.ownCacheBytes))
                junkReport.reclaimableCachedBytes?.let {
                    MetricReadoutRow("OS Managed Cache (Not Junk)", FormatUtils.formatBytes(it))
                }
                junkReport.warnings.forEach { warning ->
                    Text(
                        text = "• $warning",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun formatFreqKhz(khz: Long): String {
    return if (khz >= 1_000_000L) {
        "%.2f GHz".format(khz / 1_000_000.0)
    } else {
        "${khz / 1_000L} MHz"
    }
}
