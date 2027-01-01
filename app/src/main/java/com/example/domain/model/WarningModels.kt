package com.example.domain.model

enum class WarningCategory(val label: String) {
    INFORMATION("Information"),
    WARNING("Warning"),
    RESTRICTION("Restriction"),
    PERMISSION("Permission"),
    HARDWARE_LIMITATION("Hardware Limitation"),
    SAFETY_NOTICE("Safety Notice"),
}

enum class WarningIconType {
    INFO,
    WARNING_TRIANGLE,
    SHIELD,
}

data class WarningInfo(
    val id: String,
    val category: WarningCategory,
    val title: String,
    val message: String,
    val section: String,
    val iconType: WarningIconType,
    val additionalDetail: String? = null,
)

/**
 * Centralized warning and contextual information registry.
 * Every permanent warning banner replaced by a contextual icon resolves its exact
 * original message here so no important explanation is lost or duplicated.
 */
object WarningRegistry {

    val hardwareTestPermissions = WarningInfo(
        id = "hardware_test_permissions",
        category = WarningCategory.PERMISSION,
        title = "Camera & Microphone Permissions",
        message = "Permissions (Camera, Microphone) are requested strictly when you start those specific tests. PhoneCareCheck does not record or save audio/video.",
        section = "Hardware Test",
        iconType = WarningIconType.SHIELD,
        additionalDetail = "You can revoke these permissions at any time inside Android App Settings without affecting unrelated hardware checks.",
    )

    val batteryCalibration = WarningInfo(
        id = "battery_calibration",
        category = WarningCategory.WARNING,
        title = "Battery Calibration Notice",
        message = "Software cannot physically recalibrate lithium-ion cell hardware. These checks evaluate software-level reporting accuracy and voltage consistency safely.",
        section = "Battery Care · Calibration",
        iconType = WarningIconType.WARNING_TRIANGLE,
        additionalDetail = "PhoneCareCheck never forces deep discharge to 0% or overcharging to 100%.",
    )

    fun batteryKernelAccess(customNote: String? = null): WarningInfo = WarningInfo(
        id = "battery_kernel_access",
        category = WarningCategory.HARDWARE_LIMITATION,
        title = "Kernel & Hardware Access",
        message = customNote?.takeIf { it.isNotBlank() }
            ?: "Entry-level kernels frequently omit battery current and charge counter hardware registers.",
        section = "Battery Care · Kernel Access",
        iconType = WarningIconType.WARNING_TRIANGLE,
        additionalDetail = "Viewing this notice does not grant additional kernel permissions. PhoneCareCheck operates strictly read-only without root.",
    )

    val deviceMonitorSampling = WarningInfo(
        id = "device_monitor_sampling",
        category = WarningCategory.RESTRICTION,
        title = "Monitoring & Non-Root Limits",
        message = "Sampling modes adjust monitoring refresh frequency only and never modify CPU, GPU, memory, or kernel settings. Unavailable metrics reflect non-root Android restrictions.",
        section = "Device Monitor",
        iconType = WarningIconType.INFO,
        additionalDetail = "Monitoring runs automatically at a balanced interval while this screen is active and pauses automatically when you leave or background the app.",
    )

    val repairDriverKernel = WarningInfo(
        id = "repair_driver_kernel",
        category = WarningCategory.RESTRICTION,
        title = "Driver & Kernel Modification Limit",
        message = "Driver or kernel modifications require manufacturer-authorized system privileges. PhoneCareCheck provides read-only detection and safe settings shortcuts.",
        section = "Repair Assistant",
        iconType = WarningIconType.WARNING_TRIANGLE,
        additionalDetail = "All guided actions keep your device non-rooted and require manual review inside Android Settings.",
    )

    val systemDriverKernel = WarningInfo(
        id = "system_driver_kernel",
        category = WarningCategory.RESTRICTION,
        title = "System Privilege Limitation",
        message = "Driver or kernel modifications require manufacturer-authorized system privileges. PhoneCareCheck provides read-only detection and safe settings shortcuts.",
        section = "System Diagnostics",
        iconType = WarningIconType.WARNING_TRIANGLE,
    )

    val storageNandWear = WarningInfo(
        id = "storage_nand_wear",
        category = WarningCategory.HARDWARE_LIMITATION,
        title = "NAND Flash Wear Limitation",
        message = "Android apps cannot directly read physical NAND flash wear levels or controller TBW endurance without manufacturer-specific system privileges.",
        section = "Storage Health",
        iconType = WarningIconType.WARNING_TRIANGLE,
    )

    val thermalSelinux = WarningInfo(
        id = "thermal_selinux",
        category = WarningCategory.HARDWARE_LIMITATION,
        title = "Thermal Sensor Restrictions",
        message = "Modern Android restricts direct access to CPU/GPU die thermal nodes via SELinux. PhoneCareCheck never fabricates unavailable chip temperatures.",
        section = "Temperature",
        iconType = WarningIconType.WARNING_TRIANGLE,
    )

    val displayColorCalibration = WarningInfo(
        id = "display_color_calibration",
        category = WarningCategory.HARDWARE_LIMITATION,
        title = "Display Calibration Limitation",
        message = "Standard Android apps cannot modify low-level display panel color calibration matrices. Use these manual test patterns together with your device's built-in Display settings.",
        section = "Display & Color",
        iconType = WarningIconType.INFO,
    )

    val settingsNoRoot = WarningInfo(
        id = "settings_no_root",
        category = WarningCategory.SAFETY_NOTICE,
        title = "Privacy & No-Root Operation",
        message = "No root access required. All diagnostics process locally on-device.",
        section = "Settings",
        iconType = WarningIconType.SHIELD,
    )

    val batterySectorInfo = WarningInfo(
        id = "battery_sector_info",
        category = WarningCategory.INFORMATION,
        title = "About Virtual SoC Ranges",
        message = "Lithium-ion batteries do not contain physical HDD sectors or separate addressable cells. Each sector represents a real State-of-Charge observation range collected passively during normal use or charging.",
        section = "Battery Scanner",
        iconType = WarningIconType.INFO,
    )

    val allStaticWarnings: List<WarningInfo> by lazy {
        listOf(
            hardwareTestPermissions,
            batteryCalibration,
            batteryKernelAccess(),
            deviceMonitorSampling,
            repairDriverKernel,
            systemDriverKernel,
            storageNandWear,
            thermalSelinux,
            displayColorCalibration,
            settingsNoRoot,
            batterySectorInfo,
        )
    }

    fun findById(id: String): WarningInfo? = allStaticWarnings.firstOrNull { it.id == id }
}
