package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppPreferences
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.SurfaceBlockStatus
import com.example.domain.model.SurfaceScanBlock
import com.example.domain.model.SurfaceScanMode
import com.example.domain.model.SurfaceScanRunState
import com.example.domain.model.SurfaceScanSession
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.ProgressMetricBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PhoneCareColors
import com.example.util.FormatUtils
import kotlin.math.floor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatterySurfaceScannerPanel(
    session: SurfaceScanSession,
    selectedBlockId: Int?,
    scanMessage: String?,
    availableObservations: Int,
    battery: BatteryTelemetry,
    preferences: AppPreferences,
    savedSessions: List<SurfaceScanSession>,
    onSelectMode: (SurfaceScanMode) -> Unit,
    onSelectGridSize: (Int, Int) -> Unit,
    onStartOrRestart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onSelectBlock: (Int?) -> Unit,
    onContinueSession: (SurfaceScanSession) -> Unit,
    onDeleteSession: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = PhoneCareColors.semantic
    val isScanning = session.runState == SurfaceScanRunState.SCANNING
    val isPaused = session.runState == SurfaceScanRunState.PAUSED
    val activeBlock = session.blocks.firstOrNull { it.status == SurfaceBlockStatus.SCANNING }
    val selectedBlock = session.blocks.firstOrNull { it.blockId == selectedBlockId }
        ?: activeBlock
        ?: session.blocks.firstOrNull { it.status != SurfaceBlockStatus.NOT_SCANNED }
        ?: session.blocks.firstOrNull()

    val statusColor: (SurfaceBlockStatus) -> Color = { status ->
        when (status) {
            SurfaceBlockStatus.NOT_SCANNED -> semantic.surfacePending
            SurfaceBlockStatus.SCANNING -> semantic.cyanAccent
            SurfaceBlockStatus.NORMAL -> semantic.healthy
            SurfaceBlockStatus.MINOR_ANOMALY -> semantic.minorAnomalyYellow
            SurfaceBlockStatus.SIGNIFICANT_ANOMALY -> semantic.serious
            SurfaceBlockStatus.SEVERE_ANOMALY -> semantic.critical
            SurfaceBlockStatus.INSUFFICIENT_DATA -> semantic.surfaceInsufficient
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Controls & Configuration Card
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GridView,
                        contentDescription = null,
                        tint = semantic.cyanAccent,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "HDD-Style Surface Map",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusPill(
                    text = session.runState.label,
                    color = when (session.runState) {
                        SurfaceScanRunState.SCANNING -> semantic.cyanAccent
                        SurfaceScanRunState.PAUSED -> semantic.warning
                        SurfaceScanRunState.COMPLETED -> semantic.healthy
                        SurfaceScanRunState.STOPPED -> semantic.serious
                        SurfaceScanRunState.IDLE -> semantic.unsupported
                    },
                )
            }

            Text(
                text = "${session.totalBlocks} virtual diagnostic sampling windows mapped across 0–100% SoC (not physical HDD sectors or individual cells). Real observations available: $availableObservations.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Grid density selector
            Text("Grid Density", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(12 to 12, 16 to 16, 20 to 20).forEach { (cols, rows) ->
                    val selected = session.cols == cols && session.rows == rows
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectGridSize(cols, rows) },
                        enabled = !isScanning,
                        label = { Text("${cols}×$rows (${cols * rows})") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("surface_grid_${cols}x$rows"),
                    )
                }
            }

            // Scan mode selector
            Text("Scan Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SurfaceScanMode.entries.forEach { mode ->
                    FilterChip(
                        selected = session.mode == mode,
                        onClick = { onSelectMode(mode) },
                        enabled = !isScanning,
                        label = { Text(mode.label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("surface_mode_${mode.name.lowercase()}"),
                    )
                }
            }
            Text(
                text = session.mode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Functional playback controls
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    isScanning -> {
                        Button(
                            onClick = onPause,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("surface_scan_pause_button"),
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pause")
                        }
                        OutlinedButton(
                            onClick = onStop,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("surface_scan_stop_button"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.critical),
                            border = BorderStroke(1.dp, semantic.critical.copy(alpha = 0.5f)),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Stop & Save")
                        }
                    }

                    isPaused -> {
                        Button(
                            onClick = onResume,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("surface_scan_resume_button"),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Resume")
                        }
                        OutlinedButton(
                            onClick = onStartOrRestart,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("surface_scan_restart_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restart")
                        }
                        OutlinedButton(
                            onClick = onStop,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("surface_scan_stop_button"),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Stop & Save")
                        }
                    }

                    else -> {
                        Button(
                            onClick = onStartOrRestart,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("surface_scan_start_button"),
                        ) {
                            Icon(
                                imageVector = if (session.completedBlocks > 0) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (session.completedBlocks > 0) "Restart Surface Scan" else "Start Surface Scan")
                        }
                    }
                }
            }

            if (!scanMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = scanMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }

        // Dense Interactive Surface Map Card
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Diagnostic Block Surface", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Tap any block to inspect",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SurfaceScannerCanvasGrid(
                session = session,
                selectedBlockId = selectedBlock?.blockId,
                onSelectBlock = { blockId -> onSelectBlock(blockId) },
                statusColor = statusColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally),
            )

            // Status Color Legend
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LegendSwatch("Normal", semantic.healthy)
                LegendSwatch("Minor", semantic.minorAnomalyYellow)
                LegendSwatch("Significant", semantic.serious)
                LegendSwatch("Severe", semantic.critical)
                LegendSwatch("Scanning", semantic.cyanAccent)
                LegendSwatch("Pending", semantic.surfacePending)
                LegendSwatch("Insufficient Data", semantic.surfaceInsufficient, striped = true)
            }
        }

        // Live Scan Progress Dashboard
        SectionCard {
            Text("Scan Progress Dashboard", style = MaterialTheme.typography.titleMedium)
            ProgressMetricBar(
                label = "Processed Blocks (${session.completedBlocks}/${session.totalBlocks})",
                valueText = "%.1f%%".format(session.scanPercent),
                progress = session.scanPercent / 100f,
                color = when {
                    session.severeBlocks > 0 -> semantic.critical
                    session.significantBlocks > 0 -> semantic.serious
                    isScanning -> semantic.cyanAccent
                    else -> semantic.healthy
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Two-column compact counter grid
            SurfaceStatRow("Total Blocks", "${session.totalBlocks}", "Completed", "${session.completedBlocks}")
            SurfaceStatRow(
                "Scanning Block",
                activeBlock?.let { "#${it.blockId} (R${it.row + 1}C${it.col + 1})" } ?: "—",
                "Pending",
                "${session.pendingBlocks}",
            )
            SurfaceStatRow(
                "Normal",
                "${session.normalBlocks}",
                "Minor / Warning",
                "${session.minorBlocks}",
                leftColor = semantic.healthy,
                rightColor = semantic.minorAnomalyYellow,
            )
            SurfaceStatRow(
                "Significant",
                "${session.significantBlocks}",
                "Severe Anomaly",
                "${session.severeBlocks}",
                leftColor = semantic.serious,
                rightColor = semantic.critical,
            )
            SurfaceStatRow(
                "Insufficient Data",
                "${session.insufficientBlocks}",
                "Elapsed Time",
                formatElapsedDuration(session.elapsedMs),
                leftColor = semantic.surfaceInsufficient,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MetricReadoutRow(
                label = "Live Battery Voltage",
                value = battery.voltageMv?.let { "$it mV" } ?: "Unavailable",
            )
            MetricReadoutRow(
                label = "Live Current Flow",
                value = FormatUtils.formatCurrentMa(battery.currentNowMa),
                valueColor = if (battery.currentNowMa != null) semantic.cyanAccent else semantic.unsupported,
            )
            MetricReadoutRow(
                label = "Live Battery Temp",
                value = FormatUtils.formatTemperature(battery.temperatureC, preferences.tempUnit),
            )
            if (session.summary.isNotBlank()) {
                Text(
                    text = session.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Selected Block Inspection Panel
        if (selectedBlock != null) {
            SurfaceBlockInspectionCard(
                block = selectedBlock,
                tempUnit = preferences.tempUnit,
                statusColor = statusColor(selectedBlock.status),
            )
        }

        // Saved Surface Scan Sessions (for pause/resume/continue across restarts)
        if (savedSessions.isNotEmpty()) {
            SectionCard {
                Text("Saved Surface Scans", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Continue a previous scan session or review saved results locally.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                savedSessions.take(8).forEachIndexed { idx, saved ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${saved.mode.label} · ${saved.cols}×${saved.rows} (${saved.completedBlocks}/${saved.totalBlocks})",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = FormatUtils.formatTimestamp(saved.updatedAtMs.takeIf { it > 0L } ?: saved.startedAtMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { onContinueSession(saved) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("surface_continue_${saved.id}"),
                                ) {
                                    Text(if (saved.currentBlockIndex < saved.totalBlocks) "Continue" else "Open")
                                }
                                IconButton(
                                    onClick = { onDeleteSession(saved.id) },
                                    modifier = Modifier.testTag("surface_delete_${saved.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Delete saved surface scan",
                                        tint = semantic.critical,
                                    )
                                }
                            }
                        }
                        if (saved.summary.isNotBlank()) {
                            Text(
                                text = saved.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SurfaceScannerCanvasGrid(
    session: SurfaceScanSession,
    selectedBlockId: Int?,
    onSelectBlock: (Int) -> Unit,
    statusColor: (SurfaceBlockStatus) -> Color,
    modifier: Modifier = Modifier,
) {
    val gridBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val stripeTint = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.55f)
    val selectionBorder = MaterialTheme.colorScheme.onSurface
    val pulseTransition = rememberInfiniteTransition(label = "surface_scan_cursor")
    val cursorPulse by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "surface_cursor_alpha",
    )

    val cols = session.cols.coerceAtLeast(1)
    val rows = session.rows.coerceAtLeast(1)
    val blocks = session.blocks

    // Resolve color map in Composable scope before entering DrawScope
    val resolvedColors = SurfaceBlockStatus.entries.associateWith { statusColor(it) }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val boardWidth = if (maxWidth > 380.dp) 380.dp else maxWidth
        Box(
            modifier = Modifier
                .widthIn(max = boardWidth)
                .fillMaxWidth()
                .aspectRatio(cols.toFloat() / rows.toFloat())
                .clip(RoundedCornerShape(12.dp))
                .background(gridBg)
                .padding(4.dp)
                .semantics {
                    contentDescription = "Battery surface scanner grid with ${session.cols} by ${session.rows} virtual blocks"
                }
                .testTag("surface_scanner_grid_canvas"),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(cols, rows, blocks.size) {
                        detectTapGestures { offset ->
                            val cellW = size.width.toFloat() / cols
                            val cellH = size.height.toFloat() / rows
                            val tappedCol = floor(offset.x / cellW).toInt().coerceIn(0, cols - 1)
                            val tappedRow = floor(offset.y / cellH).toInt().coerceIn(0, rows - 1)
                            val index = tappedRow * cols + tappedCol
                            blocks.getOrNull(index)?.let { onSelectBlock(it.blockId) }
                        }
                    },
            ) {
                val cellW = size.width / cols
                val cellH = size.height / rows
                val gap = (minOf(cellW, cellH) * 0.12f).coerceIn(1f, 3f)
                val drawW = (cellW - gap).coerceAtLeast(1f)
                val drawH = (cellH - gap).coerceAtLeast(1f)
                val radius = CornerRadius(minOf(drawW, drawH) * 0.14f)

                for (i in blocks.indices) {
                    val block = blocks[i]
                    val x = block.col * cellW + gap / 2f
                    val y = block.row * cellH + gap / 2f
                    val baseColor = resolvedColors[block.status] ?: Color.Gray
                    val fillColor = if (block.status == SurfaceBlockStatus.SCANNING) {
                        baseColor.copy(alpha = cursorPulse)
                    } else {
                        baseColor
                    }

                    drawRoundRect(
                        color = fillColor,
                        topLeft = Offset(x, y),
                        size = Size(drawW, drawH),
                        cornerRadius = radius,
                    )

                    // Diagonal hatch pattern for Insufficient Data (distinguishable even for colorblind users)
                    if (block.status == SurfaceBlockStatus.INSUFFICIENT_DATA) {
                        clipRect(left = x, top = y, right = x + drawW, bottom = y + drawH) {
                            val step = (drawW * 0.48f).coerceAtLeast(4f)
                            var offsetX = -drawH
                            while (offsetX < drawW + drawH) {
                                drawLine(
                                    color = stripeTint,
                                    start = Offset(x + offsetX, y + drawH),
                                    end = Offset(x + offsetX + drawH, y),
                                    strokeWidth = 1.2f,
                                )
                                offsetX += step
                            }
                        }
                    }

                    // Active scanning highlight frame
                    if (block.status == SurfaceBlockStatus.SCANNING) {
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(x - 0.5f, y - 0.5f),
                            size = Size(drawW + 1f, drawH + 1f),
                            cornerRadius = radius,
                            style = Stroke(width = 1.8f),
                        )
                    }

                    // Selected block crisp border
                    if (block.blockId == selectedBlockId) {
                        drawRoundRect(
                            color = selectionBorder,
                            topLeft = Offset(x - 1f, y - 1f),
                            size = Size(drawW + 2f, drawH + 2f),
                            cornerRadius = radius,
                            style = Stroke(width = 2.4f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendSwatch(
    label: String,
    color: Color,
    striped: Boolean = false,
) {
    val stripeTint = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Canvas(
            modifier = Modifier
                .size(12.dp)
                .clip(RoundedCornerShape(3.dp)),
        ) {
            drawRect(color = color, size = size)
            if (striped) {
                clipRect(0f, 0f, size.width, size.height) {
                    drawLine(stripeTint, Offset(0f, size.height), Offset(size.width, 0f), strokeWidth = 2f)
                    drawLine(stripeTint, Offset(-size.width / 2f, size.height), Offset(size.width / 2f, 0f), strokeWidth = 2f)
                    drawLine(stripeTint, Offset(size.width / 2f, size.height), Offset(size.width * 1.5f, 0f), strokeWidth = 2f)
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SurfaceStatRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String,
    leftColor: Color = MaterialTheme.colorScheme.onSurface,
    rightColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = leftLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = leftValue,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = leftColor,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = rightValue,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = rightColor,
            )
        }
    }
}

@Composable
private fun SurfaceBlockInspectionCard(
    block: SurfaceScanBlock,
    tempUnit: com.example.domain.model.TempUnit,
    statusColor: Color,
) {
    SectionCard(borderColor = statusColor.copy(alpha = 0.65f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Block #${block.blockId}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Row ${block.row + 1}, Col ${block.col + 1} · SoC ${block.socRangeLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(text = block.status.label, color = statusColor)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        MetricReadoutRow("Observations", "${block.observationCount}")
        MetricReadoutRow(
            "Voltage (Avg / Range)",
            if (block.avgVoltageMv != null) {
                "${block.avgVoltageMv} mV (${block.minVoltageMv ?: "—"}–${block.maxVoltageMv ?: "—"})"
            } else "Unavailable",
        )
        MetricReadoutRow(
            "Voltage Fluctuation",
            block.voltageSpreadMv?.let { "$it mV spread" } ?: "Unavailable",
        )
        MetricReadoutRow(
            "Avg Current",
            FormatUtils.formatCurrentMa(block.avgCurrentMa),
        )
        MetricReadoutRow(
            "Temperature Range",
            if (block.tempMinC != null && block.tempMaxC != null) {
                "${FormatUtils.formatTemperature(block.tempMinC, tempUnit)} – ${FormatUtils.formatTemperature(block.tempMaxC, tempUnit)}"
            } else "Unavailable",
        )
        MetricReadoutRow("Charge Interruptions", "${block.chargingInterruptions}")
        block.chargeCounterDeltaMah?.let {
            MetricReadoutRow("Charge Counter Δ", "$it mAh")
        }
        MetricReadoutRow("Anomaly Severity", block.severity.label)
        MetricReadoutRow("Measurement Confidence", block.confidence.label)

        if (block.findings.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text("Diagnostic Findings", style = MaterialTheme.typography.titleSmall)
            block.findings.forEach { finding ->
                Text(
                    text = "• $finding",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatElapsedDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) "%d:%02d:%02d".format(hrs, mins, secs) else "%02d:%02d".format(mins, secs)
}
