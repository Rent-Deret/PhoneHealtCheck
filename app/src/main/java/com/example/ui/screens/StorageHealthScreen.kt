package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.engine.DeviceCompatibilityLayer
import com.example.domain.model.DataSourceType
import com.example.domain.model.WarningRegistry
import com.example.ui.PhoneCareUiState
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.ProgressMetricBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.storageConditionColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils
import kotlin.math.roundToInt

@Composable
fun StorageHealthScreen(
    state: PhoneCareUiState,
    onRunBenchmark: (Int) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val storage = state.storage
    val semantic = PhoneCareColors.semantic
    var selectedSizeMb by remember { mutableIntStateOf(16) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (storage == null) {
            item {
                SectionCard {
                    Text("Inspecting internal storage…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            return@LazyColumn
        }

        item {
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
                        Text("Internal Storage", style = MaterialTheme.typography.titleLarge)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ContextualWarningIconButton(warning = WarningRegistry.storageNandWear)
                        StatusPill(text = storage.condition.label, color = condColor)
                    }
                }
                Text(
                    text = "${storage.usagePercentage.roundToInt()}% Used",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                ProgressMetricBar(
                    label = "Used ${FormatUtils.formatBytes(storage.usedBytes)}",
                    valueText = "${FormatUtils.formatBytes(storage.availableBytes)} free",
                    progress = storage.usagePercentage / 100f,
                    color = condColor,
                )
                MetricReadoutRow("Total Capacity", FormatUtils.formatBytes(storage.totalBytes), sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("Used Space", FormatUtils.formatBytes(storage.usedBytes), sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("Available Space", FormatUtils.formatBytes(storage.availableBytes), sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("PhoneCareCheck Cache", FormatUtils.formatBytes(storage.appCacheBytes), sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("PhoneCareCheck Data", FormatUtils.formatBytes(storage.appDataBytes), sourceBadge = DataSourceType.MEASURED)
            }
        }

        // Read/Write Benchmark
        item {
            SectionCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = semantic.cyanAccent)
                    Text("Sequential Speed Benchmark", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "Writes and reads a temporary file inside app cache, then immediately deletes it. No user files are touched.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(8, 16, 32).forEach { mb ->
                        FilterChip(
                            selected = selectedSizeMb == mb,
                            onClick = { selectedSizeMb = mb },
                            label = { Text("$mb MB") },
                            modifier = Modifier.testTag("benchmark_size_$mb"),
                        )
                    }
                }
                Button(
                    onClick = { onRunBenchmark(selectedSizeMb) },
                    enabled = !state.isBenchmarking,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_storage_benchmark_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (state.isBenchmarking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Benchmarking $selectedSizeMb MB…")
                    } else {
                        Text("Start $selectedSizeMb MB Benchmark")
                    }
                }

                state.benchmarkError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = semantic.critical)
                }

                state.lastBenchmark?.let { res ->
                    MetricReadoutRow(
                        label = "Write Speed",
                        value = "%.1f MB/s".format(res.writeSpeedMbPs),
                        valueColor = semantic.cyanAccent,
                        sourceBadge = DataSourceType.MEASURED,
                    )
                    MetricReadoutRow(
                        label = "Read Speed",
                        value = "%.1f MB/s".format(res.readSpeedMbPs),
                        valueColor = semantic.healthy,
                        sourceBadge = DataSourceType.MEASURED,
                    )
                    MetricReadoutRow(
                        label = "Test Size / Duration",
                        value = "${res.testSizeMb} MB · ${res.elapsedMs} ms",
                    )
                }
            }
        }

        // Actions
        item {
            SectionCard {
                Text("Safe Cleanup & App Storage", style = MaterialTheme.typography.titleMedium)
                Text(
                    "PhoneCareCheck never deletes personal files or asks for broad storage permissions. Use Android's built-in Storage screen to inspect large files and per-app caches safely.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { DeviceCompatibilityLayer.openSettingsSafely(context, Settings.ACTION_INTERNAL_STORAGE_SETTINGS) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("open_storage_settings_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Open Storage")
                    }
                    OutlinedButton(
                        onClick = onRefresh,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Re-scan")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
