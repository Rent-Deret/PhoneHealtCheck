package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.DisplaySettings
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppDestination(
    val route: String,
    val title: String,
    val shortTitle: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val section: String,
) {
    DASHBOARD(
        route = "dashboard",
        title = "Dashboard",
        shortTitle = "Home",
        selectedIcon = Icons.Rounded.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        section = "Overview",
    ),
    BATTERY_CARE(
        route = "battery_care",
        title = "Battery Care",
        shortTitle = "Battery",
        selectedIcon = Icons.Rounded.BatteryChargingFull,
        unselectedIcon = Icons.Outlined.BatteryChargingFull,
        section = "Power & Health",
    ),
    DEVICE_MONITOR(
        route = "device_monitor",
        title = "Device Monitor",
        shortTitle = "Device",
        selectedIcon = Icons.Rounded.Speed,
        unselectedIcon = Icons.Outlined.Speed,
        section = "Overview",
    ),
    STORAGE_HEALTH(
        route = "storage_health",
        title = "Storage Health",
        shortTitle = "Storage",
        selectedIcon = Icons.Rounded.Storage,
        unselectedIcon = Icons.Outlined.Storage,
        section = "Power & Health",
    ),
    SMART_CLEANER(
        route = "smart_cleaner",
        title = "Smart Scan",
        shortTitle = "Scan",
        selectedIcon = Icons.Rounded.CleaningServices,
        unselectedIcon = Icons.Outlined.CleaningServices,
        section = "Power & Health",
    ),
    TEMPERATURE(
        route = "temperature",
        title = "Temperature",
        shortTitle = "Thermal",
        selectedIcon = Icons.Rounded.DeviceThermostat,
        unselectedIcon = Icons.Outlined.DeviceThermostat,
        section = "Power & Health",
    ),
    DEVICE_INFO(
        route = "device_info",
        title = "Device Info",
        shortTitle = "Specs",
        selectedIcon = Icons.Rounded.PhoneAndroid,
        unselectedIcon = Icons.Outlined.PhoneAndroid,
        section = "Diagnostics",
    ),
    DISPLAY_DIAGNOSTICS(
        route = "display_diagnostics",
        title = "Display & Color",
        shortTitle = "Display",
        selectedIcon = Icons.Rounded.DisplaySettings,
        unselectedIcon = Icons.Outlined.DisplaySettings,
        section = "Diagnostics",
    ),
    HARDWARE_TEST(
        route = "hardware_test",
        title = "Hardware Test",
        shortTitle = "Tests",
        selectedIcon = Icons.Rounded.Memory,
        unselectedIcon = Icons.Outlined.Memory,
        section = "Diagnostics",
    ),
    SENSOR_TEST(
        route = "sensor_test",
        title = "Sensor Test",
        shortTitle = "Sensors",
        selectedIcon = Icons.Rounded.Sensors,
        unselectedIcon = Icons.Outlined.Sensors,
        section = "Diagnostics",
    ),
    SYSTEM_DIAGNOSTICS(
        route = "system_diagnostics",
        title = "System Diagnostics",
        shortTitle = "System",
        selectedIcon = Icons.Rounded.VerifiedUser,
        unselectedIcon = Icons.Outlined.VerifiedUser,
        section = "Assistant & Logs",
    ),
    REPAIR_ASSISTANT(
        route = "repair_assistant",
        title = "Repair Assistant",
        shortTitle = "Repair",
        selectedIcon = Icons.Rounded.Build,
        unselectedIcon = Icons.Outlined.Build,
        section = "Assistant & Logs",
    ),
    REPORTS(
        route = "diagnostic_reports",
        title = "Diagnostic Reports",
        shortTitle = "Reports",
        selectedIcon = Icons.Rounded.Assessment,
        unselectedIcon = Icons.Outlined.Assessment,
        section = "Assistant & Logs",
    ),
    SETTINGS(
        route = "settings",
        title = "Settings",
        shortTitle = "Settings",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        section = "Assistant & Logs",
    );

    companion object {
        val bottomBarItems = listOf(
            DASHBOARD,
            BATTERY_CARE,
            DEVICE_MONITOR,
            HARDWARE_TEST,
            REPAIR_ASSISTANT,
        )
    }
}
