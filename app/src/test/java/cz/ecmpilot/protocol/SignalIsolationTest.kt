package cz.ecmpilot.protocol

import com.google.gson.JsonParser
import cz.ecmpilot.model.*
import org.junit.Assert.*
import org.junit.Test

class SignalIsolationTest {
    private fun packet(body: String,seq: Int=1)=JsonParser.parseString("""{"v":0,"type":"status","gw":"test","boot":"${"0".repeat(32)}","reply_to":"${"a".repeat(32)}","seq":$seq,"now_ms":1000,$body}""").asJsonObject
    private fun parse(body: String)=Protocol.parse(packet(body).toString().toByteArray(),2000,10)
    private val energy=""""energy":{"sequence":4,"epoch":1,"age_ms":50,"continuous":true,"used_wh":254,"recovered_wh":0,"balance_wh":-2,"raw":[3,3,127,12,96]}"""
    @Test fun malformedInfoReadingsDoNotAffectOtherReadingsOrFlags() {
        for(bad in listOf("true","\"bad\"","{}","[]","1e400","null")) {
            val state=parse(""""state":{"soc_pct":{"value":$bad,"age_ms":0},"outside_c":{"value":6,"age_ms":20},"vehicle":{"awake":true,"age_ms":0},"bsi":{"power_management":"bad","age_ms":0}}""").state!!
            assertNull(state.reading("soc_pct")!!.value)
            assertEquals(6.0,state.reading("outside_c")!!.value!!,0.0)
            assertEquals(true,state.awake);assertNull(state.bsi!!.powerManagement)
        }
        val state=parse(""""state":{"soc_pct":[],"outside_c":{"value":6,"age_ms":0}}""").state!!
        assertNull(state.reading("soc_pct")!!.value);assertNotNull(state.reading("outside_c")!!.value)
    }
    @Test fun invalidAgeCannotBorrowTheFreshAgeOfAnotherSignal() {
        val state=parse(""""state":{"soc_pct":{"value":60,"age_ms":1e100},"charge":{"remaining_min":120,"remaining_age_ms":"bad","power_kw":2.5,"age_ms":0}}""").state!!
        assertNull(state.reading("soc_pct")!!.value)
        assertNull(state.charge.remainingStamp.age(2000))
        assertEquals(120.0,state.charge.remainingMin!!,0.0)
        assertEquals(2.5,state.charge.powerKw!!,0.0)
        assertTrue(state.charge.stamp.fresh(2000))
    }
    @Test fun incompleteObdPageKeepsEveryValidSignalAndInvalidatesMissingOnes() {
        val status=parse(""""obd":{"page":0,"pages":5,"readings":{"energy_remaining_kwh":{"value":3.698,"age_ms":100},"soc_pct":{"value":12,"age_ms":100},"voltage_v":{"value":"bad","age_ms":100},"current_a":[],"future_field":{"value":2}}},"state":{"outside_c":{"value":6,"age_ms":0}}""")
        val obd=status.obd!!.readings
        assertEquals(3.698,obd.getValue("energy_remaining_kwh").value!!,0.0)
        assertEquals(12.0,obd.getValue("soc_pct").value!!,0.0)
        for(key in listOf("voltage_v","current_a","energy_total_kwh"))assertNull(obd.getValue(key).value)
        assertFalse("future_field" in obd);assertNotNull(status.state!!.reading("outside_c")!!.value)
    }
    @Test fun invalidHistorySlotAndDoorMaskDoNotEraseValidNeighbours() {
        val d=parse(""""details":{"body":{"open_mask":"bad","known_mask":31,"locking_state":3,"age_ms":0},"trips":{"avg1":{"value":18,"age_ms":0},"avg2":false,"history":[18,"bad",20,[],22,23],"history_age_ms":0}}""").details!!
        assertEquals("Unlocked",d.body!!.lockLabel);assertNull(d.body.open(0))
        assertEquals(18.0,d.trips.getValue("avg1").value!!,0.0);assertNull(d.trips.getValue("avg2").value)
        assertEquals(listOf(18.0,null,20.0,null,22.0,23.0),d.history.map {it.value})
    }
    @Test fun malformedEnergyFieldCannotRejectUnrelatedMeasurements() {
        val status=parse(energy.replace("\"balance_wh\":-2","\"balance_wh\":\"bad\"")+""", "obd":{"page":0,"pages":5,"readings":{"soc_pct":{"value":12,"age_ms":0}}},"state":{"outside_c":{"value":6,"age_ms":0}}""")
        assertNull(status.energy!!.balanceWh);assertEquals(254L,status.energy.usedWh)
        assertEquals(12.0,status.obd!!.readings.getValue("soc_pct").value!!,0.0)
        assertEquals(6.0,status.state!!.reading("outside_c")!!.value!!,0.0)
        val raw=parse(energy.replace("[3,3,127,12,96]","[true,3,127,12,96]")).energy!!
        assertNull(raw.raw[0]);assertEquals(-2L,raw.balanceWh);assertEquals(12.0,raw.relativeSocPct!!,0.0)
    }
    @Test fun invalidSectionsCannotDropTelemetryOrKeepTheirOldValuesFresh() {
        val tracker=StatusTracker()
        tracker.accept(parse(energy))
        val invalid=packet(""""energy":{"sequence":"bad"},"obd":{"page":0,"pages":5,"readings":{"soc_pct":{"value":12,"age_ms":0}}},"auto_refresh":false,"elm327":{"operation":"future"}""",2)
        val status=Protocol.parse(invalid.toString().toByteArray(),2000,10)
        assertTrue(tracker.accept(status));assertNull(tracker.energy)
        assertTrue(status.invalidSections.containsAll(listOf("energy","auto_refresh","elm327")))
        assertEquals(12.0,tracker.obd.getValue("soc_pct").value!!,0.0)
    }
    @Test fun newInvalidObservationReplacesItsCachedValueWithUnknown() {
        val tracker=StatusTracker()
        tracker.accept(parse(""""obd":{"page":0,"pages":5,"readings":{"soc_pct":{"value":12,"age_ms":0}}}"""))
        val status=packet(""""obd":{"page":0,"pages":5,"readings":{"soc_pct":{"value":true,"age_ms":0},"voltage_v":{"value":377,"age_ms":10}}}""",2)
        tracker.accept(Protocol.parse(status.toString().toByteArray(),2000,10))
        assertNull(tracker.obd.getValue("soc_pct").value)
        assertEquals(377.0,tracker.obd.getValue("voltage_v").value!!,0.0)
    }
    @Test fun invalidProgramSlotDoesNotDisableParsingOfItsNeighbours() {
        val p=parse(""""programs":{"rev":2,"slots":[{"raw":123,"age_ms":0},true,{"raw":"bad","age_ms":0},{"raw":456,"age_ms":50}]}""").programs!!
        assertEquals(listOf(123,null,null,456),p.slots.map {it.raw});assertFalse(p.complete)
    }
    @Test fun badVehicleClockDoesNotEraseValidChargingSettingsOrOtherReadings() {
        for(clock in listOf("""{"local":"bad","second":0,"age_ms":0}""",
            """{"local":"2026-11-20T22:00","second":80,"age_ms":0}""",
            """{"local":"2026-11-20T22:00","second":0,"age_ms":"bad"}""")) {
            val status=parse(""""charge_schedule":{"rev":1,"enabled":false,"blocked_intervals":[],"state":"disabled","active":false,"clock":$clock},"state":{"outside_c":{"value":6,"age_ms":0}}""")
            assertNotNull(status.chargeSchedule)
            assertEquals(1L,status.chargeSchedule!!.settings.revision)
            assertNull(status.chargeSchedule.clock.local)
            assertEquals(6.0,status.state!!.reading("outside_c")!!.value!!,0.0)
        }
    }

}
