package cz.ecmpilot

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import cz.ecmpilot.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Demo only: the test never connects to a real gateway or vehicle. */
class GatewayApUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val repository get() = (ui.activity.application as PilotApplication).repository
    @Test fun editSaveDisableAndPreserveVehicleState() {
        val original = repository.state.value.settings
        try {
            ui.runOnUiThread { repository.saveSettings(Settings(scene = DemoScene.ASLEEP)) }
            ui.waitUntil(25000) { repository.state.value.wifiAp != null }
            ui.homeMenu("menu-dashboard").assertIsDisplayed()
            ui.homeMenu("menu-gateway").performClick()
            ui.onNodeWithTag("ap-enabled").performScrollTo().assertIsOff().performClick()
            ui.onNodeWithTag("ap-ssid").performScrollTo().performTextReplacement("My Corsa")
            ui.onNodeWithTag("ap-password").performScrollTo().performTextReplacement("new-password")
            ui.onNodeWithTag("ap-save").performScrollTo().assertIsEnabled().performClick()
            ui.waitUntil(15000) { !repository.state.value.wifiApSaving && repository.state.value.wifiAp?.ssid == "My Corsa" }
            assertTrue(repository.state.value.wifiAp!!.enabled)
            assertEquals("new-password", repository.state.value.wifiAp!!.password)
            ui.onNodeWithTag("ap-saved").performScrollTo().assertIsDisplayed()
            ui.onNodeWithTag("ap-enabled").performScrollTo().assertIsOn().performClick()
            ui.onNodeWithTag("ap-save").performScrollTo().performClick()
            ui.waitUntil(15000) { !repository.state.value.wifiApSaving && repository.state.value.wifiAp?.enabled == false }
            assertNull(repository.state.value.command)
            assertFalse(repository.state.value.vehicle!!.awake!!)
            assertFalse(repository.diagnosticText().contains("new-password"))
        } finally {
            ui.waitUntil(15000) { !repository.state.value.wifiApSaving }
            ui.runOnUiThread { repository.saveSettings(original) }
        }
    }
}
