package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.DeviceMonitorTab
import com.example.domain.model.ThemeMode
import com.example.ui.navigation.AppDestination
import com.example.ui.screens.BatteryCareScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeviceInfoScreen
import com.example.ui.screens.DeviceMonitorScreen
import com.example.ui.screens.DisplayDiagnosticsScreen
import com.example.ui.screens.HardwareTestScreen
import com.example.ui.screens.RepairAssistantScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SensorTestScreen
import com.example.ui.screens.SettingsScreen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import com.example.ui.screens.SmartCleanerScreen
import com.example.ui.screens.StorageHealthScreen
import com.example.ui.screens.SystemDiagnosticsScreen
import com.example.ui.screens.TemperatureScreen
import com.example.ui.theme.PhoneCareColors
import com.example.ui.theme.PhoneCareTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneCareRoot(viewModel: PhoneCareViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val monitorState by viewModel.deviceMonitorState.collectAsStateWithLifecycle()
    val smartCleanerState by viewModel.smartCleanerState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val reports by viewModel.reports.collectAsStateWithLifecycle()
    val batteryHistoryDb by viewModel.batteryHistoryDb.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            val label = uri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Selected Folder" } ?: "Selected Folder"
            viewModel.setSmartCleanerSafFolder(uri.toString(), label)
        }
    }

    val darkTheme = when (preferences.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    PhoneCareTheme(darkTheme = darkTheme) {
        val drawerState = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        val currentDest = state.currentDestination

        BackHandler(enabled = drawerState.isOpen || state.selectedReport != null || currentDest != AppDestination.DASHBOARD) {
            if (drawerState.isOpen) {
                scope.launch { drawerState.close() }
            } else {
                viewModel.navigateBack()
            }
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 16.dp),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                            Text(
                                text = "PhoneCareCheck",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = state.deviceSpec?.let { "${it.manufacturer} ${it.model}" }
                                    ?: "Device Health Diagnostics",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(8.dp))

                        val sections = AppDestination.entries.groupBy { it.section }
                        sections.forEach { (sectionName, items) ->
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            Text(
                                text = sectionName.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            )
                            items.forEach { dest ->
                                val selected = dest == currentDest
                                NavigationDrawerItem(
                                    label = { Text(dest.title) },
                                    selected = selected,
                                    onClick = {
                                        viewModel.navigateTo(dest)
                                        scope.launch { drawerState.close() }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = null,
                                        )
                                    },
                                    modifier = Modifier
                                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                                        .testTag("drawer_${dest.route}"),
                                )
                            }
                        }
                    }
                }
            },
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.navigationBars,
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        CenterAlignedTopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            navigationIcon = {
                                if (currentDest == AppDestination.DASHBOARD) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("open_drawer_button"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Menu,
                                            contentDescription = stringResource(R.string.cd_open_menu),
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = { viewModel.navigateBack() },
                                        modifier = Modifier.testTag("navigate_back_button"),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = stringResource(R.string.cd_navigate_back),
                                        )
                                    }
                                }
                            },
                            title = {
                                Text(
                                    text = if (currentDest == AppDestination.DASHBOARD) "PhoneCareCheck" else currentDest.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            actions = {
                                IconButton(
                                    onClick = { viewModel.refreshNow() },
                                    modifier = Modifier.testTag("top_refresh_button"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.cd_refresh),
                                        tint = PhoneCareColors.semantic.cyanAccent,
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.toggleQuickDarkLight() },
                                    modifier = Modifier.testTag("top_theme_toggle_button"),
                                ) {
                                    Icon(
                                        imageVector = if (darkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                        contentDescription = stringResource(R.string.cd_toggle_theme),
                                    )
                                }
                            },
                        )
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                AppDestination.bottomBarItems.forEach { dest ->
                                    val selected = dest == currentDest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.navigateTo(dest) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.title,
                                            )
                                        },
                                        label = { Text(dest.shortTitle, maxLines = 1) },
                                        modifier = Modifier.testTag("bottom_${dest.route}"),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useNavRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                                ) {
                                    Icon(Icons.Rounded.Menu, contentDescription = stringResource(R.string.cd_open_menu))
                                }
                                AppDestination.bottomBarItems.forEach { dest ->
                                    val selected = dest == currentDest
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.navigateTo(dest) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.title,
                                            )
                                        },
                                        label = { Text(dest.shortTitle, maxLines = 1) },
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            val contentModifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 840.dp)
                                .fillMaxHeight()

                            AnimatedContent(
                                targetState = currentDest,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "destination_transition",
                            ) { dest ->
                                when (dest) {
                                    AppDestination.DASHBOARD -> DashboardScreen(
                                        state = state,
                                        preferences = preferences,
                                        latestReport = reports.firstOrNull(),
                                        onNavigate = viewModel::navigateTo,
                                        onRunFullScan = {
                                            viewModel.openSmartScanner(autoStart = true)
                                        },
                                        onOpenReport = { report ->
                                            viewModel.selectReport(report)
                                            viewModel.navigateTo(AppDestination.REPORTS)
                                        },
                                        onOpenStorageMonitor = {
                                            viewModel.openDeviceMonitorTab(DeviceMonitorTab.STORAGE)
                                        },
                                        modifier = contentModifier,
                                    )
                                    AppDestination.BATTERY_CARE -> BatteryCareScreen(
                                        state = state,
                                        preferences = preferences,
                                        historyDb = batteryHistoryDb,
                                        onStartBatteryScan = viewModel::startRealBatteryScan,
                                        onPauseBatteryScan = viewModel::pauseSectorScan,
                                        onResumeBatteryScan = viewModel::resumeSectorScan,
                                        onStopBatteryScan = { viewModel.stopSectorScan(saveSession = true) },
                                        modifier = contentModifier,
                                    )
                                    AppDestination.DEVICE_MONITOR -> DeviceMonitorScreen(
                                        appState = state,
                                        monitorState = monitorState,
                                        preferences = preferences,
                                        onSelectTab = viewModel::setDeviceMonitorTab,
                                        onActiveChanged = viewModel::setDeviceMonitorActive,
                                        onRefreshNow = viewModel::refreshDeviceMonitorNow,
                                        onRunStorageBenchmark = viewModel::runStorageBenchmark,
                                        onScanMemoryJunk = viewModel::scanMemoryJunk,
                                        onScanStorageJunk = viewModel::scanStorageJunk,
                                        onConfirmDeleteJunk = viewModel::confirmDeleteStorageJunk,
                                        onRefreshApps = viewModel::refreshRunningApps,
                                        onAppQueryChange = viewModel::setAppSearchQuery,
                                        onAppSortChange = viewModel::setAppSortOrder,
                                        onAppFilterChange = viewModel::setAppFilter,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.STORAGE_HEALTH -> StorageHealthScreen(
                                        state = state,
                                        onRunBenchmark = viewModel::runStorageBenchmark,
                                        onRefresh = viewModel::refreshNow,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.SMART_CLEANER -> SmartCleanerScreen(
                                        state = smartCleanerState,
                                        onStartScan = viewModel::startSmartScan,
                                        onCancelScan = viewModel::cancelSmartScan,
                                        onPickSafFolder = { safFolderLauncher.launch(null) },
                                        onClearSafFolder = { viewModel.setSmartCleanerSafFolder(null, null) },
                                        onToggleEntry = viewModel::toggleSmartScanSelection,
                                        onSelectAllSafe = viewModel::selectAllSafeSmartScanItems,
                                        onClearSelection = viewModel::clearSmartScanSelection,
                                        onOpenCleanupPreview = { viewModel.setShowSmartCleanupPreview(true) },
                                        onDismissCleanupPreview = { viewModel.setShowSmartCleanupPreview(false) },
                                        onConfirmCleanup = viewModel::confirmSmartCleanup,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.TEMPERATURE -> TemperatureScreen(
                                        state = state,
                                        preferences = preferences,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.DEVICE_INFO -> DeviceInfoScreen(
                                        state = state,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.DISPLAY_DIAGNOSTICS -> DisplayDiagnosticsScreen(
                                        state = state,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.HARDWARE_TEST -> HardwareTestScreen(
                                        state = state,
                                        onToggleFlashlight = viewModel::toggleFlashlight,
                                        onTestVibration = viewModel::testVibration,
                                        onTestAudio = viewModel::testAudio,
                                        onStartMic = viewModel::startMicrophoneTest,
                                        onStopMic = viewModel::stopMicrophoneTest,
                                        onMarkResult = viewModel::markHardwareTestResult,
                                        onNavigate = viewModel::navigateTo,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.SENSOR_TEST -> SensorTestScreen(
                                        state = state,
                                        categoryLabel = viewModel::sensorCategoryLabel,
                                        onSelectSensor = viewModel::selectAndObserveSensor,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.SYSTEM_DIAGNOSTICS -> SystemDiagnosticsScreen(
                                        state = state,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.REPAIR_ASSISTANT -> RepairAssistantScreen(
                                        state = state,
                                        onRefreshVerification = viewModel::refreshPermissionsAndVerification,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.REPORTS -> ReportsScreen(
                                        reports = reports,
                                        selectedReport = state.selectedReport,
                                        onSelectReport = viewModel::selectReport,
                                        onDeleteReport = viewModel::deleteReport,
                                        onClearAll = viewModel::clearAllHistory,
                                        onRunNewScan = viewModel::runFullDiagnosticScan,
                                        modifier = contentModifier,
                                    )
                                    AppDestination.SETTINGS -> SettingsScreen(
                                        preferences = preferences,
                                        permissionCapabilities = state.permissionCapabilities,
                                        onRefreshVerification = viewModel::refreshPermissionsAndVerification,
                                        onSetThemeMode = viewModel::setThemeMode,
                                        onSetTempUnit = viewModel::setTempUnit,
                                        onSetSamplingInterval = viewModel::setSamplingInterval,
                                        onSetThermalThreshold = viewModel::setThermalThreshold,
                                        onSetNotifications = viewModel::setNotificationsEnabled,
                                        onClearHistory = viewModel::clearAllHistory,
                                        modifier = contentModifier,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
