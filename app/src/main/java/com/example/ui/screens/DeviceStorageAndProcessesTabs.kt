package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.R
import com.example.domain.engine.DeviceCompatibilityLayer
import com.example.domain.model.AppFilter
import com.example.domain.model.AppProcessEntry
import com.example.domain.model.AppSortOrder
import com.example.domain.model.DataSourceType
import com.example.domain.model.DeviceMonitorUiState
import com.example.domain.model.StorageJunkItem
import com.example.ui.PhoneCareUiState
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.ProgressMetricBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.storageConditionColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils
import kotlin.math.roundToInt

fun LazyListScope.storageMonitorTabContent(
    appState: PhoneCareUiState,
    monitorState: DeviceMonitorUiState,
    onRunBenchmark: (Int) -> Unit,
    onRefresh: () -> Unit,
    onScanStorageJunk: () -> Unit,
    onConfirmDeleteJunk: (List<StorageJunkItem>) -> Unit,
) {
    item {
        StorageOverviewAndBenchmarkCard(
            appState = appState,
            monitorState = monitorState,
            onRunBenchmark = onRunBenchmark,
            onRefresh = onRefresh,
        )
    }

    item {
        StorageJunkScannerCard(
            monitorState = monitorState,
            onScanStorageJunk = onScanStorageJunk,
            onConfirmDeleteJunk = onConfirmDeleteJunk,
        )
    }
}

@Composable
private fun StorageOverviewAndBenchmarkCard(
    appState: PhoneCareUiState,
    monitorState: DeviceMonitorUiState,
    onRunBenchmark: (Int) -> Unit,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val storage = appState.storage
    val semantic = PhoneCareColors.semantic
    var selectedSizeMb by remember { mutableIntStateOf(16) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (storage != null) {
            val condColor = storageConditionColor(storage.condition)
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
                        Icon(Icons.Rounded.Storage, contentDescription = null, tint = condColor)
                        Text("Internal Storage", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(text = storage.condition.label, color = condColor)
                }
                Text(
                    text = "${storage.usagePercentage.roundToInt()}% Used",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                ProgressMetricBar(
                    label = "Used ${FormatUtils.formatBytes(storage.usedBytes)}",
                    valueText = "${FormatUtils.formatBytes(storage.availableBytes)} free",
                    progress = storage.usagePercentage / 100f,
                    color = condColor,
                )
                MetricReadoutRow("Total Capacity", FormatUtils.formatBytes(storage.totalBytes), sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("Available Space", FormatUtils.formatBytes(storage.availableBytes), sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("PhoneCareCheck Cache", FormatUtils.formatBytes(storage.appCacheBytes), sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("PhoneCareCheck Data", FormatUtils.formatBytes(storage.appDataBytes), sourceBadge = DataSourceType.MEASURED)

                val externalVolumes = monitorState.volumes.filter { it.isExternal }
                if (externalVolumes.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    externalVolumes.forEach { vol ->
                        ProgressMetricBar(
                            label = "${vol.label} (${FormatUtils.formatBytes(vol.usedBytes)} / ${FormatUtils.formatBytes(vol.totalBytes)})",
                            valueText = "${vol.usagePct.roundToInt()}%",
                            progress = vol.usagePct / 100f,
                            color = semantic.info,
                        )
                    }
                }
            }
        }

        SectionCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = semantic.cyanAccent)
                Text("Sequential Speed Benchmark", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "Writes and reads a temporary file inside PhoneCareCheck's own cache, then immediately deletes it. No user files are touched.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(8, 16, 32).forEach { mb ->
                    FilterChip(
                        selected = selectedSizeMb == mb,
                        onClick = { selectedSizeMb = mb },
                        label = { Text("$mb MB") },
                        modifier = Modifier.testTag("dm_benchmark_size_$mb"),
                    )
                }
            }
            Button(
                onClick = { onRunBenchmark(selectedSizeMb) },
                enabled = !appState.isBenchmarking,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dm_run_benchmark_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                if (appState.isBenchmarking) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Benchmarking $selectedSizeMb MB…")
                } else {
                    Text("Start $selectedSizeMb MB Benchmark")
                }
            }
            appState.benchmarkError?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = semantic.critical)
            }
            appState.lastBenchmark?.let { res ->
                MetricReadoutRow("Write Speed", "%.1f MB/s".format(res.writeSpeedMbPs), valueColor = semantic.cyanAccent, sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("Read Speed", "%.1f MB/s".format(res.readSpeedMbPs), valueColor = semantic.healthy, sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("Test Size / Duration", "${res.testSizeMb} MB · ${res.elapsedMs} ms")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { DeviceCompatibilityLayer.openSettingsSafely(context, Settings.ACTION_INTERNAL_STORAGE_SETTINGS) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("dm_open_storage_settings"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Android Storage")
                }
                OutlinedButton(
                    onClick = onRefresh,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Refresh")
                }
            }
        }
    }
}

