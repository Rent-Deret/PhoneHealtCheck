package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.WarningCategory
import com.example.domain.model.WarningIconType
import com.example.domain.model.WarningInfo
import com.example.ui.theme.PhoneCareColors
import kotlinx.coroutines.delay

/**
 * Clickable contextual warning/information icon button with a guaranteed 48.dp touch target.
 * Displays its corresponding [FloatingWarningPopup] strictly on explicit user tap.
 */
@Composable
fun ContextualWarningIconButton(
    warning: WarningInfo,
    modifier: Modifier = Modifier,
) {
    var showPopup by remember(warning.id) { mutableStateOf(false) }
    val accent = warningAccentColor(warning.category)
    val icon = warningIconVector(warning.iconType)

    IconButton(
        onClick = { showPopup = true },
        modifier = modifier
            .semantics {
                contentDescription = "${warning.category.label}: ${warning.title}. Tap to view details."
            }
            .testTag("warning_icon_${warning.id}"),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }

    if (showPopup) {
        FloatingWarningPopup(
            warning = warning,
            onDismiss = { showPopup = false },
        )
    }
}

/**
 * Reusable responsive floating card popup for warnings, permissions, restrictions,
 * hardware limitations, safety notices, and contextual explanations.
 *
 * - Keeps underlying screen visible with a subtle semi-transparent scrim.
 * - Supports Android Back button, outside tap, top-right close icon, and bottom Close button.
 * - Blocks accidental clicks on underlying controls while open.
 * - Scrolls long messages internally and respects reduced-animation accessibility preferences.
 */
@Composable
fun FloatingWarningPopup(
    warning: WarningInfo,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    var visible by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
    }

    LaunchedEffect(isClosing) {
        if (isClosing) {
            if (!reduceMotion) delay(150L)
            onDismiss()
        }
    }

    val requestDismiss = {
        if (!isClosing) {
            visible = false
            isClosing = true
        }
    }

    val accent = warningAccentColor(warning.category)
    val icon = warningIconVector(warning.iconType)

    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Dismiss popup",
                    role = Role.Button,
                    onClick = requestDismiss,
                )
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            val enterSpec = if (reduceMotion) {
                fadeIn(tween(0))
            } else {
                fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180))
            }
            val exitSpec = if (reduceMotion) {
                fadeOut(tween(0))
            } else {
                fadeOut(tween(140)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140))
            }

            AnimatedVisibility(
                visible = visible,
                enter = enterSpec,
                exit = exitSpec,
            ) {
                Surface(
                    modifier = modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .heightIn(max = 520.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}, // Consume clicks inside card so outside scrim doesn't dismiss
                        )
                        .testTag("floating_warning_popup_${warning.id}"),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 8.dp,
                    shadowElevation = 14.dp,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Header: Category pill + Close button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = warning.category.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent,
                                    )
                                }
                            }

                            IconButton(
                                onClick = requestDismiss,
                                modifier = Modifier.testTag("warning_popup_close_icon"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close notice",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        // Scrollable content body
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = warning.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = warning.section,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = warning.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (!warning.additionalDetail.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = warning.additionalDetail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))

                        Button(
                            onClick = requestDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("warning_popup_close_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent.copy(alpha = 0.18f),
                                contentColor = accent,
                            ),
                        ) {
                            Text("Close", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun warningAccentColor(category: WarningCategory): Color {
    val semantic = PhoneCareColors.semantic
    return when (category) {
        WarningCategory.INFORMATION -> semantic.info
        WarningCategory.WARNING -> semantic.warning
        WarningCategory.RESTRICTION -> semantic.serious
        WarningCategory.PERMISSION -> semantic.cyanAccent
        WarningCategory.HARDWARE_LIMITATION -> semantic.warning
        WarningCategory.SAFETY_NOTICE -> semantic.healthy
    }
}

private fun warningIconVector(type: WarningIconType): ImageVector = when (type) {
    WarningIconType.INFO -> Icons.Outlined.Info
    WarningIconType.WARNING_TRIANGLE -> Icons.Rounded.WarningAmber
    WarningIconType.SHIELD -> Icons.Outlined.Shield
}
