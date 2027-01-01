package com.example

import android.app.Application
import com.example.data.local.PhoneCareDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.repository.DiagnosticRepository
import com.example.hardware.AdaptiveHardwareAccess
import com.example.hardware.AdaptiveHardwareAccessManager
import com.example.hardware.AndroidBatteryProvider
import com.example.hardware.AndroidDeviceInfoProvider
import com.example.hardware.AndroidSensorProvider
import com.example.hardware.AndroidStorageProvider
import com.example.hardware.AndroidThermalProvider
import com.example.hardware.BatteryHardwareProvider
import com.example.hardware.BatteryMeasurementEngine
import com.example.hardware.DeviceInfoProvider
import com.example.hardware.DeviceMonitorEngine
import com.example.hardware.GpuInfoProvider
import com.example.hardware.HardwareTestController
import com.example.hardware.PermissionManager
import com.example.hardware.RunningAppsProvider
import com.example.hardware.SensorHardwareProvider
import com.example.hardware.StorageHardwareProvider
import com.example.hardware.ThermalHardwareProvider

class AppContainer(context: Application) {
    val database: PhoneCareDatabase by lazy { PhoneCareDatabase.getInstance(context) }
    val diagnosticRepository: DiagnosticRepository by lazy { DiagnosticRepository(database.diagnosticDao()) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(context) }

    val kernelAccess: AdaptiveHardwareAccess by lazy { AdaptiveHardwareAccessManager() }
    val batteryMeasurementEngine: BatteryMeasurementEngine by lazy { BatteryMeasurementEngine(context, kernelAccess) }
    val permissionManager: PermissionManager by lazy { PermissionManager(context) }

    val batteryProvider: BatteryHardwareProvider by lazy { AndroidBatteryProvider(context) }
    val storageProvider: StorageHardwareProvider by lazy { AndroidStorageProvider(context) }
    val thermalProvider: ThermalHardwareProvider by lazy { AndroidThermalProvider(context) }
    val deviceInfoProvider: DeviceInfoProvider by lazy { AndroidDeviceInfoProvider(context) }
    val gpuInfoProvider: GpuInfoProvider by lazy { GpuInfoProvider(context) }
    val deviceMonitorEngine: DeviceMonitorEngine by lazy { DeviceMonitorEngine(context) }
    val runningAppsProvider: RunningAppsProvider by lazy { RunningAppsProvider(context) }
    val smartStorageCleanerEngine: com.example.hardware.SmartStorageCleanerEngine by lazy {
        com.example.hardware.SmartStorageCleanerEngine()
    }
    val sensorProvider: SensorHardwareProvider by lazy { AndroidSensorProvider(context) }
    val hardwareTestController: HardwareTestController by lazy { HardwareTestController(context) }
}

class PhoneCareApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
