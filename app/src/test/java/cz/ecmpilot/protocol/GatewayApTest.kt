package cz.ecmpilot.protocol

import com.google.gson.JsonObject
import cz.ecmpilot.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GatewayApTest {
    private val initial = GatewayApSettings(1, false, true, "eCMPilot", "initial-password")
    private fun packet(config: JsonObject, seq: Long = 1, boot: String = "0".repeat(32)): Status {
        val root = JsonObject().apply {
            addProperty("v", 0); addProperty("type", "status"); addProperty("gw", "test"); addProperty("boot", boot)
            addProperty("reply_to", "a".repeat(32)); addProperty("seq", seq); addProperty("now_ms", 1000); add("wifi_ap", config)
        }
        return Protocol.parse(root.toString().toByteArray(), 2000, 10)
    }
    @Test fun credentialsAreValidatedAndRedacted() {
        assertTrue(initial.valid())
        assertFalse(initial.toString().contains(initial.password))
        assertTrue(initial.copy(ssid = "č".repeat(16), password = "x".repeat(63)).valid())
        for (bad in listOf(initial.copy(ssid = ""), initial.copy(ssid = "č".repeat(17)), initial.copy(ssid = "a\nb"),
            initial.copy(password = "short"), initial.copy(password = "x".repeat(64)), initial.copy(password = "č".repeat(8)), initial.copy(revision = 0))) assertFalse(bad.valid())
    }
    @Test fun unicodeSsidUsesAsciiEscapesOnWire() {
        val config = initial.copy(ssid = "č".repeat(16))
        val bytes = Protocol.request("a".repeat(32), "wifi_ap.set", "gw", "0".repeat(32), config.args()).bytes()
        assertTrue(bytes.all { it.toInt() in 0..127 })
        assertEquals(config.ssid, com.google.gson.JsonParser.parseString(bytes.toString(Charsets.UTF_8)).asJsonObject.getAsJsonObject("args").get("ssid").asString)
    }
    @Test fun trackerKeepsSettingsOnlyWithinCurrentBoot() {
        val tracker = StatusTracker()
        assertTrue(tracker.accept(packet(initial.args(), 1)))
        assertEquals(initial, tracker.wifiAp)
        assertFalse(tracker.accept(packet(initial.copy(enabled = true).args(), 1)))
        assertEquals(initial, tracker.wifiAp)
        val status = packet(initial.args(), 1, "1".repeat(32)).copy(wifiAp = null)
        assertTrue(tracker.accept(status)); assertNull(tracker.wifiAp)
    }
    @Test fun invalidEnabledInvalidatesOnlyTheSettings() {
        val status=packet(initial.args().apply { addProperty("enabled",1) })
        assertNull(status.wifiAp);assertTrue("wifi_ap" in status.invalidSections)
    }
    @Test fun demoSaveRetryConflictAndBootFenceNeverWakeVehicle() = runBlocking {
        val demo = DemoConnection(DemoScene.ASLEEP) { 1000L }
        val id = demo.exchange(Protocol.request("a".repeat(32), "info.get"))
        assertTrue("wifi_ap" in id.info!!.fields)
        val config = demo.exchange(Protocol.request("a".repeat(32), "wifi_ap.get", id.gw, id.boot)).wifiAp!!
        val desired = config.copy(enabled = true, ssid = "My Corsa", password = "another-password", autoOff = false)
        val request = Protocol.request("a".repeat(32), "wifi_ap.set", id.gw, id.boot, desired.args())
        val saved = demo.exchange(request).wifiAp!!
        assertEquals(desired.copy(revision = saved.revision), saved)
        assertEquals(saved, demo.exchange(request).wifiAp)
        assertEquals("settings_conflict", demo.exchange(Protocol.request("a".repeat(32), "wifi_ap.set", id.gw, id.boot, config.copy(ssid = "Old editor").args())).error)
        assertEquals("wrong_boot", demo.exchange(Protocol.request("a".repeat(32), "wifi_ap.set", id.gw, "f".repeat(32), saved.args())).error)
        val state = demo.exchange(Protocol.request("a".repeat(32), "state.get", id.gw, id.boot))
        assertFalse(state.state!!.awake!!); assertNull(state.command)
    }
}
