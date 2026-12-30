package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.engine.DeviceCompatibilityLayer
import com.example.domain.model.RepairRecommendation
import com.example.ui.PhoneCareUiState
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.severityColor

@Composable
fun RepairAssistantScreen(
    state: PhoneCareUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var pendingConfirmation by remember { mutableStateOf<RepairRecommendation?>(null) }

    pendingConfirmation?.let { rec ->
        AlertDialog(
            onDismissRequest = { pendingConfirmation = null },
            title = { Text("Open Android Settings?") },
            text = {
                Text(
                    "PhoneCareCheck never removes files or modifies system settings automatically. You'll review and control any changes yourself inside Android Settings.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    DeviceCompatibilityLayer.openSettingsSafely(context, rec.settingsAction)
                    pendingConfirmation = null
                }) { Text("Continue") }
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
        item {
            DisclaimerBanner(text = stringResource(R.string.msg_driver_disclaimer))
        }

        items(state.repairRecommendations, key = { it.id }) { rec ->
            val color = severityColor(rec.severity)
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(rec.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusPill(text = rec.category, color = color)
                }
                Text(rec.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                rec.steps.forEachIndexed { idx, step ->
                    Text(
                        text = "${idx + 1}. $step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (rec.settingsAction != null && rec.settingsLabel != null) {
                    OutlinedButton(
                        onClick = {
                            if (rec.requiresUserConfirmation) pendingConfirmation = rec
                            else DeviceCompatibilityLayer.openSettingsSafely(context, rec.settingsAction)
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(rec.settingsLabel)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
