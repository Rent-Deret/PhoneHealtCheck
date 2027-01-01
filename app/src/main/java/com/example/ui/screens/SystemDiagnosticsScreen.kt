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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.engine.DeviceCompatibilityLayer
import com.example.domain.model.WarningRegistry
import com.example.ui.PhoneCareUiState
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.DataSourceBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.severityColor

@Composable
fun SystemDiagnosticsScreen(
    state: PhoneCareUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "System Health Checks",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                ContextualWarningIconButton(warning = WarningRegistry.systemDriverKernel)
            }
        }

        items(state.systemChecks, key = { it.id }) { check ->
            val color = severityColor(check.status)
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(check.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusPill(text = check.status.label, color = color)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(check.valueText, style = MaterialTheme.typography.labelMedium, color = color)
                    DataSourceBadge(source = check.sourceType)
                }
                Text(check.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Recommended: ${check.recommendation}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                if (check.settingsAction != null) {
                    OutlinedButton(
                        onClick = { DeviceCompatibilityLayer.openSettingsSafely(context, check.settingsAction) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Open Relevant Settings")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