@Composable
private fun StorageJunkScannerCard(
    monitorState: DeviceMonitorUiState,
    onScanStorageJunk: () -> Unit,
    onConfirmDeleteJunk: (List<StorageJunkItem>) -> Unit,
) {
    val semantic = PhoneCareColors.semantic
    val report = monitorState.storageJunkReport
    var showConfirmDialog by remember { mutableStateOf(false) }
    val removableItems = remember(report) { report?.items?.filter { it.isRemovableSafely }.orEmpty() }

    SectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = semantic.cyanAccent)
            Text("Scan Storage Junk", style = MaterialTheme.typography.titleMedium)
        }
        Text(
            text = stringResource(R.string.msg_safe_cleanup_policy),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onScanStorageJunk,
            enabled = !monitorState.isScanningStorageJunk,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("scan_storage_junk_button"),
            shape = RoundedCornerShape(14.dp),
        ) {
            if (monitorState.isScanningStorageJunk) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text("Scanning Safely…")
            } else {
                Text("Scan Storage Junk")
            }
        }

        monitorState.lastCleanupMessage?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall, color = semantic.healthy)
        }

        if (report != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(report.summaryNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            MetricReadoutRow(
                "Safely Removable (Own Cache/Temp)",
                FormatUtils.formatBytes(report.totalRemovableBytes),
                valueColor = if (report.totalRemovableBytes > 0L) semantic.cyanAccent else semantic.healthy,
            )
            MetricReadoutRow("Protected Categories", "${report.protectedItemCount} protected")

            report.items.take(15).forEach { item ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (item.isRemovableSafely) {
                                Text(
                                    text = FormatUtils.formatBytes(item.sizeBytes),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = semantic.cyanAccent,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = "Protected",
                                    tint = semantic.healthy,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Text(
                            text = "${item.category.label} · ${item.path}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.reason,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isRemovableSafely) MaterialTheme.colorScheme.onSurfaceVariant else semantic.healthy,
                        )
                    }
                }
            }

            if (removableItems.isNotEmpty()) {
                OutlinedButton(
                    onClick = { showConfirmDialog = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("review_delete_junk_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Review & Clear ${removableItems.size} Safe Item(s)")
                }
            }
        }
    }

    if (showConfirmDialog && removableItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("Confirm Safe Cache Removal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Only the following PhoneCareCheck cache/temporary items will be deleted. No personal files or databases will be touched.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    removableItems.take(8).forEach { item ->
                        Text(
                            "• ${item.name} (${FormatUtils.formatBytes(item.sizeBytes)}) — ${item.category.label}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (removableItems.size > 8) {
                        Text(
                            "…and ${removableItems.size - 8} more PhoneCareCheck cache item(s).",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onConfirmDeleteJunk(removableItems)
                    },
                    modifier = Modifier.testTag("confirm_delete_junk_button"),
                ) {
                    Text("Delete Confirmed")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

fun LazyListScope.runningProcessesTabContent(
    monitorState: DeviceMonitorUiState,
    onRefreshApps: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSortChange: (AppSortOrder) -> Unit,
    onFilterChange: (AppFilter) -> Unit,
) {
    item {
        RunningAppsHeaderCard(
            monitorState = monitorState,
            onRefreshApps = onRefreshApps,
            onQueryChange = onQueryChange,
            onSortChange = onSortChange,
            onFilterChange = onFilterChange,
        )
    }

    val filtered = monitorState.runningApps
        .filter { entry ->
            val matchesQuery = monitorState.appSearchQuery.isBlank() ||
                entry.appName.contains(monitorState.appSearchQuery, ignoreCase = true) ||
                entry.packageName.contains(monitorState.appSearchQuery, ignoreCase = true)
            val matchesFilter = when (monitorState.appFilter) {
                AppFilter.ALL -> true
                AppFilter.FOREGROUND -> entry.isForegroundRecent
                AppFilter.BACKGROUND -> !entry.isForegroundRecent
            }
            matchesQuery && matchesFilter
        }
        .let { list ->
            when (monitorState.appSortOrder) {
                AppSortOrder.MEMORY -> list.sortedWith(compareByDescending<AppProcessEntry> { it.ramBytes ?: -1L }.thenByDescending { it.isOwnApp })
                AppSortOrder.CPU -> list.sortedWith(compareByDescending<AppProcessEntry> { it.cpuPct ?: -1f }.thenByDescending { it.isForegroundRecent })
                AppSortOrder.STORAGE -> list.sortedWith(compareByDescending<AppProcessEntry> { it.storageBytes ?: -1L }.thenBy { it.appName.lowercase() })
                AppSortOrder.BATTERY -> list.sortedWith(compareByDescending<AppProcessEntry> { it.foregroundTimeMs ?: -1L }.thenByDescending { it.isOwnApp })
            }
        }

    if (monitorState.isLoadingApps && filtered.isEmpty()) {
        item {
            SectionCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Loading visible applications…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    } else if (filtered.isEmpty()) {
        item {
            SectionCard {
                Text("No matching applications found.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    } else {
        items(filtered, key = { it.packageName }) { app ->
            AppProcessRow(app = app)
        }
    }
}

@Composable
private fun RunningAppsHeaderCard(
    monitorState: DeviceMonitorUiState,
    onRefreshApps: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSortChange: (AppSortOrder) -> Unit,
    onFilterChange: (AppFilter) -> Unit,
) {
    val context = LocalContext.current
    val semantic = PhoneCareColors.semantic
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!monitorState.hasUsageAccess) {
            SectionCard(borderColor = semantic.warning.copy(alpha = 0.5f)) {
                Text("Optional Usage Access Needed for Full Metrics", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(R.string.msg_usage_access_rationale),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { DeviceCompatibilityLayer.openSettingsSafely(context, Settings.ACTION_USAGE_ACCESS_SETTINGS) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_usage_access_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Grant Usage Access in Settings")
                }
            }
        }

        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Applications (${monitorState.runningApps.size})", style = MaterialTheme.typography.titleMedium)
                TextButton(
                    onClick = onRefreshApps,
                    modifier = Modifier.testTag("refresh_apps_button"),
                ) {
                    Text("Refresh")
                }
            }
            OutlinedTextField(
                value = monitorState.appSearchQuery,
                onValueChange = onQueryChange,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search app name or package") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("apps_search_input"),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AppFilter.entries) { filter ->
                    FilterChip(
                        selected = monitorState.appFilter == filter,
                        onClick = { onFilterChange(filter) },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("app_filter_${filter.name.lowercase()}"),
                    )
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AppSortOrder.entries) { sort ->
                    FilterChip(
                        selected = monitorState.appSortOrder == sort,
                        onClick = { onSortChange(sort) },
                        label = { Text("Sort: ${sort.label}") },
                        modifier = Modifier.testTag("app_sort_${sort.name.lowercase()}"),
                    )
                }
            }
            Text(
                text = "Android restricts per-app CPU/RAM/battery reading for third-party processes without root. PhoneCareCheck shows exact values only where Android APIs expose them.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppProcessRow(app: AppProcessEntry) {
    val context = LocalContext.current
    var showDetails by remember { mutableStateOf(false) }
    val semantic = PhoneCareColors.semantic
    val appBitmap = remember(app.packageName) {
        runCatching {
            context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }

    SectionCard(onClick = { showDetails = true }) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (appBitmap != null) {
                Image(
                    bitmap = appBitmap,
                    contentDescription = stringResource(R.string.cd_app_icon),
                    modifier = Modifier.size(38.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = stringResource(R.string.cd_app_icon),
                    tint = semantic.cyanAccent,
                    modifier = Modifier.size(38.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusPill(
                text = app.statusLabel,
                color = when {
                    app.isOwnApp -> semantic.cyanAccent
                    app.isForegroundRecent -> semantic.healthy
                    app.isRunningProcess -> semantic.info
                    else -> semantic.unsupported
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "RAM: ${app.ramBytes?.let { FormatUtils.formatBytes(it) } ?: "Restricted"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Storage: ${app.storageBytes?.let { FormatUtils.formatBytes(it) } ?: "N/A"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text(app.appName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MetricReadoutRow("Package", app.packageName)
                    MetricReadoutRow("Status", app.statusLabel)
                    MetricReadoutRow("RAM (PSS)", app.ramBytes?.let { FormatUtils.formatBytes(it) } ?: "Restricted by Android")
                    MetricReadoutRow("CPU Usage", app.cpuPct?.let { "${"%.1f".format(it)}%" } ?: "Restricted (non-root)")
                    MetricReadoutRow("App + Data Storage", app.storageBytes?.let { FormatUtils.formatBytes(it) } ?: "Grant Usage Access")
                    MetricReadoutRow("Cache", app.cacheBytes?.let { FormatUtils.formatBytes(it) } ?: "Grant Usage Access")
                    app.foregroundTimeMs?.let {
                        MetricReadoutRow("24h Foreground Time", "${it / 60_000L}m ${(it / 1000L) % 60L}s")
                    }
                    app.lastUsedMs?.let {
                        MetricReadoutRow("Last Used", FormatUtils.formatTimestamp(it))
                    }
                    MetricReadoutRow("Battery Usage", app.batteryNote ?: "Unavailable")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDetails = false
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${app.packageName}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                ) {
                    Text("Open App Info")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDetails = false }) {
                    Text("Close")
                }
            },
        )
    }
}
