package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.engine.DeviceCompatibilityLayer
import com.example.domain.model.OperationAccessLabel
import com.example.domain.model.OptimizationAction
import com.example.domain.model.VerificationStatus
import com.example.domain.model.WarningRegistry
import com.example.ui.PhoneCareUiState
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.severityColor
import com.example.ui.theme.PhoneCareColors

private enum class RepairFilter(val label: String) {
    ALL("All"),
    ACTIONABLE("Settings / Manual"),
    READ_ONLY("Read Only"),
    BLOCKED("Root / Blocked"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepairAssistantScreen(
    state: PhoneCareUiState,
    onRefreshVerification: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = PhoneCareColors.semantic
    var pendingConfirmation by remember { mutableStateOf<OptimizationAction?>(null) }
    var activeFilter by remember { mutableStateOf(RepairFilter.ALL) }
    var expandedId by remember { mutableStateOf<String?>(null) }

    val filteredActions = remember(state.optimizationActions, activeFilter) {
        when (activeFilter) {
            RepairFilter.ALL -> state.optimizationActions
            RepairFilter.ACTIONABLE -> state.optimizationActions.filter {
                it.operationLabel == OperationAccessLabel.SETTINGS_ACCESS ||
                    it.operationLabel == OperationAccessLabel.USER_ACTION_REQUIRED ||
                    it.operationLabel == OperationAccessLabel.PERMISSION_REQUIRED
            }
            RepairFilter.READ_ONLY -> state.optimizationActions.filter {
                it.operationLabel == OperationAccessLabel.READ_ONLY
            }
            RepairFilter.BLOCKED -> state.optimizationActions.filter {
                it.operationLabel == OperationAccessLabel.ROOT_REQUIRED ||
                    it.operationLabel == OperationAccessLabel.NOT_SUPPORTED
            }
        }
    }

    pendingConfirmation?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingConfirmation = null },
            title = { Text("Open Android Settings?") },
            text = {
                Text(
                    "PhoneCareCheck never deletes files or alters protected system settings automatically. Review and apply any changes manually inside Android Settings.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        DeviceCompatibilityLayer.openSettingsSafely(context, action.settingsAction)
                        pendingConfirmation = null
                    },
                    modifier = Modifier.testTag("repair_confirm_open_settings"),
                ) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmation = null }) { Text("Cancel") }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Filter & Verify header
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Adaptive Repair & Optimization",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    ContextualWarningIconButton(warning = WarningRegistry.repairDriverKernel)
                    TextButton(
                        onClick = onRefreshVerification,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("repair_verify_all_button"),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Re-Verify")
                    }
                }
                Text(
                    text = "Recommendations are generated from real device telemetry and clearly distinguish direct settings actions from operations blocked without root.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RepairFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("repair_filter_${filter.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        items(filteredActions, key = { it.id }) { action ->
            val sevColor = severityColor(action.severity)
            val opColor = operationBadgeColor(action.operationLabel, semantic)
            val isBlocked = action.operationLabel == OperationAccessLabel.ROOT_REQUIRED ||
                action.operationLabel == OperationAccessLabel.NOT_SUPPORTED
            val isExpanded = expandedId == action.id

            SectionCard(borderColor = if (isBlocked) semantic.unsupported.copy(alpha = 0.45f) else sevColor.copy(alpha = 0.45f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedId = if (isExpanded) null else action.id },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(action.title, style = MaterialTheme.typography.titleMedium)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                StatusPill(text = action.operationLabel.label, color = opColor)
                                StatusPill(text = action.category, color = sevColor)
                                VerificationPill(action.verificationStatus, semantic)
                            }
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse details" else "Expand details",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    Text(
                        text = action.detectedCondition,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    Text(
                        text = action.recommendedSolution,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    AnimatedVisibility(visible = isExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DetailLine("Diagnostic Evidence", action.diagnosticEvidence)
                            DetailLine("Possible Cause", action.possibleCause)
                            DetailLine("Required Permission", action.requiredPermission)
                            DetailLine("Execution Mode", if (action.isAutomatic) "Automatic" else "Manual / User-Controlled")
                            if (!action.verificationNote.isNullOrBlank()) {
                                DetailLine("Verification Note", action.verificationNote)
                            }
                            if (action.steps.isNotEmpty()) {
                                Text("Recommended Steps", style = MaterialTheme.typography.labelMedium, color = semantic.cyanAccent)
                                action.steps.forEachIndexed { idx, step ->
                                    Text(
                                        text = "${idx + 1}. $step",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    if (isBlocked) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = semantic.unsupported.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, semantic.unsupported.copy(alpha = 0.3f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = semantic.unsupported,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Unavailable without root or manufacturer system privileges. PhoneCareCheck never fakes completion.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else if (action.settingsAction != null && action.settingsLabel != null) {
                        OutlinedButton(
                            onClick = {
                                if (action.requiresUserConfirmation) pendingConfirmation = action
                                else DeviceCompatibilityLayer.openSettingsSafely(context, action.settingsAction)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("repair_action_${action.id}"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(action.settingsLabel)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun VerificationPill(
    status: VerificationStatus,
    semantic: com.example.ui.theme.SemanticColors,
) {
    val color = when (status) {
        VerificationStatus.VERIFIED_IMPROVED -> semantic.healthy
        VerificationStatus.AWAITING_USER_ACTION -> semantic.warning
        VerificationStatus.BLOCKED_PRIVILEGE -> semantic.unsupported
        VerificationStatus.UNVERIFIABLE -> semantic.info
        VerificationStatus.NOT_RUN -> semantic.unsupported
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (status == VerificationStatus.VERIFIED_IMPROVED) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
        }
        StatusPill(text = status.label, color = color)
    }
}

private fun operationBadgeColor(
    label: OperationAccessLabel,
    semantic: com.example.ui.theme.SemanticColors,
): Color = when (label) {
    OperationAccessLabel.READ_ONLY -> semantic.info
    OperationAccessLabel.SETTINGS_ACCESS -> semantic.cyanAccent
    OperationAccessLabel.USER_ACTION_REQUIRED -> semantic.warning
    OperationAccessLabel.PERMISSION_REQUIRED -> semantic.serious
    OperationAccessLabel.ROOT_REQUIRED,
    OperationAccessLabel.NOT_SUPPORTED,
    -> semantic.unsupported
}
