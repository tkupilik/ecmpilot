package cz.ecmpilot

import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import androidx.test.platform.app.InstrumentationRegistry
import cz.ecmpilot.dashboard.*
import cz.ecmpilot.model.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class EnergyDashboardRenderTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun renderAllEnergyViewsAndHostSwipe() {
        val points=List(180) { i ->
            val net=180.0+80*kotlin.math.sin(i/7.0)
            ConsumptionPoint(1001.0+i+(if(i>=40)3 else 0),net/10,if(i<90)1 else 2,0,1.0,net+30,30.0,net,
                if(i<10)null else (3_600_000/(70+20*kotlin.math.sin(i/18.0))).toLong())
        }
        val energy=Reading(24.0,Stamp(0,0))
        val base=DashboardCatalog.empty()
        val snapshot=base.copy(demo=true,consumption=ConsumptionDisplay(points,
            ConsumptionMath.estimate(points,energy,0,true),
            MetricValue("energy","Remaining energy",24.0,"kWh",2,false),
            ConsumptionMath.totals(points.takeLast(73),100).copy(measuredIntervals=73,
                startedAt=System.currentTimeMillis()-45*60_000,endedAt=System.currentTimeMillis()),
            soc=MetricValue("soc_pct","Battery SOC",57.0,"%",0),
            recentConsumption=MetricValue("consumption_history_1","Last 5 min",18.3,"kWh/100 km",1)))
        val painter=DashboardPainter()
        val overview=Bitmap.createBitmap(1000,500,Bitmap.Config.ARGB_8888)
        val demoValues=listOf(
            MetricValue("soc_pct","SOC",64.0,"%",0),
            MetricValue("obd.energy_remaining_kwh","Remaining energy",23.56,"kWh",2),
            MetricValue("obd.battery_average_c","Average temperature",13.0,"\u00b0C"),
            MetricValue("aux_battery_voltage_v","12V voltage",12.6,"V"),
            MetricValue("obd.inverter_c","Inverter temperature",26.0,"\u00b0C"),
            MetricValue("range_km","Range",150.0,"km",0),
            MetricValue("outside_c","Ambient temperature",2.5,"\u00b0C"),
            MetricValue("aux_battery_soc_pct","12V SOC",90.0,"%",0),
            MetricValue("instant","Instant consumption",18.4,"kWh/100 km"),
            MetricValue("avg1","Average consumption",17.2,"kWh/100 km",stale=true))
        painter.render(Canvas(overview),Rect(0,0,1000,500),TelemetrySnapshot(demoValues,demo=true),1.05f)
        File(context.getExternalFilesDir(null),"overview-colors.png").outputStream().use {
            check(overview.compress(Bitmap.CompressFormat.PNG,100,it))
        }
        repeat(3) { view ->
            val bitmap=Bitmap.createBitmap(1000,500,Bitmap.Config.ARGB_8888)
            painter.render(Canvas(bitmap),Rect(0,0,1000,500),snapshot,1.05f,page=1,distanceKm=200,consumptionView=view)
            File(context.getExternalFilesDir(null),"energy-redesign-$view.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            assertTrue(painter.hit(840f,460f) is DashboardAction.Distance)
        }
        val history=Bitmap.createBitmap(1000,500,Bitmap.Config.ARGB_8888)
        painter.render(Canvas(history),Rect(0,0,1000,500),snapshot,1.05f,page=1,distanceKm=200,consumptionView=2)
        File(context.getExternalFilesDir(null),"history-continuity-speed.png").outputStream().use {
            check(history.compress(Bitmap.CompressFormat.PNG,100,it))
        }
        val wideHistory=Bitmap.createBitmap(1000,500,Bitmap.Config.ARGB_8888)
        painter.render(Canvas(wideHistory),Rect(0,0,1000,500),snapshot,1.05f,page=1,distanceKm=500,consumptionView=2)
        File(context.getExternalFilesDir(null),"history-500km.png").outputStream().use {
            check(wideHistory.compress(Bitmap.CompressFormat.PNG,100,it))
        }
        val still=Bitmap.createBitmap(1000,500,Bitmap.Config.ARGB_8888)
        val moving=Bitmap.createBitmap(1000,500,Bitmap.Config.ARGB_8888)
        painter.render(Canvas(still),Rect(0,0,1000,500),snapshot,1.05f,page=1,consumptionView=1)
        painter.render(Canvas(moving),Rect(0,0,1000,500),snapshot,1.05f,page=1,consumptionView=1,consumptionOffset=-340f)
        assertFalse(still.sameAs(moving))
        for(x in 785 until 1000 step 5)for(y in 0 until 500 step 5)assertEquals(still.getPixel(x,y),moving.getPixel(x,y))
        File(context.getExternalFilesDir(null),"energy-swipe.png").outputStream().use {
            check(moving.compress(Bitmap.CompressFormat.PNG,100,it))
        }
    }
    @Test fun consumptionButtonCyclesAndEnteringPreservesTheView() {
        // Isolate preferences from the installed app and its live dashboard session.
        val isolated=object : android.content.ContextWrapper(context) {
            override fun getSharedPreferences(name: String,mode: Int)=super.getSharedPreferences("cycle-test-$name",mode)
        }
        isolated.getSharedPreferences("dashboard",0).edit().clear().commit()
        try {
            val settings=DashboardSettings(isolated)
            settings.consumptionView(2)
            settings.activateTab(1,car=true)
            assertEquals(2,settings.state.value.consumptionView)
            repeat(3) { expected ->
                settings.activate(DashboardAction.Tab(1),car=true)
                assertEquals(expected,settings.state.value.consumptionView)
            }
            settings.activateTab(2,car=true)
            settings.activateTab(1,car=true)
            assertEquals(2,settings.state.value.consumptionView)
            settings.activateTab(1)
            assertEquals(2,settings.state.value.consumptionView)
            settings.activateTab(1)
            assertEquals(0,settings.state.value.consumptionView)
            assertEquals(1,settings.state.value.carPage)
        } finally { isolated.getSharedPreferences("dashboard",0).edit().clear().commit() }
    }
    @Test fun legacyArchiveMigrationPreservesRawDataAndOriginalBins() {
        val name="energy-migration-check.db"
        context.deleteDatabase(name)
        try {
            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name),null).use { db ->
                db.execSQL("CREATE TABLE energy_bins (id INTEGER PRIMARY KEY,source TEXT,km REAL,distance REAL,used REAL,recovered REAL,balance REAL,segment INTEGER,recorded INTEGER)")
                db.execSQL("INSERT INTO energy_bins VALUES (1,'gw',101,1,654,20,220,1,1000)")
                db.execSQL("CREATE TABLE energy_samples (id INTEGER PRIMARY KEY,raw_used INTEGER)")
                db.execSQL("INSERT INTO energy_samples VALUES (1,63)")
                db.version=2
            }
            DashboardHistoryStore.Database(context,name).use { helper ->
                val db=helper.writableDatabase
                db.rawQuery("SELECT used,recovered,balance FROM energy_bins",null).use { c ->
                    assertTrue(c.moveToFirst());assertEquals(220.0,c.getDouble(0),0.0)
                    assertEquals(20.0,c.getDouble(1),0.0);assertEquals(200.0,c.getDouble(2),0.0)
                }
                db.rawQuery("SELECT elapsed_ms FROM energy_bins",null).use { c ->
                    assertTrue(c.moveToFirst());assertTrue(c.isNull(0))
                }
                db.rawQuery("SELECT used FROM energy_bins_legacy_v2",null).use { c ->
                    assertTrue(c.moveToFirst());assertEquals(654.0,c.getDouble(0),0.0)
                }
                db.rawQuery("SELECT raw_used,meter_version FROM energy_samples",null).use { c ->
                    assertTrue(c.moveToFirst());assertEquals(63,c.getInt(0));assertEquals(1,c.getInt(1))
                }
            }
        } finally { context.deleteDatabase(name) }
    }
    @Test fun speedMigrationPreservesSchemaThreeHistoryAndFreshDatabasesSupportTiming() {
        val name="energy-speed-migration-check.db"
        context.deleteDatabase(name)
        try {
            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name),null).use {db ->
                db.execSQL("CREATE TABLE energy_bins (id INTEGER PRIMARY KEY,source TEXT,km REAL,distance REAL,used REAL,recovered REAL,balance REAL,segment INTEGER,recorded INTEGER)")
                db.execSQL("INSERT INTO energy_bins VALUES (1,'gw',60745,1,220,20,200,1,1000)")
                db.execSQL("CREATE TABLE energy_samples (id INTEGER PRIMARY KEY,meter_version INTEGER)")
                db.execSQL("INSERT INTO energy_samples VALUES (1,2)")
                db.version=3
            }
            DashboardHistoryStore.Database(context,name).use {helper ->
                val db=helper.writableDatabase
                assertEquals(4,db.version)
                db.rawQuery("SELECT km,balance,elapsed_ms FROM energy_bins",null).use {c ->
                    assertTrue(c.moveToFirst());assertEquals(60745.0,c.getDouble(0),0.0)
                    assertEquals(200.0,c.getDouble(1),0.0);assertTrue(c.isNull(2))
                }
                db.rawQuery("SELECT meter_version FROM energy_samples",null).use {c ->
                    assertTrue(c.moveToFirst());assertEquals(2,c.getInt(0))
                }
            }
            context.deleteDatabase(name)
            DashboardHistoryStore.Database(context,name).use {helper ->
                helper.writableDatabase.execSQL("INSERT INTO energy_bins (source,km,distance,used,recovered,balance,segment,recorded,elapsed_ms) VALUES ('gw',60746,1,200,20,180,2,9999999,60000)")
                helper.readableDatabase.rawQuery("SELECT elapsed_ms FROM energy_bins",null).use {c ->
                    assertTrue(c.moveToFirst());assertEquals(60000L,c.getLong(0))
                }
            }
        } finally {context.deleteDatabase(name)}
    }
}
