package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.AppPreferences
import com.example.domain.engine.DeviceCompatibilityLayer
import com.example.domain.model.PermissionCapabilityItem
import com.example.domain.model.PermissionCategory
import com.example.domain.model.TempUnit
import com.example.domain.model.ThemeMode
import com.example.domain.model.WarningRegistry
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.PhoneCareColors
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontWeight
import android.net.Uri
import android.content.Intent
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    permissionCapabilities: List<PermissionCapabilityItem> = emptyList(),
    onRefreshVerification: () -> Unit = {},
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetTempUnit: (TempUnit) -> Unit,
    onSetSamplingInterval: (Int) -> Unit,
    onSetThermalThreshold: (Float) -> Unit,
    onSetNotifications: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = PhoneCareColors.semantic
    var showClearDialog by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onSetNotifications(granted)
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear local diagnostic history?") },
            text = { Text("All saved reports, battery logs, and thermal logs on this phone will be permanently deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearHistory()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Clear History") }
            },
            dismissButton = { TextButton(onClick = { showClearDialog = false }) { Text("Cancel") } },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Appearance
        item {
            SectionCard {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = preferences.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_${mode.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        // Telemetry Preferences
        item {
            SectionCard {
                Text("Monitoring Preferences", style = MaterialTheme.typography.titleMedium)
                Text("Temperature Unit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TempUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = preferences.tempUnit == unit,
                            onClick = { onSetTempUnit(unit) },
                            label = { Text(unit.symbol) },
                            modifier = Modifier.testTag("unit_${unit.name.lowercase()}"),
                        )
                    }
                }

                Text(
                    "Live Sampling Interval: ${preferences.samplingIntervalSec}s",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = preferences.samplingIntervalSec.toFloat(),
                    onValueChange = { onSetSamplingInterval(it.roundToInt()) },
                    valueRange = 1f..10f,
                    steps = 8,
                )

                Text(
                    "Thermal Warning Threshold: ${preferences.thermalWarningThresholdC.roundToInt()} °C",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = preferences.thermalWarningThresholdC,
                    onValueChange = { onSetThermalThreshold(it) },
                    valueRange = 36f..50f,
                    steps = 13,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Diagnostic Notifications", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = preferences.notificationsEnabled,
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                                if (granted) onSetNotifications(true)
                                else notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onSetNotifications(enable)
                            }
                        },
                    )
                }
            }
        }

        // Adaptive 3-Category Permissions Hub
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Adaptive Permissions Matrix", style = MaterialTheme.typography.titleMedium)
                    TextButton(
                        onClick = onRefreshVerification,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("settings_recheck_permissions"),
                    ) { Text("Verify") }
                }
                Text(
                    "Clear separation between read-only hardware access, optional user-authorized settings, and operations blocked without root.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PermissionCategory.entries.forEach { category ->
                    val items = permissionCapabilities.filter { it.category == category }
                    if (items.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = category.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = semantic.cyanAccent,
                        )
                        items.forEach { item ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatusPill(
                                        text = item.statusLabel,
                                        color = when {
                                            category == PermissionCategory.PROTECTED_SYSTEM_KERNEL -> semantic.unsupported
                                            item.isGrantedOrAvailable -> semantic.healthy
                                            else -> semantic.warning
                                        },
                                    )
                                }
                                Text(
                                    text = item.explanation,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!item.safeAlternative.isNullOrBlank()) {
                                    Text(
                                        text = "Alternative: ${item.safeAlternative}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.info,
                                    )
                                }
                                if (item.requiresWriteSettings && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    OutlinedButton(
                                        onClick = {
                                            val intent = Intent(
                                                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                                Uri.parse("package:${context.packageName}"),
                                            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                            runCatching { context.startActivity(intent) }
                                                .onFailure { DeviceCompatibilityLayer.openSettingsSafely(context, Settings.ACTION_SETTINGS) }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("settings_write_settings_button"),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text(if (item.isGrantedOrAvailable) "Review Modify System Settings" else "Authorize Modify System Settings")
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                OutlinedButton(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Open Android App Settings") }
            }
        }

        // Privacy & Local Data
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Privacy & Local Data", style = MaterialTheme.typography.titleMedium)
                    ContextualWarningIconButton(warning = WarningRegistry.settingsNoRoot)
                }
                MetricReadoutRow("Data Processing", "100% On-Device", valueColor = semantic.healthy)
                MetricReadoutRow("Cloud Upload", "Disabled by Default", valueColor = semantic.healthy)
                MetricReadoutRow("Root Access Required", "Never", valueColor = semantic.healthy)
                OutlinedButton(
                    onClick = { showClearDialog = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_clear_history_button"),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Delete Local Diagnostic History") }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
