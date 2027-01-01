package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Cached
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.CleanupSafetyTier
import com.example.domain.model.SmartCleanerUiState
import com.example.domain.model.SmartScanCategory
import com.example.domain.model.SmartScanEntry
import com.example.domain.model.SmartScanStage
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils

@Composable
fun SmartCleanerScreen(
    state: SmartCleanerUiState,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onPickSafFolder: () -> Unit,
    onClearSafFolder: () -> Unit,
    onToggleEntry: (String) -> Unit,
    onSelectAllSafe: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenCleanupPreview: () -> Unit,
    onDismissCleanupPreview: () -> Unit,
    onConfirmCleanup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = PhoneCareColors.semantic
    val result = state.result
    val selectedEntries = remember(result, state.selectedIds) {
        result?.entries?.filter { it.id in state.selectedIds && it.canDelete }.orEmpty()
    }
    val selectedTotalBytes = remember(selectedEntries) {
        selectedEntries.distinctBy { it.pathOrUri }.sumOf { it.sizeBytes }
    }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("smart_cleaner_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Optional SAF folder access bar (zero broad storage permissions)
            item(key = "saf_folder_card") {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = semantic.cyanAccent,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Scan Scope", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (state.safFolderLabel != null) {
                                        "App cache + ${state.safFolderLabel} (SAF)"
                                    } else {
                                        "App-owned directories only"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (state.safTreeUri != null) {
                            IconButton(
                                onClick = onClearSafFolder,
                                enabled = !state.isScanning && !state.isDeleting,
                                modifier = Modifier.testTag("smart_cleaner_clear_saf_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove granted folder",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onPickSafFolder,
                            enabled = !state.isScanning && !state.isDeleting,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("smart_cleaner_pick_saf_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = if (state.safTreeUri != null) "Change" else "Add Folder",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    Text(
                        text = "Non-root Scoped Storage blocks other apps' private cache. Optionally grant a folder via Android SAF to detect duplicates, large files, APKs, and temp files inside it.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Cleanup outcome banner
            state.lastCleanupResult?.let { cleanup ->
                item(key = "cleanup_result_banner") {
                    SectionCard(
                        borderColor = if (cleanup.failedCount == 0) semantic.healthy.copy(alpha = 0.6f)
                        else semantic.warning.copy(alpha = 0.6f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (cleanup.failedCount == 0) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = if (cleanup.failedCount == 0) semantic.healthy else semantic.warning,
                                modifier = Modifier.size(20.dp),
                            )
                            Text("Cleanup Summary", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "Removed ${cleanup.deletedCount} item(s) · Freed ${FormatUtils.formatBytes(cleanup.freedBytes)}" +
                                if (cleanup.failedCount > 0) " · ${cleanup.failedCount} failed" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        cleanup.failureReasons.forEach { reason ->
                            Text(
                                text = "• $reason",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.warning,
                            )
                        }
                    }
                }
            }

            // Error notice
            state.errorMessage?.let { err ->
                item(key = "smart_cleaner_error") {
                    SectionCard(borderColor = semantic.critical.copy(alpha = 0.6f)) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = semantic.critical)
                    }
                }
            }

            // Active Scanning Progress Card (8 real stages + cancel button)
            if (state.isScanning) {
                item(key = "scanning_progress_card") {
                    SectionCard(borderColor = semantic.cyanAccent.copy(alpha = 0.55f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = semantic.cyanAccent,
                                )
                                Text(
                                    text = "Step ${state.stage.stepNumber}/8 · ${state.stage.label}",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { state.progressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = semantic.cyanAccent,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ScannerMetricMini(
                                label = "Inspected",
                                value = "${state.inspectedFileCount} files",
                                modifier = Modifier.weight(1f),
                            )
                            ScannerMetricMini(
                                label = "Safe Junk Found",
                                value = FormatUtils.formatBytes(state.potentialJunkBytes),
                                accent = semantic.cyanAccent,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SmartScanStage.entries.forEach { step ->
                                val done = step.stepNumber < state.stage.stepNumber
                                val active = step == state.stage
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = when {
                                            done -> semantic.healthy
                                            active -> semantic.cyanAccent
                                            else -> MaterialTheme.colorScheme.outline
                                        },
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "${step.stepNumber}. ${step.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = when {
                                            done -> MaterialTheme.colorScheme.onSurface
                                            active -> semantic.cyanAccent
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onCancelScan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("smart_cleaner_cancel_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Cancel Scan")
                        }
                    }
                }
            } else if (result == null) {
                // Initial / Idle prompt card
                item(key = "idle_scan_card") {
                    SectionCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CleaningServices,
                                contentDescription = null,
                                tint = semantic.cyanAccent,
                                modifier = Modifier.size(28.dp),
                            )
                            Column {
                                Text("Smart Storage Cleaner", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Scan junk files and analyze accessible storage safely.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Button(
                            onClick = onStartScan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("smart_cleaner_start_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = semantic.cyanAccent,
                                contentColor = Color(0xFF00252A),
                            ),
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Start Smart Scan", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            } else {
                // Results summary card
                item(key = "results_summary_card") {
                    SectionCard(borderColor = semantic.cyanAccent.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (result.wasCancelled) "Scan Cancelled" else "Scan Complete",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${result.inspectedFileCount} file(s) inspected" +
                                        if (result.skippedInaccessibleCount > 0) " · ${result.skippedInaccessibleCount} restricted" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = onStartScan,
                                enabled = !state.isDeleting,
                                modifier = Modifier.testTag("smart_cleaner_rescan_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Rescan storage",
                                    tint = semantic.cyanAccent,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ScannerMetricMini(
                                label = "Safe Cleanup",
                                value = FormatUtils.formatBytes(result.potentialSafeBytes),
                                accent = semantic.healthy,
                                modifier = Modifier.weight(1f),
                            )
                            ScannerMetricMini(
                                label = "Total Found",
                                value = FormatUtils.formatBytes(result.totalFoundBytes),
                                accent = semantic.info,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onSelectAllSafe,
                                enabled = result.entries.any { it.canDelete && it.safetyTier == CleanupSafetyTier.SAFE_CLEANUP },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("smart_cleaner_select_safe_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Select Safe", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onClearSelection,
                                enabled = state.selectedIds.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("smart_cleaner_clear_selection_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Clear", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }

                // Categorized results
                items(
                    items = result.categorySummaries,
                    key = { it.category.name },
                ) { summary ->
                    val categoryItems = remember(result, summary.category) {
                        result.entries.filter { it.category == summary.category }
                    }
                    SmartScanCategoryCard(
                        category = summary.category,
                        items = categoryItems,
                        totalSizeBytes = summary.totalSizeBytes,
                        selectedIds = state.selectedIds,
                        onToggleEntry = onToggleEntry,
                    )
                }

                // Protection & limitations footer
                item(key = "limitations_footer") {
                    SectionCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = semantic.healthy,
                                modifier = Modifier.size(18.dp),
                            )
                            Text("Protection & Limitations", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "Never automatically deletes photos, videos, personal documents, user downloads, messaging media, databases, backups, or Android system files.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        result.limitationNotes.forEach { note ->
                            Text(
                                text = "• $note",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        // Bottom cleanup preview action bar when items are selected
        if (selectedEntries.isNotEmpty() && !state.isScanning) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = 3.dp,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedEntries.size} selected",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = FormatUtils.formatBytes(selectedTotalBytes),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = semantic.cyanAccent,
                        )
                    }
                    Button(
                        onClick = onOpenCleanupPreview,
                        enabled = !state.isDeleting,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("smart_cleaner_preview_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        if (state.isDeleting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Deleting…")
                        } else {
                            Text("Review & Clean")
                        }
                    }
                }
            }
        }
    }

    // Explicit Cleanup Preview & Confirmation Dialog
    if (state.showCleanupPreview && selectedEntries.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = onDismissCleanupPreview,
            title = { Text("Confirm Cleanup (${selectedEntries.size} item(s))") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Combined size: ${FormatUtils.formatBytes(selectedTotalBytes)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = semantic.cyanAccent,
                    )
                    Text(
                        text = "Android File/SAF deletion is permanent and cannot be undone. Only the explicitly selected items below will be deleted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        selectedEntries.take(12).forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (entry.isDirectory) "Folder" else FormatUtils.formatBytes(entry.sizeBytes),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (selectedEntries.size > 12) {
                            Text(
                                text = "…and ${selectedEntries.size - 12} more selected item(s).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmCleanup,
                    modifier = Modifier.testTag("smart_cleaner_confirm_delete_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = semantic.critical),
                ) {
                    Text("Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCleanupPreview) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SmartScanCategoryCard(
    category: SmartScanCategory,
    items: List<SmartScanEntry>,
    totalSizeBytes: Long,
    selectedIds: Set<String>,
    onToggleEntry: (String) -> Unit,
) {
    val semantic = PhoneCareColors.semantic
    var expanded by rememberSaveable(category.name) {
        mutableStateOf(
            items.isNotEmpty() &&
                (category == SmartScanCategory.JUNK_FILES || category == SmartScanCategory.ACCESSIBLE_CACHE),
        )
    }
    val tierColor = when (category.defaultSafetyTier) {
        CleanupSafetyTier.SAFE_CLEANUP -> semantic.healthy
        CleanupSafetyTier.MANUAL_CONFIRMATION -> semantic.warning
        CleanupSafetyTier.INFORMATIONAL -> semantic.info
    }

    SectionCard(modifier = Modifier.testTag("smart_cat_${category.name.lowercase()}")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = items.isNotEmpty()) { expanded = !expanded }
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = categoryIcon(category),
                    contentDescription = null,
                    tint = if (items.isEmpty()) semantic.unsupported else tierColor,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(category.title, style = MaterialTheme.typography.titleSmall)
                        StatusPill(text = category.defaultSafetyTier.label, color = tierColor)
                    }
                    Text(
                        text = if (items.isEmpty()) "0 items found"
                        else "${items.size} item(s) · ${if (category == SmartScanCategory.EMPTY_DIRECTORIES) "0 B" else FormatUtils.formatBytes(totalSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (items.isNotEmpty()) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse ${category.title}" else "Expand ${category.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        AnimatedVisibility(
            visible = expanded && items.isNotEmpty(),
            enter = expandVertically(spring(stiffness = 320f)) + fadeIn(),
            exit = shrinkVertically(spring(stiffness = 320f)) + fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = category.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                items.forEach { entry ->
                    val checked = entry.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = entry.canDelete) { onToggleEntry(entry.id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (entry.canDelete) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleEntry(entry.id) },
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Protected item",
                                tint = semantic.unsupported,
                                modifier = Modifier.padding(horizontal = 12.dp).size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append(entry.locationLabel)
                                    if (entry.fileTypeLabel.isNotBlank()) append(" · ${entry.fileTypeLabel}")
                                    if (entry.lastModifiedMs > 0L) append(" · ${FormatUtils.formatTimestamp(entry.lastModifiedMs)}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = entry.reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = if (entry.isDirectory) "Dir" else FormatUtils.formatBytes(entry.sizeBytes),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerMetricMini(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.onSurface,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun categoryIcon(category: SmartScanCategory): ImageVector = when (category) {
    SmartScanCategory.JUNK_FILES -> Icons.Outlined.DeleteOutline
    SmartScanCategory.ACCESSIBLE_CACHE -> Icons.Outlined.Cached
    SmartScanCategory.DUPLICATE_CANDIDATES -> Icons.Outlined.FileCopy
    SmartScanCategory.LARGE_FILES -> Icons.Outlined.InsertDriveFile
    SmartScanCategory.APK_FILES -> Icons.Outlined.Android
    SmartScanCategory.EMPTY_DIRECTORIES -> Icons.Outlined.FolderOpen
}
