package com.example.data.device

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceServiceDemandTest {

    @Test
    fun homeRequestsTelemetryButNotCompassSensors() {
        assertEquals(
            DeviceServiceDemand(telemetry = true, sensors = false),
            demand(route = "dashboard", tab = "home")
        )
    }

    @Test
    fun libraryRequestsCompassSensorsButNotHomeTelemetry() {
        assertEquals(
            DeviceServiceDemand(telemetry = false, sensors = true),
            demand(route = "dashboard", tab = "library")
        )
    }

    @Test
    fun settingsAndOtherDashboardTabsRequestNeitherService() {
        listOf("settings", "chat", "academy", "resources").forEach { tab ->
            assertEquals(
                "Unexpected service demand for $tab",
                DeviceServiceDemand(telemetry = false, sensors = false),
                demand(route = "dashboard", tab = tab)
            )
        }
    }

    @Test
    fun securityPostureKeepsNetworkTelemetryAvailable() {
        assertEquals(
            DeviceServiceDemand(telemetry = true, sensors = false),
            demand(route = "posture")
        )
    }

    @Test
    fun vaultAndPinOverlayStopDashboardServices() {
        assertEquals(
            DeviceServiceDemand(telemetry = false, sensors = false),
            demand(route = "dashboard", tab = "home", vaultOpen = true)
        )
        assertEquals(
            DeviceServiceDemand(telemetry = false, sensors = false),
            demand(route = "dashboard", tab = "library", pinOverlay = true)
        )
    }

    @Test
    fun lockedPinSessionStopsAllDeviceServicesOnEveryRoute() {
        assertEquals(
            DeviceServiceDemand(telemetry = false, sensors = false),
            demand(route = "dashboard", tab = "home", pinEnabled = true, pinUnlocked = false)
        )
        assertEquals(
            DeviceServiceDemand(telemetry = false, sensors = false),
            demand(route = "posture", pinEnabled = true, pinUnlocked = false)
        )
    }

    private fun demand(
        route: String?,
        tab: String = "home",
        vaultOpen: Boolean = false,
        pinOverlay: Boolean = false,
        pinEnabled: Boolean = false,
        pinUnlocked: Boolean = true
    ) = resolveDeviceServiceDemand(
        route = route,
        dashboardTab = tab,
        isVaultViewOpen = vaultOpen,
        isPinOverlayVisible = pinOverlay,
        appPinEnabled = pinEnabled,
        appPinUnlocked = pinUnlocked
    )
}
