package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.FullDiagnosticReport
import com.example.ui.components.DataSourceBadge
import com.example.ui.components.ProgressMetricBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.severityColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils

@Composable
fun ReportsScreen(
    reports: List<FullDiagnosticReport>,
    selectedReport: FullDiagnosticReport?,
    onSelectReport: (FullDiagnosticReport?) -> Unit,
    onDeleteReport: (Long) -> Unit,
    onClearAll: () -> Unit,
    onRunNewScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = PhoneCareColors.semantic
    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Delete all local history?") },
            text = { Text("This removes all saved diagnostic reports, battery logs, and thermal logs stored locally on this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAll()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete All") }
            },
            dismissButton = { TextButton(onClick = { showClearDialog = false }) { Text("Cancel") } },
        )
    }

    if (selectedReport != null) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Score ${selectedReport.overallScore}/100", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                            Text(
                                "${selectedReport.deviceLabel} · ${FormatUtils.formatTimestamp(selectedReport.timestampMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDeleteReport(selectedReport.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.cd_delete_report), tint = semantic.critical)
                        }
                    }
                    Text(selectedReport.summary, style = MaterialTheme.typography.bodyMedium)
                    ProgressMetricBar("Battery", "${selectedReport.batteryScore}/100", selectedReport.batteryScore / 100f, semantic.healthy)
                    ProgressMetricBar("Storage", "${selectedReport.storageScore}/100", selectedReport.storageScore / 100f, semantic.cyanAccent)
                    ProgressMetricBar("Thermal", "${selectedReport.thermalScore}/100", selectedReport.thermalScore / 100f, semantic.warning)
                    ProgressMetricBar("Memory", "${selectedReport.memoryScore}/100", selectedReport.memoryScore / 100f, MaterialTheme.colorScheme.primary)
                    ProgressMetricBar("Sensors", "${selectedReport.sensorScore}/100", selectedReport.sensorScore / 100f, semantic.info)
                    OutlinedButton(
                        onClick = { onSelectReport(null) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Back to All Reports") }
                }
            }

            items(selectedReport.findings, key = { it.id }) { finding ->
                val color = severityColor(finding.severity)
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(finding.component, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusPill(text = finding.severity.label, color = color)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(finding.currentReading, style = MaterialTheme.typography.labelMedium, color = color)
                        DataSourceBadge(source = finding.sourceType)
                    }
                    Text("Expected: ${finding.expectedCondition}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Status: ${finding.detectedIssue}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(finding.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Action: ${finding.recommendedAction}", style = MaterialTheme.typography.bodySmall, color = semantic.cyanAccent)
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onRunNewScan,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("reports_new_scan_button"),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("New Full Scan") }
                if (reports.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Clear All") }
                }
            }
        }

        if (reports.isEmpty()) {
            item {
                SectionCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Assessment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp),
                        )
                        Text("No Saved Reports", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Run a full diagnostic scan to save a complete local hardware & system snapshot.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(reports, key = { it.id }) { report ->
                SectionCard(
                    onClick = { onSelectReport(report) },
                    modifier = Modifier.testTag("report_item_${report.id}"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Health Score ${report.overallScore}/100",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "${report.deviceLabel} · ${FormatUtils.formatTimestamp(report.timestampMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDeleteReport(report.id) }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.cd_delete_report),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(report.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
