package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Smartphone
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.domain.model.CpuMonitorSnapshot
import com.example.domain.model.DataSourceType
import com.example.domain.model.DeviceMonitorUiState
import com.example.domain.model.GpuMonitorSnapshot
import com.example.domain.model.MemoryJunkReport
import com.example.domain.model.MemoryMonitorSnapshot
import com.example.ui.PhoneCareUiState
import com.example.ui.components.DataSourceBadge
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

/**
 * Unified, compact, vertically scrollable hardware monitoring dashboard
 * consolidating CPU Frequency Activity, GPU, Memory/RAM, and device summary
 * into a single view with expandable technical details.
 */
fun LazyListScope.unifiedHardwareMonitorContent(
    appState: PhoneCareUiState,
    monitorState: DeviceMonitorUiState,
    preferences: AppPreferences,
    onScanMemoryJunk: () -> Unit,
    onOpenStorageTab: () -> Unit,
) {
    item(key = "unified_cpu_section") {
        UnifiedCpuPerformanceCard(
            cpu = monitorState.cpu,
            preferences = preferences,
            modifier = Modifier.testTag("unified_cpu_card"),
        )
    }

    item(key = "unified_gpu_section") {
        UnifiedGpuPerformanceCard(
            gpu = monitorState.gpu,
            preferences = preferences,
            modifier = Modifier.testTag("unified_gpu_card"),
        )
    }

    item(key = "unified_memory_section") {
        UnifiedMemoryCard(
            memory = monitorState.memory,
            junkReport = monitorState.memoryJunkReport,
            isScanningJunk = monitorState.isScanningMemoryJunk,
            onScanMemoryJunk = onScanMemoryJunk,
            modifier = Modifier.testTag("unified_memory_card"),
        )
    }

    item(key = "unified_device_summary") {
        CompactDeviceSummaryCard(
            appState = appState,
            monitorState = monitorState,
            onOpenStorageTab = onOpenStorageTab,
            modifier = Modifier.testTag("unified_device_summary_card"),
        )
    }
}

