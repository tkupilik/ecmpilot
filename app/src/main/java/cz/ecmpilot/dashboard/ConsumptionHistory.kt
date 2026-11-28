package cz.ecmpilot.dashboard

import cz.ecmpilot.model.*
import kotlin.math.abs

data class ConsumptionPoint(val odometerKm: Double, val consumption: Double,
    val segment: Long, val recordedAt: Long, val distanceKm: Double=1.0,
    val usedWh: Double=consumption*10*distanceKm, val recoveredWh: Double=0.0,
    val balanceWh: Double=consumption*10*distanceKm,val elapsedMs: Long?=null) {
    val startKm get()=odometerKm-distanceKm
    val averageSpeedKmh get()=elapsedMs?.takeIf { it>0 }?.let {distanceKm*3_600_000/it}
}

data class EnergyDelta(val fromKm: Double,val toKm: Double,val usedWh: Long,
    val recoveredWh: Long,val balanceWh: Long,val segment: Long,val at: Long,val elapsedMs: Long?=null) {
    val distanceKm get()=(toKm-fromKm).coerceAtLeast(0.0)
}
data class EnergyTotals(val distanceKm: Double=0.0,val usedWh: Double=0.0,
    val recoveredWh: Double=0.0,val balanceWh: Double=0.0,val startedAt: Long?=null,
    val endedAt: Long?=null,val partial: Boolean=false,val measuredIntervals: Long=0) {
    val untrackedWh get()=balanceWh-(usedWh-recoveredWh)
    val average get()=if(distanceKm>.05)balanceWh/(10*distanceKm) else null
    fun plus(d: EnergyDelta)=copy(distanceKm=distanceKm+d.distanceKm,usedWh=usedWh+d.usedWh,
        recoveredWh=recoveredWh+d.recoveredWh,balanceWh=balanceWh+d.balanceWh,measuredIntervals=measuredIntervals+1)
}

/** Uses coherent accumulated-energy observations, never instantaneous consumption. */
class ConsumptionRecorder {
    private var previous: EnergySample?=null
    private var boot: String?=null
    private var previousObservedMs: Long?=null
    private var segment=0L
    var interrupted=false; private set
    fun breakSequence() { previous=null; previousObservedMs=null; interrupted=true }
    fun accept(state: PilotState,wallTime: Long): EnergyDelta? {
        interrupted=false
        val s=state.energy
        // Keep the last observation through cached polls, missing data and
        // transport outages. Only a new sequence supplies another delta.
        if (!state.connected || state.settings.source==Source.DEMO || s==null || s.odometer?.value==null)return null
        if(s.continuous==null)return null
        val used=s.usedWh ?: return null
        val recovered=s.recoveredWh ?: return null
        val net=s.balanceWh ?: return null
        val old=previous
        if (boot==state.boot && old?.sequence==s.sequence)return null
        val km=s.odometer.value ?: return null
        val same=boot==state.boot && old!=null && old.epoch==s.epoch && s.continuous==true &&
            s.sequence>old.sequence && km>=old.odometer!!.value!! &&
            used>=old.usedWh!! && recovered>=old.recoveredWh!!
        // Recover observation time from its original age, not the polling time.
        // Invalid timing affects speed only; energy accumulation is unchanged.
        val observedMs=s.stamp.ageMs?.let {s.stamp.receivedMs-it-s.stamp.roundTripMs}
        val elapsed=previousObservedMs?.let {from -> observedMs?.minus(from)?.takeIf {it>0}}
        previous=s;boot=state.boot;previousObservedMs=observedMs
        if(!same) { segment=maxOf(segment+1,wallTime);interrupted=true;return null }
        interrupted=false
        return EnergyDelta(old!!.odometer!!.value!!,km,used-old.usedWh!!,
            recovered-old.recoveredWh!!,net-old.balanceWh!!,segment,wallTime,elapsed)
    }
}

/** Traffic-light energy stays in a distance bin; parked activity is classified by the caller. */
class EnergyBinner {
    private var pending: EnergyDelta?=null
    fun flush(): ConsumptionPoint? {
        val d=pending;pending=null
        return d?.takeIf { it.distanceKm>.049 }?.let {
            ConsumptionPoint(it.toKm,it.balanceWh/(10*it.distanceKm),it.segment,it.at,
                it.distanceKm,it.usedWh.toDouble(),it.recoveredWh.toDouble(),it.balanceWh.toDouble(),it.elapsedMs)
        }
    }
    fun accept(d: EnergyDelta): List<ConsumptionPoint> = buildList {
        if(pending?.segment!=d.segment)flush()?.let(::add)
        pending=pending?.let { it.copy(toKm=d.toKm,usedWh=it.usedWh+d.usedWh,
            recoveredWh=it.recoveredWh+d.recoveredWh,balanceWh=it.balanceWh+d.balanceWh,at=d.at,
            elapsedMs=it.elapsedMs?.let {a -> d.elapsedMs?.let {b -> a+b}}) } ?: d
        if(pending!!.distanceKm>=.999)flush()?.let(::add)
    }
}

