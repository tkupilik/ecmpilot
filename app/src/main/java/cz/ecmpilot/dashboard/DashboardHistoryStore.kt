package cz.ecmpilot.dashboard

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import cz.ecmpilot.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.io.OutputStream

/** SQLite owns the archive; the GW owns counter extension and continuity. */
class DashboardHistoryStore(context: Context,states: StateFlow<PilotState>) {
    internal class Database(context: Context,name: String="dashboard-history.db"): SQLiteOpenHelper(context,name,null,4) {
        override fun onCreate(db: SQLiteDatabase) {
            upgrade(db)
            db.execSQL("ALTER TABLE energy_samples ADD COLUMN meter_version INTEGER DEFAULT 1")
            db.execSQL("ALTER TABLE energy_bins ADD COLUMN elapsed_ms INTEGER")
        }
        override fun onUpgrade(db: SQLiteDatabase,old: Int,new: Int) {
            upgrade(db)
            if(old<3) {
                // Keep the original archive for research. Legacy bins only have the old
                // gross/regen totals, so net is reconstructed as gross minus recovered.
                db.execSQL("CREATE TABLE IF NOT EXISTS energy_bins_legacy_v2 AS SELECT * FROM energy_bins")
                db.execSQL("UPDATE energy_bins SET used=balance,balance=balance-recovered")
                db.execSQL("ALTER TABLE energy_samples ADD COLUMN meter_version INTEGER DEFAULT 1")
            }
            if(old<4)db.execSQL("ALTER TABLE energy_bins ADD COLUMN elapsed_ms INTEGER")
        }
        private fun upgrade(db: SQLiteDatabase) {
            // The old instantaneous points table is deliberately preserved as legacy data.
            db.execSQL("CREATE TABLE IF NOT EXISTS energy_bins (id INTEGER PRIMARY KEY,source TEXT,km REAL,distance REAL,used REAL,recovered REAL,balance REAL,segment INTEGER,recorded INTEGER)")
            db.execSQL("CREATE INDEX IF NOT EXISTS energy_bins_source ON energy_bins(source,id)")
            db.execSQL("CREATE TABLE IF NOT EXISTS energy_samples (id INTEGER PRIMARY KEY,source TEXT,boot TEXT,session INTEGER,recorded INTEGER,sequence INTEGER,epoch INTEGER,age_ms INTEGER,continuous INTEGER,km REAL,odo_age_ms INTEGER,used INTEGER,recovered INTEGER,balance INTEGER,raw_used INTEGER,raw_balance INTEGER,raw_recovered INTEGER,raw_byte4 INTEGER,raw_relative_soc INTEGER)")
        }
    }
    private sealed interface Event {
        data class State(val state: PilotState): Event
        data class Aa(val connected: Boolean): Event
    }
    private val db=Database(context.applicationContext)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val events=Channel<Event>(Channel.UNLIMITED)
    private val mutable=MutableStateFlow<List<ConsumptionPoint>>(emptyList())
    private val mutableTrip=MutableStateFlow(EnergyTotals())
    val points=mutable.asStateFlow()
    val trip=mutableTrip.asStateFlow()
    private var source: String?=null
    private var aa=false
    private var session=0L
    private var recorder=ConsumptionRecorder()
    private var binner=EnergyBinner()
    private var driving=false
    private var lastLogged: String?=null
    init {
        scope.launch { states.collect { events.send(Event.State(it)) } }
        scope.launch {
            for(event in events)try {
                when(event) {
                    is Event.Aa -> if(aa!=event.connected) {
                        aa=event.connected
                        if(aa) {
                            session=System.currentTimeMillis()
                            mutableTrip.value=EnergyTotals(startedAt=session)
                        } else {
                            flush();mutableTrip.value=mutableTrip.value.copy(endedAt=System.currentTimeMillis())
                        }
                        recorder.breakSequence()
                    }
                    is Event.State -> observe(event.state)
                }
            } catch(e:android.database.SQLException) {
                android.util.Log.w("EnergyHistory","Energy archive unavailable",e)
                mutableTrip.value=mutableTrip.value.copy(partial=true)
            }
        }
    }
    fun setAaConnected(connected: Boolean) { events.trySend(Event.Aa(connected)) }
    private fun flush() { binner.flush()?.let(::saveBin) }
    private fun observe(s: PilotState) {
        val key=if(s.settings.source==Source.DEMO) "demo" else s.gatewayId ?: s.settings.gatewayId.takeIf {it.isNotBlank()}
        if(key!=source) {
            val changedGateway=source!=null
            flush();source=key;recorder=ConsumptionRecorder();binner=EnergyBinner();driving=false;lastLogged=null
            mutable.value=if(key=="demo")demoPoints else if(key==null)emptyList() else load(key)
            if(aa)mutableTrip.value=EnergyTotals(startedAt=session,partial=changedGateway)
        }
        if(key==null || key=="demo")return
        val sample=s.energy
        if(sample!=null) {
            val signature="${s.boot}/${sample.sequence}"
            if(signature!=lastLogged) { log(s,key,sample);lastLogged=signature }
        }
        val d=recorder.accept(s,System.currentTimeMillis())
        if(d==null) {
            if(recorder.interrupted) { flush();driving=false;if(aa && (mutableTrip.value.distanceKm>0 || mutableTrip.value.usedWh>0))mutableTrip.value=mutableTrip.value.copy(partial=true) }
            return
        }
        val charging=s.vehicle?.charge?.state in setOf("charging","fast_charging")
        if(aa && !charging)mutableTrip.value=mutableTrip.value.plus(d)
        val parked=s.vehicle?.parked
        if(charging || parked==true) { flush();driving=false;return }
        if(d.distanceKm>.001)driving=true
        if(driving)binner.accept(d).forEach(::saveBin)
    }
    private fun saveBin(p: ConsumptionPoint) {
        val key=source?.takeUnless {it=="demo"} ?: return
        db.writableDatabase.insertOrThrow("energy_bins",null,ContentValues().apply {
            put("source",key);put("km",p.odometerKm);put("distance",p.distanceKm)
            put("used",p.usedWh);put("recovered",p.recoveredWh);put("balance",p.balanceWh)
            put("segment",p.segment);put("recorded",p.recordedAt)
            put("elapsed_ms",p.elapsedMs)
        })
        db.writableDatabase.execSQL("DELETE FROM energy_bins WHERE source=? AND id NOT IN (SELECT id FROM energy_bins WHERE source=? ORDER BY id DESC LIMIT 6000)",arrayOf(key,key))
        mutable.value=(mutable.value+p).takeLast(6000)
    }
    private fun load(key: String): List<ConsumptionPoint> = db.readableDatabase.rawQuery("SELECT km,distance,used,recovered,balance,segment,recorded,elapsed_ms FROM (SELECT * FROM energy_bins WHERE source=? ORDER BY id DESC LIMIT 6000) ORDER BY id",arrayOf(key)).use { c ->
        buildList { while(c.moveToNext())add(ConsumptionPoint(c.getDouble(0),c.getDouble(4)/(10*c.getDouble(1)),c.getLong(5),c.getLong(6),c.getDouble(1),c.getDouble(2),c.getDouble(3),c.getDouble(4),if(c.isNull(7))null else c.getLong(7))) }
    }
    private fun log(s: PilotState,key: String,e: EnergySample) {
        db.writableDatabase.insertOrThrow("energy_samples",null,ContentValues().apply {
            put("source",key);put("boot",s.boot);put("session",if(aa)session else 0L);put("recorded",System.currentTimeMillis())
            put("sequence",e.sequence);put("epoch",e.epoch);put("age_ms",e.stamp.age(s.nowMs));put("continuous",e.continuous?.let {if(it)1 else 0})
            put("km",e.odometer?.value);put("odo_age_ms",e.odometer?.stamp?.age(s.nowMs))
            put("used",e.usedWh);put("recovered",e.recoveredWh);put("balance",e.balanceWh)
            put("meter_version",2)
            listOf("raw_used","raw_balance","raw_recovered","raw_byte4","raw_relative_soc").forEachIndexed { i,name ->put(name,e.raw[i]) }
        })
        if(e.sequence%120==0L)db.writableDatabase.execSQL("DELETE FROM energy_samples WHERE id < (SELECT COALESCE(MAX(id),0)-200000 FROM energy_samples)")
    }
    suspend fun export(output: OutputStream)=withContext(Dispatchers.IO) {
        output.bufferedWriter().use { w ->
            db.readableDatabase.rawQuery("SELECT *,raw_relative_soc*0.125 AS relative_soc_pct FROM energy_samples ORDER BY id",null).use { c ->
                w.appendLine(c.columnNames.joinToString(","))
                while(c.moveToNext())w.appendLine((0 until c.columnCount).joinToString(",") { i ->
                    if(c.isNull(i)) "" else "\""+c.getString(i).replace("\"","\"\"")+"\""
                })
            }
        }
    }
    companion object {
        val demoPoints=List(180) { i ->
            val used=210.0+35*kotlin.math.sin(i/13.0)
            val recovered=35.0+15*kotlin.math.sin(i/7.0)
            ConsumptionPoint(42811.0+i,(used-recovered)/10,if(i<90)1 else 2,i*60_000L,1.0,used,recovered,used-recovered,
                (3_600_000/(70+25*kotlin.math.sin(i/18.0))).toLong())
        }
        val demoTrip=ConsumptionMath.totals(demoPoints.takeLast(42),50).copy(startedAt=System.currentTimeMillis()-58*60_000)
    }
}
