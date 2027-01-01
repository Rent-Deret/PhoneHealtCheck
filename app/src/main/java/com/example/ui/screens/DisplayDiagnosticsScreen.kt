package com.example.ui.screens

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.engine.DeviceCompatibilityLayer
import com.example.domain.model.WarningRegistry
import com.example.ui.PhoneCareUiState
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.MetricReadoutRow
import com.example.ui.components.SectionCard
import com.example.ui.theme.PhoneCareColors
import kotlin.math.roundToInt

private data class DisplayPattern(val name: String, val color: Color?, val isGrayscale: Boolean = false)

private val displayPatterns = listOf(
    DisplayPattern("Red", Color.Red),
    DisplayPattern("Green", Color.Green),
    DisplayPattern("Blue", Color.Blue),
    DisplayPattern("White", Color.White),
    DisplayPattern("Black", Color.Black),
    DisplayPattern("Yellow", Color.Yellow),
    DisplayPattern("Cyan", Color.Cyan),
    DisplayPattern("Magenta", Color.Magenta),
    DisplayPattern("Grayscale Ramp", null, isGrayscale = true),
)

@Composable
fun DisplayDiagnosticsScreen(
    state: PhoneCareUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = PhoneCareColors.semantic
    var activePatternIndex by remember { mutableStateOf<Int?>(null) }
    var showMultiTouch by remember { mutableStateOf(false) }

    if (activePatternIndex != null) {
        val idx = activePatternIndex!!
        val pattern = displayPatterns[idx]
        BackHandler { activePatternIndex = null }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (pattern.isGrayscale) {
                        Brush.horizontalGradient(listOf(Color.Black, Color.Gray, Color.White))
                    } else {
                        Brush.verticalGradient(listOf(pattern.color ?: Color.Black, pattern.color ?: Color.Black))
                    },
                )
                .clickable {
                    activePatternIndex = if (idx < displayPatterns.lastIndex) idx + 1 else null
                },
        ) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 42.dp),
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.65f),
            ) {
                Text(
                    text = "${pattern.name} (${idx + 1}/${displayPatterns.size}) · Tap for next · Back to exit",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
        return
    }

    if (showMultiTouch) {
        var touchPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
        var maxTouches by remember { mutableIntStateOf(0) }
        BackHandler { showMultiTouch = false }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val active = event.changes.filter { it.pressed }.map { it.position }
                            touchPoints = active
                            if (active.size > maxTouches) maxTouches = active.size
                        }
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                touchPoints.forEach { pt ->
                    drawLine(
                        color = semantic.cyanAccent.copy(alpha = 0.45f),
                        start = Offset(pt.x, 0f),
                        end = Offset(pt.x, size.height),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                    drawLine(
                        color = semantic.cyanAccent.copy(alpha = 0.45f),
                        start = Offset(0f, pt.y),
                        end = Offset(size.width, pt.y),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                    drawCircle(color = semantic.cyanAccent.copy(alpha = 0.25f), radius = 38.dp.toPx(), center = pt)
                    drawCircle(
                        color = semantic.healthy,
                        radius = 22.dp.toPx(),
                        center = pt,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 36.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Multi-Touch Test Canvas", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Active points: ${touchPoints.size} · Peak detected: $maxTouches",
                    style = MaterialTheme.typography.labelMedium,
                    color = semantic.cyanAccent,
                )
                OutlinedButton(
                    onClick = { showMultiTouch = false },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("Done")
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionCard {
                Text("Display Properties", style = MaterialTheme.typography.titleMedium)
                state.deviceSpec?.let { spec ->
                    MetricReadoutRow("Resolution", spec.displayResolution)
                    MetricReadoutRow("Active Refresh Rate", "${spec.refreshRateHz.roundToInt()} Hz")
                    MetricReadoutRow(
                        "Supported Modes",
                        spec.supportedRefreshRates.joinToString(", ") { "${it.roundToInt()} Hz" },
                    )
                    MetricReadoutRow("Pixel Density", "${spec.screenDensityDpi} dpi")
                }
            }
        }

        item {
            SectionCard {
                Text("Dead / Stuck Pixel & Uniformity Patterns", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Inspect the screen closely for black dots (dead pixels), bright colored dots (stuck pixels), tint shifts, or backlight bleed across solid full-screen patterns.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { activePatternIndex = 0 },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("start_color_sequence_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Start Full-Screen Sequence")
                }

                displayPatterns.chunked(3).forEachIndexed { rowIdx, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEachIndexed { colIdx, pattern ->
                            val patternIdx = rowIdx * 3 + colIdx
                            Surface(
                                onClick = { activePatternIndex = patternIdx },
                                modifier = Modifier.weight(1f).height(52.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(
                                                if (pattern.isGrayscale) {
                                                    Brush.horizontalGradient(listOf(Color.Black, Color.White))
                                                } else {
                                                    Brush.verticalGradient(listOf(pattern.color ?: Color.Gray, pattern.color ?: Color.Gray))
                                                },
                                            ),
                                    )
                                    Text(
                                        text = pattern.name.substringBefore(" "),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard {
                Text("Touchscreen Multi-Touch Test", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Place multiple fingers on the canvas to verify multi-touch tracking and responsiveness across all edges.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { showMultiTouch = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_multitouch_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Open Multi-Touch Canvas")
                }
            }
        }

        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Color Profile Guidance", style = MaterialTheme.typography.titleMedium)
                    ContextualWarningIconButton(warning = WarningRegistry.displayColorCalibration)
                }
                Text(
                    text = state.oemProfile?.displayCalibrationNote ?: "Adjust display color mode in Android Display Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { DeviceCompatibilityLayer.openSettingsSafely(context, Settings.ACTION_DISPLAY_SETTINGS) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Open Display Settings")
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