data class ConsumptionEstimate(val average: Double?,val rangeKm: Double?,val stale: Boolean)
data class DistanceWindow(val origin: Double,val start: Double,val end: Double) {
    companion object {
        fun of(points: List<ConsumptionPoint>,km: Int): DistanceWindow {
            require(km in listOf(50,100)+HistoryDistances.options)
            val origin=points.minOfOrNull { it.odometerKm-it.distanceKm } ?: 0.0
            val last=points.lastOrNull()?.odometerKm ?: origin
            val start=maxOf(origin,last-km)
            return DistanceWindow(origin,start,start+km)
        }
    }
}
object ConsumptionMath {
    // Tolerance covers Double subtraction only, far below the 0.1 km odometer step.
    fun contiguous(a: ConsumptionPoint,b: ConsumptionPoint)=abs(a.odometerKm-b.startKm)<0.000001
    /** AA sessions mark pauses; only missing distance splits the plotted curve. */
    fun runs(points: List<ConsumptionPoint>): List<List<ConsumptionPoint>> {
        val runs=mutableListOf<MutableList<ConsumptionPoint>>()
        points.forEachIndexed {i,p ->
            if(i==0 || !contiguous(points[i-1],p))runs.add(mutableListOf())
            runs.last().add(p)
        }
        return runs
    }
    fun pauses(points: List<ConsumptionPoint>)=points.zipWithNext()
        .filter {(a,b) -> a.segment!=b.segment}.map {(_,b) -> b.startKm}
    /** Trailing distance-weighted net consumption. Only the plotted series is smoothed. */
    fun smoothed(points: List<ConsumptionPoint>, windowKm: Double=10.0): List<ConsumptionPoint> {
        require(windowKm>0)
        var first=0
        return points.mapIndexed { index,p ->
            if(index==0 || !contiguous(points[index-1],p))first=index
            val start=p.odometerKm-windowKm
            while(first<index && points[first].odometerKm<=start)first++
            var distance=0.0;var energy=0.0
            for(i in first..index) {
                val q=points[i]
                val overlap=(q.odometerKm-maxOf(start,q.odometerKm-q.distanceKm)).coerceIn(0.0,q.distanceKm)
                if(q.distanceKm>0) { distance+=overlap;energy+=q.balanceWh*overlap/q.distanceKm }
            }
            p.copy(consumption=if(distance>0)energy/(10*distance) else p.consumption)
        }
    }
    fun totals(points: List<ConsumptionPoint>,km: Int): EnergyTotals {
        val end=points.lastOrNull()?.odometerKm ?: return EnergyTotals()
        val start=end-km
        var total=EnergyTotals()
        points.forEach { p ->
            val overlap=(p.odometerKm-maxOf(start,p.odometerKm-p.distanceKm)).coerceIn(0.0,p.distanceKm)
            if(overlap>0 && p.distanceKm>0) {
                val f=overlap/p.distanceKm
                total=total.copy(distanceKm=total.distanceKm+overlap,usedWh=total.usedWh+p.usedWh*f,
                    recoveredWh=total.recoveredWh+p.recoveredWh*f,balanceWh=total.balanceWh+p.balanceWh*f,
                    measuredIntervals=total.measuredIntervals+1)
            }
        }
        return total.copy(partial=total.distanceKm<minOf(km.toDouble(),end-(points.firstOrNull()?.let {it.odometerKm-it.distanceKm} ?: end))-.1)
    }
    fun estimate(points: List<ConsumptionPoint>,energy: Reading?,nowMs: Long,connected: Boolean): ConsumptionEstimate {
        val t=totals(points,50)
        val average=t.average?.takeIf {t.distanceKm>=5 && it>0 && !t.partial}
        val kwh=energy?.value?.takeIf {it.isFinite() && it>=0}
        return ConsumptionEstimate(average,if(average!=null && kwh!=null)kwh*100/average else null,
            !connected || energy?.fresh(nowMs,300_000)!=true)
    }
}
