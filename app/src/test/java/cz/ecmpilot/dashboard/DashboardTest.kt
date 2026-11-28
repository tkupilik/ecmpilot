package cz.ecmpilot.dashboard

import cz.ecmpilot.model.*
import org.junit.Assert.*
import org.junit.Test

class DashboardTest {
    @Test fun restoreFiltersUnknownAndDuplicateValuesAndCapsEachPage() {
        val ids=DashboardCatalog.all.map { it.id }
        val restored=DashboardPages.restore(listOf(listOf("unknown",ids[0],ids[0])+ids,null))
        assertEquals(10,restored[0].size);assertEquals(restored[0].distinct(),restored[0])
        assertEquals(1,restored.size)
        assertEquals(ids.size,ids.distinct().size)
    }
    @Test fun pagesCannotBeEmptyAndSelectionAndOrderAreIndependent() {
        val first=DashboardCatalog.defaults[0].first()
        var pages=listOf(listOf(first))
        assertEquals(pages,DashboardPages.select(pages,0,first,false))
        val another=DashboardCatalog.defaults[0][1]
        pages=DashboardPages.select(pages,0,another,true)
        assertEquals(listOf(another,first),DashboardPages.move(pages,0,another,-1)[0])
        assertEquals(pages,DashboardPages.select(pages,1,another,true))
    }
    private fun state(now: Long=1000, connected: Boolean=true): PilotState {
        val stamp=Stamp(0,1000)
        return PilotState(Settings(),nowMs=now,connected=connected,vehicle=VehicleState(
            readings=mapOf("soc_pct" to Reading(57.0,stamp)),vehicleStamp=stamp,
            climate=Climate("off",null,stamp),charge=Charge(state="charging",remainingMin=60.0,stamp=stamp)),
            obd=mapOf("cell_min_v" to Reading(3.847,stamp),"battery_average_c" to Reading(8.25,stamp)))
    }
    @Test fun infoAndObdShareFormattingAndPreserveSourceFreshness() {
        val ids=listOf("soc_pct","obd.cell_min_v","obd.battery_average_c","charging","remaining")
        val values=DashboardCatalog.snapshot(state(),ids).values
        assertEquals(listOf("57","3.847","8.3","Charging","60"),values.map { it.formatted() })
        assertTrue(values.none { it.stale })
        assertTrue(DashboardCatalog.snapshot(state(now=301001),ids).values.all { it.stale })
        assertTrue(DashboardCatalog.snapshot(state(connected=false),ids).values.all { it.stale })
    }
    @Test fun missingDataIsNeverInventedAndUnsignedCurrentDoesNotBecomePower() {
        val values=DashboardCatalog.snapshot(state(),listOf("obd.current_a","obd.energy_total_kwh")).values
        assertTrue(values.all { it.value==null && it.formatted()=="-" })
        assertFalse("battery_power" in DashboardCatalog.byId)
    }
    @Test fun geometryFitsFullAndSplitDisplays() {
        for (width in listOf(320f,800f)) {
            val tiles=DashboardLayout.tiles(width,400f,10,10f)
            assertEquals(10,tiles.size)
            assertTrue(tiles.all { it.left>=0 && it.top>=0 && it.right<=width+.01f && it.bottom<=400.01f })
        }
        assertEquals(2,DashboardLayout.tiles(800f,400f,10,10f).map { it.top }.distinct().size)
    }
    @Test fun hvacDoesNotPresentUnsupportedFieldsOrGuessOperatingMode() {
        val snapshot=DashboardCatalog.snapshot(state(),DashboardCatalog.defaults[0])
        assertNull(snapshot.hvac!!.mode)
        assertTrue(snapshot.hvac.equipment.isEmpty())
        assertEquals(setOf("hvac_upstream_c","airflow_gps","evaporator_c","evaporator_setpoint_c","heater_outlet_c","heater_setpoint_c"),snapshot.hvac.readings.keys)
        assertFalse("obd.compressor_current_a" in DashboardCatalog.byId)
        assertFalse("obd.coolant_c" in DashboardCatalog.byId)
        assertFalse("obd.short_loop_c" in DashboardCatalog.byId)
    }
    @Test fun historyZoomDefaultsToTwoHundredAndMigratesOldSelections() {
        assertEquals(listOf(200,500),HistoryDistances.options)
        assertEquals(200,DisplaySettings(DashboardCatalog.defaults).distanceKm)
        for(old in listOf(0,50,100))assertEquals(200,HistoryDistances.restore(old))
        assertEquals(500,HistoryDistances.restore(500))
        val points=List(600) {i -> ConsumptionPoint(1001.0+i,20.0,1,0)}
        val w=DistanceWindow.of(points,500)
        assertEquals(1100.0,w.start,0.0);assertEquals(1600.0,w.end,0.0)
    }
    @Test fun sidebarUsesInfoSocAndTheFirstVehicleHistorySlotWithIndependentAges() {
        val fresh=Reading(18.3,Stamp(0,1000))
        val s=state().copy(details=VehicleDetails(null,emptyMap(),listOf(fresh,Reading(40.0,Stamp(0,1000)))))
        val data=DashboardCatalog.snapshot(s,emptyList()).consumption!!
        assertEquals(57.0,data.soc!!.value!!,0.0)
        assertEquals(18.3,data.recentConsumption!!.value!!,0.0)
        assertFalse(data.soc.stale);assertFalse(data.recentConsumption.stale)
        val old=s.copy(details=s.details!!.copy(history=listOf(fresh.copy(stamp=Stamp(400000,1000)))))
        val stale=DashboardCatalog.snapshot(old,emptyList()).consumption!!
        assertTrue(stale.recentConsumption!!.stale);assertFalse(stale.soc!!.stale)
        val missing=DashboardCatalog.snapshot(state(),emptyList()).consumption!!
        assertNull(missing.recentConsumption!!.value)
    }
}
