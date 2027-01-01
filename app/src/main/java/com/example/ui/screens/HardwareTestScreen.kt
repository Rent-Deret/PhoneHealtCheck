package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.HardwareTestResult
import com.example.domain.model.WarningRegistry
import com.example.ui.PhoneCareUiState
import com.example.ui.components.ContextualWarningIconButton
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.navigation.AppDestination
import com.example.ui.theme.PhoneCareColors

@Composable
fun HardwareTestScreen(
    state: PhoneCareUiState,
    onToggleFlashlight: () -> Unit,
    onTestVibration: () -> Unit,
    onTestAudio: (Boolean) -> Unit,
    onStartMic: () -> Unit,
    onStopMic: () -> Unit,
    onMarkResult: (String, HardwareTestResult) -> Unit,
    onNavigate: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = PhoneCareColors.semantic

    var activeCameraLens by remember { mutableStateOf<Int?>(null) }
    var pendingCameraLens by remember { mutableStateOf<Int?>(null) }
    var permissionNotice by remember { mutableStateOf<String?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            activeCameraLens = pendingCameraLens
            permissionNotice = null
        } else {
            permissionNotice = "Camera permission is required only to display the live hardware camera test preview."
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onStartMic()
            permissionNotice = null
        } else {
            permissionNotice = "Microphone permission is required only to measure real-time acoustic level (dB)."
        }
    }

    if (activeCameraLens != null) {
        val isFront = activeCameraLens == CameraSelector.LENS_FACING_FRONT
        BackHandler { activeCameraLens = null }
        CameraPreviewTestOverlay(
            lensFacing = activeCameraLens!!,
            label = if (isFront) "Front Camera Preview" else "Rear Camera Preview",
            onClose = { passed ->
                onMarkResult(
                    if (isFront) "front_camera" else "rear_camera",
                    if (passed) HardwareTestResult.PASSED else HardwareTestResult.ISSUE,
                )
                activeCameraLens = null
            },
        )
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Hardware Checks",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                ContextualWarningIconButton(warning = WarningRegistry.hardwareTestPermissions)
            }
        }

        if (permissionNotice != null) {
            item {
                SectionCard(containerColor = semantic.warning.copy(alpha = 0.12f)) {
                    Text(permissionNotice!!, style = MaterialTheme.typography.bodySmall, color = semantic.warning)
                }
            }
        }

        if (state.lastHardwareFeedback != null) {
            item {
                SectionCard(containerColor = semantic.cyanAccent.copy(alpha = 0.10f)) {
                    Text(state.lastHardwareFeedback, style = MaterialTheme.typography.bodySmall, color = semantic.cyanAccent)
                }
            }
        }

        if (state.isMicTesting) {
            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Live Microphone Level", style = MaterialTheme.typography.titleMedium)
                        StatusPill(text = "${state.micLevelDb.toInt()} dB", color = semantic.healthy)
                    }
                    LinearProgressIndicator(
                        progress = { (state.micLevelDb / 96f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                    )
                    OutlinedButton(
                        onClick = onStopMic,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Stop Microphone Test")
                    }
                }
            }
        }

        if (state.lastPhysicalKeyPressed != null) {
            item {
                SectionCard {
                    Text(
                        text = "Last physical button pressed: ${state.lastPhysicalKeyPressed}",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.healthy,
                    )
                }
            }
        }

        items(state.hardwareTests, key = { it.id }) { test ->
            val pillColor = when (test.result) {
                HardwareTestResult.PASSED -> semantic.healthy
                HardwareTestResult.ISSUE -> semantic.warning
                HardwareTestResult.UNSUPPORTED -> semantic.unsupported
                HardwareTestResult.UNTESTED -> MaterialTheme.colorScheme.primary
            }

            SectionCard(modifier = Modifier.testTag("hw_test_${test.id}")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(test.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusPill(text = test.result.label, color = pillColor)
                }
                Text(test.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (test.isAvailable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                when (test.id) {
                                    "rear_camera" -> {
                                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                        if (granted) activeCameraLens = CameraSelector.LENS_FACING_BACK
                                        else {
                                            pendingCameraLens = CameraSelector.LENS_FACING_BACK
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    }
                                    "front_camera" -> {
                                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                        if (granted) activeCameraLens = CameraSelector.LENS_FACING_FRONT
                                        else {
                                            pendingCameraLens = CameraSelector.LENS_FACING_FRONT
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    }
                                    "flashlight" -> onToggleFlashlight()
                                    "microphone" -> {
                                        if (state.isMicTesting) {
                                            onStopMic()
                                        } else {
                                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                            if (granted) onStartMic()
                                            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                    "speaker" -> onTestAudio(false)
                                    "earpiece" -> onTestAudio(true)
                                    "vibration" -> onTestVibration()
                                    "touchscreen" -> onNavigate(AppDestination.DISPLAY_DIAGNOSTICS)
                                    "proximity", "light" -> onNavigate(AppDestination.SENSOR_TEST)
                                    else -> onMarkResult(test.id, HardwareTestResult.PASSED)
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            val actionLabel = when {
                                test.id == "flashlight" && state.isFlashlightOn -> "Turn Off"
                                test.id == "flashlight" -> "Toggle Torch"
                                test.id == "microphone" && state.isMicTesting -> "Stop Mic"
                                test.id == "touchscreen" -> "Open Test"
                                test.id == "proximity" || test.id == "light" -> "Open Sensor"
                                test.id == "fingerprint" -> "Re-check"
                                test.id == "buttons" -> "Press Vol Key"
                                else -> "Run Test"
                            }
                            Text(actionLabel, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = { onMarkResult(test.id, HardwareTestResult.PASSED) },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Pass")
                        }
                        OutlinedButton(
                            onClick = { onMarkResult(test.id, HardwareTestResult.ISSUE) },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Issue")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun CameraPreviewTestOverlay(
    lensFacing: Int,
    label: String,
    onClose: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }

    DisposableEffect(lensFacing) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var boundProvider: ProcessCameraProvider? = null
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                boundProvider = provider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview)
            }
        }, executor)
        onDispose {
            runCatching { boundProvider?.unbindAll() }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onClose(true) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Looks Good (Pass)") }
                    Button(
                        onClick = { onClose(false) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Text("Issue") }
                }
            }
        }
    }
}
