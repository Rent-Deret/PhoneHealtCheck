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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.local.AppPreferences
import com.example.domain.model.AppFilter
import com.example.domain.model.AppSortOrder
import com.example.domain.model.DeviceMonitorTab
import com.example.domain.model.DeviceMonitorUiState
import com.example.domain.model.StorageJunkItem
import com.example.domain.model.WarningRegistry
import com.example.ui.PhoneCareUiState
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.StatusPill
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils

@Composable
fun DeviceMonitorScreen(
    appState: PhoneCareUiState,
    monitorState: DeviceMonitorUiState,
    preferences: AppPreferences,
    onSelectTab: (DeviceMonitorTab) -> Unit,
    onActiveChanged: (Boolean) -> Unit,
    onRefreshNow: () -> Unit,
    onRunStorageBenchmark: (Int) -> Unit,
    onScanMemoryJunk: () -> Unit,
    onScanStorageJunk: () -> Unit,
    onConfirmDeleteJunk: (List<StorageJunkItem>) -> Unit,
    onRefreshApps: () -> Unit,
    onAppQueryChange: (String) -> Unit,
    onAppSortChange: (AppSortOrder) -> Unit,
    onAppFilterChange: (AppFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> onActiveChanged(true)
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_PAUSE -> onActiveChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            onActiveChanged(true)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onActiveChanged(false)
        }
    }

    val tabs = DeviceMonitorTab.entries
    val selectedIndex = tabs.indexOf(monitorState.activeTab).coerceAtLeast(0)
    val semantic = PhoneCareColors.semantic

    Column(modifier = modifier.fillMaxSize()) {
        // Single global monitoring status header & manual refresh control
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "System Monitor",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    ContextualWarningIconButton(warning = WarningRegistry.deviceMonitorSampling)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusPill(
                        text = if (monitorState.isMonitoringActive) "Active Monitoring" else "Paused",
                        color = if (monitorState.isMonitoringActive) semantic.healthy else semantic.warning,
                    )
                    Text(
                        text = buildString {
                            append("Auto · ${"%.1f".format(monitorState.mode.intervalMs / 1000.0)}s")
                            if (monitorState.lastUpdatedMs > 0L) {
                                append(" · ${FormatUtils.formatTimeShort(monitorState.lastUpdatedMs)}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = onRefreshNow,
                enabled = !monitorState.isRefreshing,
                modifier = Modifier.testTag("device_monitor_refresh_button"),
            ) {
                if (monitorState.isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = semantic.cyanAccent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh),
                        tint = semantic.cyanAccent,
                    )
                }
            }
        }

        // Consolidated 3-tab strip: Monitor (unified CPU/GPU/RAM) | Storage | Processes
        PrimaryTabRow(selectedTabIndex = selectedIndex) {
            tabs.forEach { tab ->
                Tab(
                    selected = monitorState.activeTab == tab,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.testTag("device_tab_${tab.name.lowercase()}"),
                    text = { Text(tab.label, maxLines = 1) },
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("device_monitor_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (monitorState.activeTab) {
                DeviceMonitorTab.MONITOR -> {
                    unifiedHardwareMonitorContent(
                        appState = appState,
                        monitorState = monitorState,
                        preferences = preferences,
                        onScanMemoryJunk = onScanMemoryJunk,
                        onOpenStorageTab = { onSelectTab(DeviceMonitorTab.STORAGE) },
                    )
                }
                DeviceMonitorTab.STORAGE -> {
                    storageMonitorTabContent(
                        appState = appState,
                        monitorState = monitorState,
                        onRunBenchmark = onRunStorageBenchmark,
                        onRefresh = onRefreshNow,
                        onScanStorageJunk = onScanStorageJunk,
                        onConfirmDeleteJunk = onConfirmDeleteJunk,
                    )
                }
                DeviceMonitorTab.PROCESSES -> {
                    runningProcessesTabContent(
                        monitorState = monitorState,
                        onRefreshApps = onRefreshApps,
                        onQueryChange = onAppQueryChange,
                        onSortChange = onAppSortChange,
                        onFilterChange = onAppFilterChange,
                    )
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}
