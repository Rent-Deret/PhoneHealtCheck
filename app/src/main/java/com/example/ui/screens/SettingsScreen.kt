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
import com.example.domain.model.TempUnit
import com.example.domain.model.ThemeMode
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.PhoneCareColors
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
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

        // Transparent Permissions Hub
        item {
            val camGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            SectionCard {
                Text("Permission Explanations", style = MaterialTheme.typography.titleMedium)
                Text(
                    "PhoneCareCheck requests permissions strictly on demand. Battery, storage, thermal, device info, and sensors work with zero dangerous permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Camera (Hardware Test only)", style = MaterialTheme.typography.bodySmall)
                    StatusPill(
                        text = if (camGranted) "Granted" else "Not Requested",
                        color = if (camGranted) semantic.healthy else semantic.unsupported,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Microphone (dB Test only)", style = MaterialTheme.typography.bodySmall)
                    StatusPill(
                        text = if (micGranted) "Granted" else "Not Requested",
                        color = if (micGranted) semantic.healthy else semantic.unsupported,
                    )
                }
                OutlinedButton(
                    onClick = {
                        val intent = android.content.Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null),
                        ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Open Android App Settings") }
            }
        }

        // Privacy & Local Data
        item {
            SectionCard {
                Text("Privacy & Local Data", style = MaterialTheme.typography.titleMedium)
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

        item {
            DisclaimerBanner(text = stringResource(R.string.msg_no_root_required))
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
