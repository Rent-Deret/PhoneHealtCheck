package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.domain.model.DataSourceType
import com.example.ui.PhoneCareUiState
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils
import kotlin.math.roundToInt

@Composable
fun DeviceInfoScreen(
    state: PhoneCareUiState,
    modifier: Modifier = Modifier,
) {
    val spec = state.deviceSpec
    val semantic = PhoneCareColors.semantic

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (spec == null) {
            item { SectionCard { Text("Reading device specifications…") } }
            return@LazyColumn
        }

        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${spec.manufacturer} ${spec.model}", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    StatusPill(
                        text = if (spec.isEmulatorLikely) "Emulator" else "Physical",
                        color = if (spec.isEmulatorLikely) semantic.warning else semantic.healthy,
                    )
                }
                Text(
                    text = state.oemProfile?.displayName ?: spec.brand,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SectionCard {
                Text("Device Identity", style = MaterialTheme.typography.titleMedium)
                MetricReadoutRow("Manufacturer", spec.manufacturer, sourceBadge = DataSourceType.MANUFACTURER_REPORTED)
                MetricReadoutRow("Brand", spec.brand)
                MetricReadoutRow("Model", spec.model)
                MetricReadoutRow("Product", spec.product)
                MetricReadoutRow("Codename", spec.deviceCodename)
            }
        }

        item {
            SectionCard {
                Text("Operating System & Build", style = MaterialTheme.typography.titleMedium)
                MetricReadoutRow("Android Version", spec.androidVersion, sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("SDK / API Level", "${spec.sdkVersion}")
                MetricReadoutRow("Security Patch", spec.securityPatch)
                MetricReadoutRow("Kernel Version", spec.kernelVersion)
                MetricReadoutRow("Build Number", spec.buildNumber)
                MetricReadoutRow("Bootloader", spec.bootloader)
            }
        }

        item {
            val usedRam = (spec.totalRamBytes - spec.availableRamBytes).coerceAtLeast(0L)
            SectionCard {
                Text("Processor & Memory", style = MaterialTheme.typography.titleMedium)
                MetricReadoutRow("SoC / Platform", spec.socInfo, sourceBadge = DataSourceType.MANUFACTURER_REPORTED)
                MetricReadoutRow("Hardware", spec.hardware)
                MetricReadoutRow("CPU ABIs", spec.cpuAbi)
                MetricReadoutRow("CPU Cores", "${spec.cpuCoreCount}")
                MetricReadoutRow("Total RAM", FormatUtils.formatBytes(spec.totalRamBytes), sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("Available RAM", FormatUtils.formatBytes(spec.availableRamBytes), sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("Used RAM", FormatUtils.formatBytes(usedRam))
                MetricReadoutRow("Low Memory Flag", if (spec.lowMemory) "Yes" else "No", valueColor = if (spec.lowMemory) semantic.warning else semantic.healthy)
            }
        }

        item {
            SectionCard {
                Text("Display & Graphics", style = MaterialTheme.typography.titleMedium)
                MetricReadoutRow("Resolution", spec.displayResolution, sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("Current Refresh Rate", "${spec.refreshRateHz.roundToInt()} Hz")
                MetricReadoutRow(
                    "Supported Modes",
                    spec.supportedRefreshRates.joinToString(", ") { "${it.roundToInt()} Hz" },
                )
                MetricReadoutRow("Density", "${spec.screenDensityDpi} dpi")
                MetricReadoutRow("GPU Details", "Restricted / requires EGL surface", valueColor = semantic.unsupported, sourceBadge = DataSourceType.UNSUPPORTED)
            }
        }

        item {
            SectionCard {
                Text("Connectivity & Battery Tech", style = MaterialTheme.typography.titleMedium)
                MetricReadoutRow("Network Status", spec.networkStatus, sourceBadge = DataSourceType.MEASURED)
                MetricReadoutRow("Battery Technology", spec.batteryTechnology ?: "Unavailable")
                MetricReadoutRow("Total Sensors", "${spec.sensorCount}")
            }
        }

        item {
            SectionCard {
                Text("Hardware Feature Flags", style = MaterialTheme.typography.titleMedium)
                val features = listOf(
                    "Rear Camera" to spec.hasCameraRear,
                    "Front Camera" to spec.hasCameraFront,
                    "Flash / Torch" to spec.hasFlash,
                    "Microphone" to spec.hasMicrophone,
                    "Fingerprint Sensor" to spec.hasFingerprint,
                    "NFC" to spec.hasNfc,
                    "Bluetooth" to spec.hasBluetooth,
                    "Gyroscope" to spec.hasGyroscope,
                    "Barometer" to spec.hasBarometer,
                    "Proximity Sensor" to spec.hasProximity,
                    "Ambient Light Sensor" to spec.hasLightSensor,
                    "Step Counter" to spec.hasStepCounter,
                )
                features.forEach { (name, supported) ->
                    MetricReadoutRow(
                        label = name,
                        value = if (supported) "Supported" else "Not Detected",
                        valueColor = if (supported) semantic.healthy else semantic.unsupported,
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
