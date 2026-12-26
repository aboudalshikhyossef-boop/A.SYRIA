package com.example.data.device

internal data class DeviceServiceDemand(
    val telemetry: Boolean,
    val sensors: Boolean
)

/**
 * Computes which device services have a visible consumer.
 *
 * Home and the local security posture need network/battery telemetry. The library
 * needs compass sensors. Other dashboard tabs do not consume these live signals.
 */
internal fun resolveDeviceServiceDemand(
    route: String?,
    dashboardTab: String,
    isVaultViewOpen: Boolean,
    isPinOverlayVisible: Boolean,
    appPinEnabled: Boolean,
    appPinUnlocked: Boolean
): DeviceServiceDemand {
    if (isPinOverlayVisible || (appPinEnabled && !appPinUnlocked)) {
        return DeviceServiceDemand(telemetry = false, sensors = false)
    }

    val dashboardVisible = route == "dashboard" && !isVaultViewOpen
    val homeVisible = dashboardVisible && dashboardTab == "home"
    val libraryVisible = dashboardVisible && dashboardTab == "library"
    val postureVisible = route == "posture"

    return DeviceServiceDemand(
        telemetry = homeVisible || postureVisible,
        sensors = libraryVisible
    )
}
