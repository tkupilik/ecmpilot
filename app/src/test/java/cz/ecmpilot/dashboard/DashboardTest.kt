package cz.ecmpilot.dashboard

import cz.ecmpilot.model.*
import org.junit.Assert.*
import org.junit.Test

class DashboardTest {
    @Test fun restoreFiltersUnknownAndDuplicateValuesAndCapsEachPage() {
        val ids=DashboardCatalog.all.map { it.id }
        val restored=DashboardPages.restore(listOf(listOf("unknown",ids[0],ids[0])+ids,null))
        assertEquals(8,restored[0].size);assertEquals(restored[0].distinct(),restored[0])
        assertEquals(DashboardCatalog.defaults[1],restored[1])
        assertEquals(ids.size,ids.distinct().size)
    }
    @Test fun pagesCannotBeEmptyAndSelectionAndOrderAreIndependent() {
        val first=DashboardCatalog.defaults[0].first()
        var pages=listOf(listOf(first),DashboardCatalog.defaults[1])
        assertEquals(pages,DashboardPages.select(pages,0,first,false))
        val another=DashboardCatalog.defaults[0][1]
        pages=DashboardPages.select(pages,0,another,true)
        assertEquals(listOf(another,first),DashboardPages.move(pages,0,another,-1)[0])
        assertEquals(DashboardCatalog.defaults[1],pages[1])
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
            val tiles=DashboardLayout.tiles(width,400f,8,10f)
            assertEquals(8,tiles.size)
            assertTrue(tiles.all { it.left>=0 && it.top>=0 && it.right<=width+.01f && it.bottom<=400.01f })
        }
    }
}