@Composable
private fun UnifiedCpuPerformanceCard(
    cpu: CpuMonitorSnapshot,
    preferences: AppPreferences,
    modifier: Modifier = Modifier,
) {
    val semantic = PhoneCareColors.semantic
    var showPerCore by rememberSaveable { mutableStateOf(false) }

    SectionCard(modifier = modifier) {
        // Section header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = semantic.cyanAccent,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("CPU Performance", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${cpu.modelName} · ${cpu.architecture}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                text = cpu.aggregateFrequencyRatioPct?.let { "${"%.1f".format(it)}%" } ?: "Unavailable",
                color = if (cpu.aggregateFrequencyRatioPct != null) semantic.cyanAccent else semantic.unsupported,
            )
        }

        // Primary CPU metric: CPU Frequency Activity (distinct from /proc/stat workload)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "CPU Frequency Activity",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        DataSourceBadge(
                            source = if (cpu.aggregateFrequencyRatioPct != null) {
                                DataSourceType.CALCULATED
                            } else {
                                DataSourceType.UNSUPPORTED
                            },
                        )
                    }
                    Text(
                        text = "Clock scaling ratio · not CPU workload %",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = cpu.aggregateFrequencyRatioPct?.let { "${"%.1f".format(it)}%" } ?: "—",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = if (cpu.aggregateFrequencyRatioPct != null) semantic.cyanAccent else semantic.unsupported,
                    )
                    Text(
                        text = when {
                            cpu.totalCurrentFreqKhz != null && cpu.totalMaxFreqKhz != null ->
                                "${formatFreqKhz(cpu.totalCurrentFreqKhz)} / ${formatFreqKhz(cpu.totalMaxFreqKhz)}"
                            cpu.currentFreqKhz != null -> formatFreqKhz(cpu.currentFreqKhz)
                            else -> "Clocks unavailable"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Compact secondary CPU metrics grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactStatTile(
                label = "Cores (Log/On)",
                value = if (cpu.onlineCoreCount != null) "${cpu.coreCount} / ${cpu.onlineCoreCount}" else "${cpu.coreCount}",
                modifier = Modifier.weight(1f),
            )
            CompactStatTile(
                label = "Peak Core",
                value = when {
                    cpu.currentFreqKhz != null && cpu.maxFreqKhz != null ->
                        "${formatFreqKhz(cpu.currentFreqKhz)} / ${formatFreqKhz(cpu.maxFreqKhz)}"
                    cpu.currentFreqKhz != null -> formatFreqKhz(cpu.currentFreqKhz)
                    else -> "N/A"
                },
                modifier = Modifier.weight(1f),
            )
            CompactStatTile(
                label = "Temp",
                value = cpu.temperatureC?.let { FormatUtils.formatTemperature(it, preferences.tempUnit) } ?: "N/A",
                valueColor = if (cpu.temperatureC != null) MaterialTheme.colorScheme.onSurface else semantic.unsupported,
                modifier = Modifier.weight(0.75f),
            )
        }

        // Historical Frequency Activity graph (primary chart)
        TelemetryLineChart(
            values = cpu.frequencyHistory,
            lineColor = semantic.cyanAccent,
            unitLabel = "%",
            title = "Frequency Activity History",
            emptyMessage = "Collecting live online core frequency samples from sysfs.",
            height = 104.dp,
        )

        // Compact /proc/stat informational row (never a large empty chart when restricted)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "OS Utilization (/proc/stat)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                DataSourceBadge(
                    source = if (cpu.totalUsagePct != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                )
            }
            Text(
                text = cpu.totalUsagePct?.let { "${"%.1f".format(it)}%" } ?: "SELinux restricted",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (cpu.totalUsagePct != null) semantic.healthy else semantic.unsupported,
            )
        }

        cpu.loadAverage?.let { load ->
            MetricReadoutRow(
                label = "Load Average (1m 5m 15m)",
                value = load,
                sourceBadge = DataSourceType.MEASURED,
            )
        }

        // Expandable Per-Core frequency details
        if (cpu.perCoreInfo.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showPerCore = !showPerCore }
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .testTag("cpu_per_core_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Per-Core Frequencies (${cpu.perCoreInfo.size} cores)",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.cyanAccent,
                )
                Icon(
                    imageVector = if (showPerCore) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (showPerCore) "Collapse per-core frequencies" else "Expand per-core frequencies",
                    tint = semantic.cyanAccent,
                )
            }

            AnimatedVisibility(
                visible = showPerCore,
                enter = expandVertically(spring(stiffness = 320f)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = 320f)) + fadeOut(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (cpu.perCoreUsageSupported) {
                            "Showing measured per-core utilization alongside current/max clock frequencies."
                        } else {
                            "Bars show each core's current clock relative to its max clock (not workload %)."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    cpu.perCoreInfo.forEach { core ->
                        val freqText = when {
                            core.currentFreqKhz != null && core.maxFreqKhz != null ->
                                "${formatFreqKhz(core.currentFreqKhz)} / ${formatFreqKhz(core.maxFreqKhz)}"
                            core.currentFreqKhz != null -> formatFreqKhz(core.currentFreqKhz)
                            else -> "Freq N/A"
                        }
                        val offlineSuffix = if (core.isOnline == false) " (Offline)" else ""
                        when {
                            core.usagePct != null -> ProgressMetricBar(
                                label = "Core ${core.coreIndex}$offlineSuffix · $freqText",
                                valueText = "${"%.1f".format(core.usagePct)}% util",
                                progress = core.usagePct / 100f,
                                color = semantic.healthy,
                            )
                            core.frequencyRatioPct != null -> ProgressMetricBar(
                                label = "Core ${core.coreIndex}$offlineSuffix · $freqText",
                                valueText = "${"%.1f".format(core.frequencyRatioPct)}%",
                                progress = core.frequencyRatioPct / 100f,
                                color = semantic.info,
                            )
                            else -> MetricReadoutRow(
                                label = "Core ${core.coreIndex}$offlineSuffix",
                                value = freqText,
                                sourceBadge = if (core.currentFreqKhz != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedGpuPerformanceCard(
    gpu: GpuMonitorSnapshot,
    preferences: AppPreferences,
    modifier: Modifier = Modifier,
) {
    val semantic = PhoneCareColors.semantic
    val hasLiveCounters = gpu.metricsSupported

    SectionCard(
        modifier = modifier,
        borderColor = if (hasLiveCounters) semantic.info.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.GraphicEq,
                    contentDescription = null,
                    tint = if (hasLiveCounters) semantic.info else semantic.unsupported,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("GPU Performance", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = gpu.model,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                text = if (hasLiveCounters) "Partial/Live" else "Restricted",
                color = if (hasLiveCounters) semantic.info else semantic.warning,
            )
        }

        // Identity strip (compact)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactStatTile(
                label = "Architecture",
                value = gpu.architecture,
                modifier = Modifier.weight(1.2f),
            )
            CompactStatTile(
                label = "Vulkan",
                value = gpu.vulkanSupport,
                modifier = Modifier.weight(1f),
            )
        }

        // Compact live GPU metrics (no oversized unavailable rows)
        val freqDisplay = when {
            gpu.frequencyMhz != null && gpu.maxFrequencyMhz != null ->
                "${gpu.frequencyMhz} / ${gpu.maxFrequencyMhz} MHz"
            gpu.frequencyMhz != null -> "${gpu.frequencyMhz} MHz"
            gpu.maxFrequencyMhz != null -> "Max ${gpu.maxFrequencyMhz} MHz"
            else -> null
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CompactMetricChip(
                label = "Clock",
                value = freqDisplay ?: "Unavailable",
                source = if (freqDisplay != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                available = freqDisplay != null,
            )
            CompactMetricChip(
                label = "Util",
                value = gpu.utilizationPct?.let { "${"%.1f".format(it)}%" } ?: "Unavailable",
                source = if (gpu.utilizationPct != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                available = gpu.utilizationPct != null,
            )
            CompactMetricChip(
                label = "Temp",
                value = gpu.temperatureC?.let { FormatUtils.formatTemperature(it, preferences.tempUnit) } ?: "Unavailable",
                source = if (gpu.temperatureC != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                available = gpu.temperatureC != null,
            )
            gpu.memoryInfo?.let { memPool ->
                CompactMetricChip(
                    label = "Pool",
                    value = memPool,
                    source = DataSourceType.MEASURED,
                    available = true,
                )
            }
        }

        // Only show chart when real history is supported
        when {
            gpu.usageHistory.size >= 2 -> {
                TelemetryLineChart(
                    values = gpu.usageHistory,
                    lineColor = semantic.info,
                    unitLabel = "%",
                    title = "GPU Utilization History",
                    emptyMessage = "",
                    height = 96.dp,
                )
            }
            gpu.frequencyHistory.size >= 2 -> {
                TelemetryLineChart(
                    values = gpu.frequencyHistory,
                    lineColor = semantic.info,
                    unitLabel = "MHz",
                    title = "GPU Clock Frequency History",
                    emptyMessage = "",
                    height = 96.dp,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "OpenGL ES: ${gpu.glVersion}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            DataSourceBadge(source = DataSourceType.MANUFACTURER_REPORTED)
        }

        if (!hasLiveCounters) {
            Text(
                text = gpu.limitationNote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UnifiedMemoryCard(
    memory: MemoryMonitorSnapshot,
    junkReport: MemoryJunkReport?,
    isScanningJunk: Boolean,
    onScanMemoryJunk: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = PhoneCareColors.semantic
    val barColor = if (memory.isLowMemory) semantic.warning else semantic.cyanAccent
    var showDetails by rememberSaveable { mutableStateOf(false) }

    SectionCard(modifier = modifier) {
        // Header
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
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = barColor,
                    modifier = Modifier.size(20.dp),
                )
                Text("Memory (RAM)", style = MaterialTheme.typography.titleMedium)
            }
            StatusPill(
                text = when {
                    memory.totalBytes <= 0L -> "Reading…"
                    memory.isLowMemory -> "Pressure · ${memory.usagePct.roundToInt()}%"
                    else -> "${"%.1f".format(memory.usagePct)}% Used"
                },
                color = barColor,
            )
        }

        // Primary horizontal usage bar
        ProgressMetricBar(
            label = if (memory.totalBytes > 0L) {
                "${FormatUtils.formatBytes(memory.usedBytes)} / ${FormatUtils.formatBytes(memory.totalBytes)}"
            } else {
                "Reading physical memory…"
            },
            valueText = if (memory.totalBytes > 0L) {
                "${FormatUtils.formatBytes(memory.availableBytes)} avail"
            } else "—",
            progress = memory.usagePct / 100f,
            color = barColor,
        )

        // Compact 3-column stat row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactStatTile(
                label = "Total",
                value = if (memory.totalBytes > 0L) FormatUtils.formatBytes(memory.totalBytes) else "—",
                badge = DataSourceType.MEASURED,
                modifier = Modifier.weight(1f),
            )
            CompactStatTile(
                label = "Used",
                value = if (memory.totalBytes > 0L) FormatUtils.formatBytes(memory.usedBytes) else "—",
                badge = DataSourceType.CALCULATED,
                modifier = Modifier.weight(1f),
            )
            CompactStatTile(
                label = "Available",
                value = if (memory.totalBytes > 0L) FormatUtils.formatBytes(memory.availableBytes) else "—",
                badge = DataSourceType.MEASURED,
                modifier = Modifier.weight(1f),
            )
        }

        // Compact cached / swap / own PSS readout
        val cachedText = memory.cachedBytes?.let { FormatUtils.formatBytes(it) }
        val swapUsed = if (memory.swapTotalBytes != null && memory.swapFreeBytes != null) {
            (memory.swapTotalBytes - memory.swapFreeBytes).coerceAtLeast(0L)
        } else null
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = buildString {
                    if (cachedText != null) {
                        append("Cached: $cachedText")
                    } else {
                        append("Cached: Unavailable")
                    }
                    if (swapUsed != null && memory.swapTotalBytes != null) {
                        append(" · Swap: ${FormatUtils.formatBytes(swapUsed)}/${FormatUtils.formatBytes(memory.swapTotalBytes)}")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (memory.ownAppPssBytes > 0L) {
                Text(
                    text = "App: ${FormatUtils.formatBytes(memory.ownAppPssBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Expandable history + memory analysis (preserves all previous Memory tab features)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { showDetails = !showDetails }
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .testTag("memory_details_toggle"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "History & Memory Analysis",
                style = MaterialTheme.typography.titleSmall,
                color = semantic.cyanAccent,
            )
            Icon(
                imageVector = if (showDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (showDetails) "Collapse memory details" else "Expand memory details",
                tint = semantic.cyanAccent,
            )
        }

        AnimatedVisibility(
            visible = showDetails,
            enter = expandVertically(spring(stiffness = 320f)) + fadeIn(),
            exit = shrinkVertically(spring(stiffness = 320f)) + fadeOut(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TelemetryLineChart(
                    values = memory.usageHistory,
                    lineColor = barColor,
                    unitLabel = "%",
                    title = "RAM Utilization History",
                    emptyMessage = "Collecting live memory samples…",
                    height = 96.dp,
                )
                memory.freeBytes?.let {
                    MetricReadoutRow("Free (Unused)", FormatUtils.formatBytes(it), sourceBadge = DataSourceType.MEASURED)
                }
                memory.buffersBytes?.let {
                    MetricReadoutRow("Kernel Buffers", FormatUtils.formatBytes(it), sourceBadge = DataSourceType.MEASURED)
                }
                Text(
                    text = "Source: ${memory.sourceNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CleaningServices,
                        contentDescription = null,
                        tint = semantic.cyanAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Safe Memory Analysis",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Text(
                    text = "Analyzes memory breakdown without force-stopping apps or labeling OS page cache as junk.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onScanMemoryJunk,
                    enabled = !isScanningJunk,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("scan_memory_junk_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (isScanningJunk) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Analyzing Memory…")
                    } else {
                        Text("Scan Memory Junk")
                    }
                }
                if (junkReport != null) {
                    Text(
                        text = junkReport.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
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
}

@Composable
private fun CompactDeviceSummaryCard(
    appState: PhoneCareUiState,
    monitorState: DeviceMonitorUiState,
    onOpenStorageTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val device = appState.deviceSpec
    val storage = appState.storage
    val condColor = storage?.let { storageConditionColor(it.condition) } ?: PhoneCareColors.semantic.info

    SectionCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Smartphone,
                contentDescription = null,
                tint = PhoneCareColors.semantic.info,
                modifier = Modifier.size(18.dp),
            )
            Text("Device & Storage Summary", style = MaterialTheme.typography.titleSmall)
        }
        MetricReadoutRow(
            label = "Device",
            value = device?.let { "${it.manufacturer} ${it.model}" } ?: "Detecting…",
        )
        MetricReadoutRow(
            label = "Android",
            value = device?.let { "Android ${it.androidVersion} (API ${it.sdkVersion})" } ?: "Unavailable",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenStorageTab)
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .testTag("overview_card_storage"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Storage,
                    contentDescription = null,
                    tint = condColor,
                    modifier = Modifier.size(18.dp),
                )
                Column {
                    Text("Internal Storage", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = storage?.let {
                            "${FormatUtils.formatBytes(it.availableBytes)} free of ${FormatUtils.formatBytes(it.totalBytes)} (${it.usagePercentage.roundToInt()}% used)"
                        } ?: if (monitorState.volumes.isNotEmpty()) {
                            "${FormatUtils.formatBytes(monitorState.volumes.first().availableBytes)} free"
                        } else {
                            "Unavailable"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open storage monitor",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CompactStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    badge: DataSourceType? = null,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (badge != null) {
                DataSourceBadge(source = badge)
            }
        }
    }
}

@Composable
private fun CompactMetricChip(
    label: String,
    value: String,
    source: DataSourceType,
    available: Boolean,
) {
    val semantic = PhoneCareColors.semantic
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = if (available) MaterialTheme.colorScheme.onSurface else semantic.unsupported,
            )
            DataSourceBadge(source = source)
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
