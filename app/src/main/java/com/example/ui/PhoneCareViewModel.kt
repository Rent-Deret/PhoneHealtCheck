package com.example.ui

import android.app.Application
import android.hardware.Sensor
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.AppPreferences
import com.example.data.local.BatteryHistoryEntity
import com.example.data.local.ThermalHistoryEntity
import com.example.domain.engine.DeviceCompatibilityLayer
import com.example.domain.engine.DiagnosticCoreEngine
import com.example.domain.model.BatteryCalibrationAnalysis
import com.example.domain.model.BatterySamplePoint
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DeviceSpecInfo
import com.example.domain.model.FullDiagnosticReport
import com.example.domain.model.HardwareTestItem
import com.example.domain.model.HardwareTestResult
import com.example.domain.model.OemProfile
import com.example.domain.model.RepairRecommendation
import com.example.domain.model.SensorLiveReading
import com.example.domain.model.SensorSummary
import com.example.domain.model.StorageBenchmarkResult
import com.example.domain.model.StorageMetrics
import com.example.domain.model.SystemCheckItem
import com.example.domain.model.TempUnit
import com.example.domain.model.ThemeMode
import com.example.domain.model.ThermalTelemetry
import com.example.ui.navigation.AppDestination
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PhoneCareUiState(
    val currentDestination: AppDestination = AppDestination.DASHBOARD,
    val backStack: List<AppDestination> = listOf(AppDestination.DASHBOARD),
    val deviceSpec: DeviceSpecInfo? = null,
    val oemProfile: OemProfile? = null,
    val battery: BatteryTelemetry? = null,
    val batterySamples: List<BatterySamplePoint> = emptyList(),
    val calibrationAnalysis: BatteryCalibrationAnalysis? = null,
    val storage: StorageMetrics? = null,
    val lastBenchmark: StorageBenchmarkResult? = null,
    val isBenchmarking: Boolean = false,
    val benchmarkError: String? = null,
    val thermal: ThermalTelemetry? = null,
    val thermalSamples: List<Pair<Long, Float>> = emptyList(),
    val sensors: List<SensorSummary> = emptyList(),
    val activeSensorType: Int? = null,
    val activeSensorReading: SensorLiveReading? = null,
    val systemChecks: List<SystemCheckItem> = emptyList(),
    val repairRecommendations: List<RepairRecommendation> = emptyList(),
    val hardwareTests: List<HardwareTestItem> = emptyList(),
    val isFlashlightOn: Boolean = false,
    val isMicTesting: Boolean = false,
    val micLevelDb: Float = 0f,
    val isPlayingTone: Boolean = false,
    val lastHardwareFeedback: String? = null,
    val lastPhysicalKeyPressed: String? = null,
    val isScanning: Boolean = false,
    val lastScanMessage: String? = null,
    val selectedReport: FullDiagnosticReport? = null,
    val liveHealthScore: Int = 0,
    val liveBatteryTempHistory: List<Float> = emptyList(),
)

class PhoneCareViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    val preferences: StateFlow<AppPreferences> = container.preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val reports: StateFlow<List<FullDiagnosticReport>> = container.diagnosticRepository.reportsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val batteryHistoryDb: StateFlow<List<BatteryHistoryEntity>> =
        container.diagnosticRepository.batteryHistoryFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val thermalHistoryDb: StateFlow<List<ThermalHistoryEntity>> =
        container.diagnosticRepository.thermalHistoryFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(PhoneCareUiState())
    val uiState: StateFlow<PhoneCareUiState> = _uiState.asStateFlow()

    private var sensorJob: Job? = null
    private var micJob: Job? = null
    private var lastDbPersistMs = 0L

    init {
        initializeHardwareSnapshot()
        startTelemetryLoop()
    }

    private fun initializeHardwareSnapshot() {
        val battery = container.batteryProvider.readSnapshot()
        val device = container.deviceInfoProvider.readDeviceSpec(battery.technology)
        val oem = DeviceCompatibilityLayer.resolveProfile(device.manufacturer, device.brand)
        val thermal = container.thermalProvider.readSnapshot(battery.temperatureC, battery.isCharging)
        val sensors = container.sensorProvider.listAllSensors()

        val initialTests = listOf(
            HardwareTestItem(
                id = "rear_camera",
                title = "Rear Camera",
                description = "Opens live rear camera preview using CameraX.",
                isAvailable = device.hasCameraRear,
                requiresPermission = android.Manifest.permission.CAMERA,
                result = if (device.hasCameraRear) HardwareTestResult.UNTESTED else HardwareTestResult.UNSUPPORTED,
            ),
            HardwareTestItem(
                id = "front_camera",
                title = "Front Camera",
                description = "Opens live selfie camera preview using CameraX.",
                isAvailable = device.hasCameraFront,
                requiresPermission = android.Manifest.permission.CAMERA,
                result = if (device.hasCameraFront) HardwareTestResult.UNTESTED else HardwareTestResult.UNSUPPORTED,
            ),
            HardwareTestItem(
                id = "flashlight",
                title = "Flashlight / Torch",
                description = "Toggles the rear camera LED flash safely.",
                isAvailable = device.hasFlash,
                result = if (device.hasFlash) HardwareTestResult.UNTESTED else HardwareTestResult.UNSUPPORTED,
            ),
            HardwareTestItem(
                id = "microphone",
                title = "Microphone",
                description = "Measures real-time RMS acoustic level (dB) without saving audio.",
                isAvailable = device.hasMicrophone,
                requiresPermission = android.Manifest.permission.RECORD_AUDIO,
                result = if (device.hasMicrophone) HardwareTestResult.UNTESTED else HardwareTestResult.UNSUPPORTED,
            ),
            HardwareTestItem(
                id = "speaker",
                title = "Loudspeaker",
                description = "Plays a clean 440 Hz test tone through the main speaker.",
                isAvailable = true,
            ),
            HardwareTestItem(
                id = "earpiece",
                title = "Earpiece",
                description = "Plays a soft 660 Hz test tone routed toward the call earpiece.",
                isAvailable = true,
            ),
            HardwareTestItem(
                id = "vibration",
                title = "Vibration Motor",
                description = "Triggers a short dual-pulse haptic pattern.",
                isAvailable = true,
            ),
            HardwareTestItem(
                id = "fingerprint",
                title = "Fingerprint Hardware",
                description = "Detects whether a fingerprint biometric sensor is present.",
                isAvailable = device.hasFingerprint,
                result = if (device.hasFingerprint) HardwareTestResult.PASSED else HardwareTestResult.UNSUPPORTED,
            ),
            HardwareTestItem(
                id = "touchscreen",
                title = "Touchscreen",
                description = "Verify multi-touch points inside Display & Color diagnostics.",
                isAvailable = true,
            ),
            HardwareTestItem(
                id = "buttons",
                title = "Physical Buttons",
                description = "Press Volume Up / Volume Down to confirm key events.",
                isAvailable = true,
            ),
            HardwareTestItem(
                id = "proximity",
                title = "Proximity Sensor",
                description = "Detects nearby objects (cover top bezel while testing).",
                isAvailable = device.hasProximity,
                result = if (device.hasProximity) HardwareTestResult.UNTESTED else HardwareTestResult.UNSUPPORTED,
            ),
            HardwareTestItem(
                id = "light",
                title = "Ambient Light Sensor",
                description = "Measures ambient brightness in lux.",
                isAvailable = device.hasLightSensor,
                result = if (device.hasLightSensor) HardwareTestResult.UNTESTED else HardwareTestResult.UNSUPPORTED,
            ),
        )

        _uiState.update {
            it.copy(
                deviceSpec = device,
                oemProfile = oem,
                battery = battery,
                thermal = thermal,
                sensors = sensors,
                hardwareTests = initialTests,
                activeSensorType = sensors.firstOrNull { s -> s.type == Sensor.TYPE_ACCELEROMETER }?.type
                    ?: sensors.firstOrNull()?.type,
            )
        }

        viewModelScope.launch {
            val storage = container.storageProvider.readMetrics()
            updateComputedDiagnostics(battery, device, storage, thermal, oem)
        }
    }

    private fun startTelemetryLoop() {
        viewModelScope.launch {
            while (isActive) {
                pollTelemetryOnce()
                val intervalMs = (preferences.value.samplingIntervalSec.coerceIn(1, 10)) * 1000L
                delay(intervalMs)
            }
        }
    }

    fun refreshNow() {
        viewModelScope.launch {
            pollTelemetryOnce(forceStorageRefresh = true)
        }
    }

    private suspend fun pollTelemetryOnce(forceStorageRefresh: Boolean = false) {
        val battery = container.batteryProvider.readSnapshot()
        val device = container.deviceInfoProvider.readDeviceSpec(battery.technology)
        val oem = _uiState.value.oemProfile ?: DeviceCompatibilityLayer.resolveProfile(device.manufacturer, device.brand)
        val thermal = container.thermalProvider.readSnapshot(battery.temperatureC, battery.isCharging)
        val storage = if (forceStorageRefresh || _uiState.value.storage == null) {
            container.storageProvider.readMetrics()
        } else {
            _uiState.value.storage!!
        }

        val sample = BatterySamplePoint(
            timestampMs = battery.timestampMs,
            currentMa = battery.currentNowMa?.toFloat(),
            voltageMv = battery.voltageMv?.toFloat(),
            temperatureC = battery.temperatureC,
            percentage = battery.percentage,
            isCharging = battery.isCharging,
        )

        val updatedSamples = (_uiState.value.batterySamples + sample).takeLast(60)
        val updatedThermalSamples = if (battery.temperatureC != null) {
            (_uiState.value.thermalSamples + (battery.timestampMs to battery.temperatureC)).takeLast(60)
        } else {
            _uiState.value.thermalSamples
        }

        val calibration = DiagnosticCoreEngine.analyzeBatteryCalibration(battery, updatedSamples)

        _uiState.update {
            it.copy(
                battery = battery,
                deviceSpec = device,
                oemProfile = oem,
                thermal = thermal,
                storage = storage,
                batterySamples = updatedSamples,
                thermalSamples = updatedThermalSamples,
                calibrationAnalysis = calibration,
                liveBatteryTempHistory = updatedThermalSamples.map { pair -> pair.second },
            )
        }

        updateComputedDiagnostics(battery, device, storage, thermal, oem)

        // Persist history to Room every ~15 seconds so charts accumulate cleanly without spamming I/O
        val now = System.currentTimeMillis()
        if (now - lastDbPersistMs >= 15_000L) {
            lastDbPersistMs = now
            container.diagnosticRepository.recordBatterySample(battery)
            container.diagnosticRepository.recordThermalSample(thermal)
        }
    }

    private fun updateComputedDiagnostics(
        battery: BatteryTelemetry,
        device: DeviceSpecInfo,
        storage: StorageMetrics,
        thermal: ThermalTelemetry,
        oem: OemProfile,
    ) {
        val systemChecks = DiagnosticCoreEngine.buildSystemChecks(device, battery, storage, thermal, oem)
        val repairRecs = DiagnosticCoreEngine.generateRepairRecommendations(device, battery, storage, thermal, oem)
        val snapshotReport = DiagnosticCoreEngine.runFullDiagnostic(device, battery, storage, thermal, oem)

        _uiState.update {
            it.copy(
                storage = storage,
                systemChecks = systemChecks,
                repairRecommendations = repairRecs,
                liveHealthScore = snapshotReport.overallScore,
            )
        }
    }

    fun navigateTo(destination: AppDestination) {
        _uiState.update { state ->
            if (state.currentDestination == destination) return@update state
            val nextStack = if (destination == AppDestination.DASHBOARD) {
                listOf(AppDestination.DASHBOARD)
            } else {
                (state.backStack.filterNot { it == destination } + destination).takeLast(12)
            }
            state.copy(currentDestination = destination, backStack = nextStack)
        }
        if (destination != AppDestination.SENSOR_TEST) {
            stopSensorObservation()
        } else {
            _uiState.value.activeSensorType?.let { startSensorObservation(it) }
        }
        if (destination != AppDestination.HARDWARE_TEST) {
            stopMicrophoneTest()
        }
    }

    fun navigateBack(): Boolean {
        val state = _uiState.value
        if (state.selectedReport != null) {
            _uiState.update { it.copy(selectedReport = null) }
            return true
        }
        if (state.backStack.size <= 1) {
            return false
        }
        val newStack = state.backStack.dropLast(1)
        val prev = newStack.last()
        _uiState.update { it.copy(currentDestination = prev, backStack = newStack) }
        if (prev != AppDestination.SENSOR_TEST) stopSensorObservation()
        if (prev != AppDestination.HARDWARE_TEST) stopMicrophoneTest()
        return true
    }

    fun runFullDiagnosticScan() {
        if (_uiState.value.isScanning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, lastScanMessage = "Running hardware & system checks…") }
            val battery = container.batteryProvider.readSnapshot()
            val device = container.deviceInfoProvider.readDeviceSpec(battery.technology)
            val storage = container.storageProvider.readMetrics()
            val thermal = container.thermalProvider.readSnapshot(battery.temperatureC, battery.isCharging)
            val oem = DeviceCompatibilityLayer.resolveProfile(device.manufacturer, device.brand)
            delay(550) // brief tactile pacing
            val report = DiagnosticCoreEngine.runFullDiagnostic(device, battery, storage, thermal, oem)
            val id = container.diagnosticRepository.saveReport(report)
            _uiState.update {
                it.copy(
                    isScanning = false,
                    liveHealthScore = report.overallScore,
                    selectedReport = report.copy(id = id),
                    lastScanMessage = "Scan complete — Health score ${report.overallScore}/100 saved locally.",
                )
            }
        }
    }

    fun clearScanMessage() {
        _uiState.update { it.copy(lastScanMessage = null) }
    }

    fun selectReport(report: FullDiagnosticReport?) {
        _uiState.update { it.copy(selectedReport = report) }
    }

    fun deleteReport(id: Long) {
        viewModelScope.launch {
            container.diagnosticRepository.deleteReport(id)
            if (_uiState.value.selectedReport?.id == id) {
                _uiState.update { it.copy(selectedReport = null) }
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            container.diagnosticRepository.clearAllHistory()
            _uiState.update {
                it.copy(
                    selectedReport = null,
                    batterySamples = emptyList(),
                    thermalSamples = emptyList(),
                    liveBatteryTempHistory = emptyList(),
                )
            }
        }
    }

    fun runStorageBenchmark(sizeMb: Int = 16) {
        if (_uiState.value.isBenchmarking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBenchmarking = true, benchmarkError = null) }
            try {
                val result = container.storageProvider.runSpeedBenchmark(sizeMb)
                val updatedStorage = container.storageProvider.readMetrics()
                _uiState.update {
                    it.copy(
                        isBenchmarking = false,
                        lastBenchmark = result,
                        storage = updatedStorage,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBenchmarking = false,
                        benchmarkError = "Benchmark could not complete: ${e.message ?: "I/O error"}",
                    )
                }
            }
        }
    }

    fun selectAndObserveSensor(type: Int) {
        _uiState.update { it.copy(activeSensorType = type, activeSensorReading = null) }
        startSensorObservation(type)
    }

    private fun startSensorObservation(type: Int) {
        sensorJob?.cancel()
        sensorJob = viewModelScope.launch {
            container.sensorProvider.observeSensor(type).collect { reading ->
                _uiState.update { it.copy(activeSensorReading = reading) }
            }
        }
    }

    fun stopSensorObservation() {
        sensorJob?.cancel()
        sensorJob = null
    }

    fun sensorCategoryLabel(type: Int): String = container.sensorProvider.sensorCategoryName(type)

    fun toggleFlashlight() {
        val next = !_uiState.value.isFlashlightOn
        val ok = container.hardwareTestController.setFlashlightEnabled(next)
        _uiState.update {
            it.copy(
                isFlashlightOn = if (ok) next else false,
                lastHardwareFeedback = if (ok) {
                    if (next) "Flashlight turned ON" else "Flashlight turned OFF"
                } else {
                    "Flashlight is unavailable or currently in use."
                },
            )
        }
    }

    fun testVibration() {
        val ok = container.hardwareTestController.triggerVibration()
        _uiState.update {
            it.copy(
                lastHardwareFeedback = if (ok) "Vibration pulse sent." else "Vibration motor unavailable.",
            )
        }
    }

    fun testAudio(earpieceMode: Boolean) {
        if (_uiState.value.isPlayingTone) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPlayingTone = true,
                    lastHardwareFeedback = if (earpieceMode) "Playing earpiece tone (660 Hz)…" else "Playing speaker tone (440 Hz)…",
                )
            }
            val ok = container.hardwareTestController.playTestTone(
                frequencyHz = if (earpieceMode) 660.0 else 440.0,
                durationMs = 950,
                earpieceMode = earpieceMode,
            )
            _uiState.update {
                it.copy(
                    isPlayingTone = false,
                    lastHardwareFeedback = if (ok) {
                        if (earpieceMode) "Earpiece tone completed." else "Speaker tone completed."
                    } else {
                        "Audio playback failed on this device."
                    },
                )
            }
        }
    }

    fun startMicrophoneTest() {
        if (_uiState.value.isMicTesting) return
        _uiState.update { it.copy(isMicTesting = true, micLevelDb = 0f) }
        micJob = viewModelScope.launch {
            container.hardwareTestController.observeMicrophoneLevelDb().collect { db ->
                _uiState.update { it.copy(micLevelDb = db) }
            }
        }
    }

    fun stopMicrophoneTest() {
        micJob?.cancel()
        micJob = null
        _uiState.update { it.copy(isMicTesting = false, micLevelDb = 0f) }
    }

    fun markHardwareTestResult(testId: String, result: HardwareTestResult) {
        _uiState.update { state ->
            state.copy(
                hardwareTests = state.hardwareTests.map {
                    if (it.id == testId) it.copy(result = result) else it
                },
            )
        }
    }

    fun reportPhysicalKey(keyLabel: String) {
        _uiState.update { state ->
            state.copy(
                lastPhysicalKeyPressed = keyLabel,
                hardwareTests = state.hardwareTests.map {
                    if (it.id == "buttons") it.copy(result = HardwareTestResult.PASSED) else it
                },
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.preferencesRepository.setThemeMode(mode) }
    }

    fun toggleQuickDarkLight() {
        val current = preferences.value.themeMode
        val next = if (current == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
        setThemeMode(next)
    }

    fun setTempUnit(unit: TempUnit) {
        viewModelScope.launch { container.preferencesRepository.setTempUnit(unit) }
    }

    fun setSamplingInterval(sec: Int) {
        viewModelScope.launch { container.preferencesRepository.setSamplingIntervalSec(sec) }
    }

    fun setThermalThreshold(tempC: Float) {
        viewModelScope.launch { container.preferencesRepository.setThermalWarningThresholdC(tempC) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setNotificationsEnabled(enabled) }
    }

    override fun onCleared() {
        super.onCleared()
        stopSensorObservation()
        stopMicrophoneTest()
        if (_uiState.value.isFlashlightOn) {
            container.hardwareTestController.setFlashlightEnabled(false)
        }
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PhoneCareViewModel(application, container) as T
        }
    }
}
