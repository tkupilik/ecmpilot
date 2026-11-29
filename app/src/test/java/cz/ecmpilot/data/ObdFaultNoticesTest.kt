package cz.ecmpilot.data

import cz.ecmpilot.model.*
import org.junit.Assert.*
import org.junit.Test

class ObdFaultNoticesTest {
    private val timeout = ObdFault(4, 263, "initialize", "ATI")
    private fun status(fault: ObdFault? = null) = ElmStatus(1,
        ObdAdapter("00:10:CC:4F:36:03", "public"), false, 1, 1, 5, 4, emptyList(), fault)

    @Test fun warnsOnceAcrossRetriesRecoveryAndAnotherFailure() {
        val session = ObdFaultNotices()
        assertNull(session.observe(status()))
        assertTrue(session.observe(status(timeout))!!.contains("not responding"))
        repeat(10) { assertNull(session.observe(status(timeout))) }
        assertNull(session.observe(status()))
        assertNull(session.observe(status(ObdFault(5,531,"connect",""))))
        // A fresh process/session can notify, rather than persisting a dismissal forever.
        assertNotNull(ObdFaultNotices().observe(status(timeout)))
    }

    @Test fun unconfiguredAdapterAndQuietBusDoNotConsumeTheNotice() {
        val session = ObdFaultNotices()
        assertNull(session.observe(status(timeout).copy(adapter = null)))
        assertNull(session.observe(status().copy(result = 3)))
        assertNotNull(session.observe(status(timeout)))
    }

    @Test fun separatesConnectionFailuresFromMissingAtReplies() {
        assertTrue(ObdFault(5,531,"connect","").message.contains("could not connect"))
        assertFalse(ObdFault(5,531,"connect","").message.contains("not responding"))
        for (stage in listOf("initialize", "filter", "stop")) {
            val text = timeout.copy(stage = stage).message
            assertTrue(text.contains("switching the adapter off and on"))
            assertTrue(text.contains("Other vehicle functions remain available"))
        }
    }

    @Test fun warningNeverBlocksVehicleControlsOrChangesCommandState() {
        val initial = PilotState(Settings(source = Source.DEMO), connected = true,
            info = GatewayInfo("test", "lab-plain", null, emptySet(),
                mapOf("vehicle.refresh" to Operation(verified = true, confirmation = true))))
        val warned = initial.copy(elm = status(timeout), obdWarning = timeout.message)
        assertTrue(initial.controlReady("refresh"))
        assertTrue(warned.controlReady("refresh"))
        assertEquals(initial.command, warned.command)
        assertEquals(initial.connected, warned.connected)
    }
}
