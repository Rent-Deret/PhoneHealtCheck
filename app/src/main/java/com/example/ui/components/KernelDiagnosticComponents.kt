package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.KernelNodeStatus
import com.example.domain.model.KernelSnapshot
import com.example.domain.model.MeasuredValue
import com.example.domain.model.SourceConfidence
import com.example.domain.model.WarningInfo
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils

@Composable
fun SourceConfidenceBadge(confidence: SourceConfidence) {
    val semantic = PhoneCareColors.semantic
    val color = when (confidence) {
        SourceConfidence.HIGH -> semantic.healthy
        SourceConfidence.MEDIUM -> semantic.cyanAccent
        SourceConfidence.LOW -> semantic.warning
        SourceConfidence.UNAVAILABLE -> semantic.unsupported
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
    ) {
        Text(
            text = confidence.label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            maxLines = 1,
        )
    }
}

/**
 * Expandable technical measurement row displaying value, data source badge,
 * confidence pill, raw value, converted value, timestamp, reliability note,
 * and actionable unavailable reason + alternative.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpandableMeasuredMetricRow(
    metric: MeasuredValue<*>,
    modifier: Modifier = Modifier,
) {
    var expanded by remember(metric.key) { mutableStateOf(false) }
    val semantic = PhoneCareColors.semantic
    val valueColor = when {
        metric.isSuspicious -> semantic.warning
        metric.confidence == SourceConfidence.UNAVAILABLE -> semantic.unsupported
        metric.confidence == SourceConfidence.HIGH -> semantic.healthy
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 4.dp)
            .testTag("metric_row_${metric.key}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = metric.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    DataSourceBadge(source = metric.source)
                    SourceConfidenceBadge(confidence = metric.confidence)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = metric.displayValue,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = valueColor,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Hide technical details" else "Show technical details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    TechnicalKvLine("Data Source", metric.sourceDetail)
                    TechnicalKvLine("Raw Value", metric.rawValue)
                    TechnicalKvLine("Converted Value", metric.convertedValue)
                    TechnicalKvLine("Reliability", metric.reliabilityNote)
                    TechnicalKvLine("Timestamp", FormatUtils.formatTimeShort(metric.timestampMs))
                    if (!metric.unavailableReason.isNullOrBlank()) {
                        Text(
                            text = "Reason: ${metric.unavailableReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (metric.isSuspicious) semantic.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!metric.alternativeSuggestion.isNullOrBlank()) {
                        Text(
                            text = "Alternative: ${metric.alternativeSuggestion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.info,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TechnicalKvLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFontFamily,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Expandable Layer 2 Read-Only Linux Kernel Probe Matrix.
 */
@Composable
fun KernelAccessMatrixCard(
    snapshot: KernelSnapshot,
    modifier: Modifier = Modifier,
    infoWarning: WarningInfo? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val semantic = PhoneCareColors.semantic

    SectionCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .testTag("kernel_matrix_toggle"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Kernel & Hardware Access (Read-Only)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${snapshot.readableNodeCount} readable · ${snapshot.deniedNodeCount} restricted · ${snapshot.missingNodeCount} not present",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (infoWarning != null) {
                    ContextualWarningIconButton(warning = infoWarning)
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse kernel node matrix" else "Expand kernel node matrix",
                    tint = semantic.cyanAccent,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "PhoneCareCheck probes accessible sysfs/proc paths strictly read-only without root. Restricted paths safely fall back to Android public APIs.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    snapshot.probes.forEach { probe ->
                        val nodeColor = when (probe.status) {
                            KernelNodeStatus.READABLE -> semantic.healthy
                            KernelNodeStatus.PERMISSION_DENIED -> semantic.warning
                            KernelNodeStatus.MISSING -> semantic.unsupported
                            KernelNodeStatus.EMPTY -> semantic.info
                            KernelNodeStatus.INVALID_FORMAT -> semantic.serious
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = probe.path,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                )
                                StatusPill(text = probe.status.label, color = nodeColor)
                            }
                            if (!probe.rawValue.isNullOrBlank()) {
                                Text(
                                    text = "Raw: ${probe.rawValue}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = semantic.cyanAccent,
                                )
                            } else if (probe.detail.isNotBlank()) {
                                Text(
                                    text = probe.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
