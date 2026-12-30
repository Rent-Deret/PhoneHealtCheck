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
import com.example.domain.engine.BatterySectorDiagnosticEngine
import com.example.domain.engine.DeviceCompatibilityLayer
import com.example.domain.engine.DiagnosticCoreEngine
import com.example.domain.model.BatteryCalibrationAnalysis
import com.example.domain.model.BatteryHealthSupplement
import com.example.domain.model.BatterySamplePoint
import com.example.domain.model.BatterySectorReport
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DeviceSpecInfo
import com.example.domain.model.FullDiagnosticReport
import com.example.domain.model.HardwareTestItem
import com.example.domain.model.HardwareTestResult
import com.example.domain.model.OemProfile
import com.example.domain.model.RepairRecommendation
import com.example.domain.model.SectorObservation
import com.example.domain.model.SectorRunState
import com.example.domain.model.SectorScanMode
import com.example.domain.model.SectorScanSession
import com.example.domain.model.SectorStatus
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
    // Battery Sector Scanner (additive)
    val sectorScanMode: SectorScanMode = SectorScanMode.STANDARD,
    val sectorRunState: SectorRunState = SectorRunState.IDLE,
    val sectorReports: List<BatterySectorReport> = BatterySectorDiagnosticEngine.evaluateAllSectors(
        observations = emptyList(),
        activeSectorNumber = null,
        runState = SectorRunState.IDLE,
    ),
    val sectorSupplement: BatteryHealthSupplement = BatterySectorDiagnosticEngine.buildHealthSupplement(
        sectors = emptyList(),
        observations = emptyList(),
    ),
    val sectorObservationCount: Int = 0,
    val selectedSectorNumber: Int? = null,
    val sectorScanStartedAtMs: Long? = null,
    val sectorScanElapsedMs: Long = 0L,
    val sectorScanMessage: String? = null,
    val compareScanAId: Long? = null,
    val compareScanBId: Long? = null,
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

    val sectorScansDb: StateFlow<List<SectorScanSession>> =
        container.diagnosticRepository.sectorScansFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(PhoneCareUiState())
    val uiState: StateFlow<PhoneCareUiState> = _uiState.asStateFlow()

    private var sensorJob: Job? = null
    private var micJob: Job? = null
    private var lastDbPersistMs = 0L
    private var cachedSectorObservations: List<SectorObservation> = emptyList()
    private var sectorSessionAccumulatedMs: Long = 0L
    private var sectorLastResumeMs: Long? = null

    init {
        initializeHardwareSnapshot()
        observePersistedSectorObservations()
        startTelemetryLoop()
    }

    private fun observePersistedSectorObservations() {
        viewModelScope.launch {
            container.diagnosticRepository.sectorObservationsFlow.collect { saved ->
                cachedSectorObservations = saved
                recomputeSectorState()
            }
        }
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

        // Passive real-time Battery Sector Scanner collection when actively scanning
        if (_uiState.value.sectorRunState == SectorRunState.SCANNING) {
            val obs = BatterySectorDiagnosticEngine.observationFromTelemetry(battery)
            cachedSectorObservations = (listOf(obs) + cachedSectorObservations).take(1200)
            container.diagnosticRepository.recordSectorObservation(obs)
            recomputeSectorState(activeBattery = battery)
        }

        // Persist history to Room every ~15 seconds so charts accumulate cleanly without spamming I/O
        val now = System.currentTimeMillis()
        if (now - lastDbPersistMs >= 15_000L) {
            lastDbPersistMs = now
            container.diagnosticRepository.recordBatterySample(battery)
            container.diagnosticRepository.recordThermalSample(thermal)
        }
    }

    private fun recomputeSectorState(activeBattery: BatteryTelemetry? = _uiState.value.battery) {
        val currentState = _uiState.value
        val activeSector = activeBattery?.let { BatterySectorDiagnosticEngine.sectorNumberForSoc(it.percentage) }
        val reports = BatterySectorDiagnosticEngine.evaluateAllSectors(
            observations = cachedSectorObservations,
            activeSectorNumber = activeSector,
            runState = currentState.sectorRunState,
        )
        val supplement = BatterySectorDiagnosticEngine.buildHealthSupplement(reports, cachedSectorObservations)
        val now = System.currentTimeMillis()
        val elapsed = if (currentState.sectorRunState == SectorRunState.SCANNING && sectorLastResumeMs != null) {
            sectorSessionAccumulatedMs + (now - sectorLastResumeMs!!).coerceAtLeast(0L)
        } else {
            sectorSessionAccumulatedMs
        }
        val completedCount = reports.count {
            it.status in setOf(
                SectorStatus.HEALTHY,
                SectorStatus.WARNING,
                SectorStatus.DEGRADED,
                SectorStatus.CRITICAL,
            )
        }
        val autoCompleted = currentState.sectorRunState == SectorRunState.SCANNING &&
            currentState.sectorScanMode == SectorScanMode.FULL &&
            completedCount == BatterySectorDiagnosticEngine.TOTAL_SECTORS

        _uiState.update { state ->
            state.copy(
                sectorReports = reports,
                sectorSupplement = supplement,
                sectorObservationCount = cachedSectorObservations.size,
                sectorScanElapsedMs = elapsed,
                selectedSectorNumber = state.selectedSectorNumber ?: activeSector,
                sectorRunState = if (autoCompleted) SectorRunState.COMPLETED else state.sectorRunState,
                sectorScanMessage = if (autoCompleted) {
                    "All 10 virtual sectors collected and analyzed. You can save this scan session."
                } else state.sectorScanMessage,
            )
        }
        if (autoCompleted && sectorLastResumeMs != null) {
            sectorSessionAccumulatedMs += (now - sectorLastResumeMs!!).coerceAtLeast(0L)
            sectorLastResumeMs = null
        }
    }

    fun setSectorScanMode(mode: SectorScanMode) {
        _uiState.update {
            it.copy(
                sectorScanMode = mode,
                sectorScanMessage = null,
            )
        }
    }

    fun startSectorScan() {
        val state = _uiState.value
        val battery = container.batteryProvider.readSnapshot()
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val obs = BatterySectorDiagnosticEngine.observationFromTelemetry(battery)
            cachedSectorObservations = (listOf(obs) + cachedSectorObservations).take(1200)
            container.diagnosticRepository.recordSectorObservation(obs)

            if (state.sectorScanMode == SectorScanMode.QUICK) {
                val activeSector = BatterySectorDiagnosticEngine.sectorNumberForSoc(battery.percentage)
                val reports = BatterySectorDiagnosticEngine.evaluateAllSectors(
                    observations = cachedSectorObservations,
                    activeSectorNumber = activeSector,
                    runState = SectorRunState.COMPLETED,
                )
                val supplement = BatterySectorDiagnosticEngine.buildHealthSupplement(reports, cachedSectorObservations)
                val sectorReport = reports.firstOrNull { it.sectorNumber == activeSector }
                _uiState.update {
                    it.copy(
                        battery = battery,
                        sectorRunState = SectorRunState.COMPLETED,
                        sectorReports = reports,
                        sectorSupplement = supplement,
                        sectorObservationCount = cachedSectorObservations.size,
                        selectedSectorNumber = activeSector,
                        sectorScanStartedAtMs = now,
                        sectorScanElapsedMs = 0L,
                        sectorScanMessage = "Quick Scan updated ${sectorReport?.label ?: "current sector"} (${sectorReport?.socRangeLabel ?: ""}): ${sectorReport?.resultSummary ?: "Recorded live sample."}",
                    )
                }
            } else {
                sectorSessionAccumulatedMs = 0L
                sectorLastResumeMs = now
                _uiState.update {
                    it.copy(
                        battery = battery,
                        sectorRunState = SectorRunState.SCANNING,
                        sectorScanStartedAtMs = now,
                        sectorScanElapsedMs = 0L,
                        selectedSectorNumber = BatterySectorDiagnosticEngine.sectorNumberForSoc(battery.percentage),
                        sectorScanMessage = "Passively collecting real battery measurements in ${state.sectorScanMode.label}. Use or charge your phone normally.",
                    )
                }
                recomputeSectorState(activeBattery = battery)
            }
        }
    }

    fun pauseSectorScan() {
        if (_uiState.value.sectorRunState != SectorRunState.SCANNING) return
        val now = System.currentTimeMillis()
        if (sectorLastResumeMs != null) {
            sectorSessionAccumulatedMs += (now - sectorLastResumeMs!!).coerceAtLeast(0L)
            sectorLastResumeMs = null
        }
        _uiState.update {
            it.copy(
                sectorRunState = SectorRunState.PAUSED,
                sectorScanElapsedMs = sectorSessionAccumulatedMs,
                sectorScanMessage = "Scan paused. Collected observations are preserved locally.",
            )
        }
        recomputeSectorState()
    }

    fun resumeSectorScan() {
        if (_uiState.value.sectorRunState != SectorRunState.PAUSED) return
        sectorLastResumeMs = System.currentTimeMillis()
        _uiState.update {
            it.copy(
                sectorRunState = SectorRunState.SCANNING,
                sectorScanMessage = "Resumed passive collection during normal device operation.",
            )
        }
        recomputeSectorState()
    }

    fun stopSectorScan(saveSession: Boolean = true) {
        val now = System.currentTimeMillis()
        if (sectorLastResumeMs != null) {
            sectorSessionAccumulatedMs += (now - sectorLastResumeMs!!).coerceAtLeast(0L)
            sectorLastResumeMs = null
        }
        val state = _uiState.value
        val startedAt = state.sectorScanStartedAtMs ?: now
        _uiState.update {
            it.copy(
                sectorRunState = SectorRunState.STOPPED,
                sectorScanElapsedMs = sectorSessionAccumulatedMs,
            )
        }
        recomputeSectorState()
        if (saveSession && cachedSectorObservations.isNotEmpty()) {
            saveCurrentSectorScanSession(startedAt, now)
        } else {
            _uiState.update {
                it.copy(sectorScanMessage = "Scan stopped.")
            }
        }
    }

    fun saveCurrentSectorScanSession(
        startedAtMs: Long = _uiState.value.sectorScanStartedAtMs ?: System.currentTimeMillis(),
        endedAtMs: Long = System.currentTimeMillis(),
    ) {
        if (cachedSectorObservations.isEmpty()) {
            _uiState.update { it.copy(sectorScanMessage = "Collect at least 1 real battery observation before saving.") }
            return
        }
        viewModelScope.launch {
            val state = _uiState.value
            val session = BatterySectorDiagnosticEngine.buildSessionSnapshot(
                mode = state.sectorScanMode,
                startedAtMs = startedAtMs,
                endedAtMs = endedAtMs,
                observations = cachedSectorObservations,
                sectors = state.sectorReports,
            )
            container.diagnosticRepository.saveSectorScanSession(session)
            _uiState.update {
                it.copy(sectorScanMessage = "Scan session saved locally to Battery Scanner history.")
            }
        }
    }

    fun selectSector(sectorNumber: Int) {
        _uiState.update { it.copy(selectedSectorNumber = sectorNumber.coerceIn(1, 10)) }
    }

    fun deleteSectorScan(id: Long) {
        viewModelScope.launch {
            container.diagnosticRepository.deleteSectorScanSession(id)
            _uiState.update {
                it.copy(
                    compareScanAId = if (it.compareScanAId == id) null else it.compareScanAId,
                    compareScanBId = if (it.compareScanBId == id) null else it.compareScanBId,
                )
            }
        }
    }

    fun toggleCompareScan(id: Long) {
        _uiState.update { state ->
            when {
                state.compareScanAId == id -> state.copy(compareScanAId = null)
                state.compareScanBId == id -> state.copy(compareScanBId = null)
                state.compareScanAId == null -> state.copy(compareScanAId = id)
                else -> state.copy(compareScanBId = id)
            }
        }
    }

    fun clearActiveSectorObservations() {
        viewModelScope.launch {
            sectorSessionAccumulatedMs = 0L
            sectorLastResumeMs = null
            cachedSectorObservations = emptyList()
            container.diagnosticRepository.clearSectorObservations()
            _uiState.update {
                it.copy(
                    sectorRunState = SectorRunState.IDLE,
                    sectorScanStartedAtMs = null,
                    sectorScanElapsedMs = 0L,
                    sectorScanMessage = "Active sector observations cleared. Saved scan sessions were preserved.",
                )
            }
            recomputeSectorState()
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
