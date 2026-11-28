package cz.ecmpilot.dashboard

import cz.ecmpilot.model.*
import org.junit.Assert.*
import org.junit.Test

class ConsumptionHistoryTest {
    private fun state(km: Double,seq: Long,used: Long=0,recovered: Long=0,balance: Long=used-recovered,
        epoch: Long=1,connected: Boolean=true,age: Long=0,boot: String="boot"): PilotState {
        val stamp=Stamp(age,seq*1000)
        return PilotState(Settings(source=Source.UDP),nowMs=seq*1000,connected=connected,boot=boot,
            energy=EnergySample(seq,epoch,true,used,recovered,balance,listOf(0,0,127,63,504),stamp,Reading(km,stamp)))
    }
    @Test fun instantaneousConsumptionAndSixVehicleSlotsNeverDriveNewHistory() {
        val recorder=ConsumptionRecorder()
        assertNull(recorder.accept(state(100.0,1),1000))
        val d=recorder.accept(state(101.0,2,used=230,recovered=30,balance=200),2000)!!
        val p=EnergyBinner().accept(d).single()
        assertEquals(20.0,p.consumption,0.00001)
        assertEquals(230.0,p.usedWh,0.0)
        assertEquals(30.0,p.recoveredWh,0.0)
    }
    @Test fun duplicatesDoNotCountAndStationaryEnergyWaitsForDistance() {
        val r=ConsumptionRecorder();val b=EnergyBinner()
        assertNull(r.accept(state(100.0,1),1000))
        val first=r.accept(state(100.0,2,used=10),2000)!!
        assertTrue(b.accept(first).isEmpty())
        assertNull(r.accept(state(100.0,2,used=10),2000))
        val moving=r.accept(state(101.0,3,used=210),3000)!!
        assertEquals(21.0,b.accept(moving).single().consumption,0.00001)
    }
    @Test fun agesCachedPollsAndOutagesDoNotDiscardPreviousObservation() {
        val r=ConsumptionRecorder()
        assertNull(r.accept(state(100.0,1),1000))
        assertEquals(20L,r.accept(state(100.1,2,used=20,age=300_000),2000)!!.usedWh)
        assertNull(r.accept(state(100.1,2,used=20,age=600_000),3000))
        assertFalse(r.interrupted)
        assertNull(r.accept(state(100.1,2,used=20,connected=false),4000))
        assertNull(r.accept(state(100.1,2).copy(energy=null),5000))
        val resumed=r.accept(state(103.2,3,used=640,age=600_000),6000)!!
        assertEquals(620L,resumed.usedWh)
        assertEquals(3.1,resumed.distanceKm,.00001)
    }
    @Test fun missingCounterDoesNotDiscardTheLastUsableEnergyBaseline() {
        val r=ConsumptionRecorder()
        r.accept(state(100.0,2),1000)
        val invalid=state(101.0,4,used=200)
        assertNull(r.accept(invalid.copy(energy=invalid.energy!!.copy(usedWh=null)),2000))
        assertFalse(r.interrupted)
        val recovered=r.accept(state(102.0,6,used=400),3000)!!
        assertEquals(400L,recovered.usedWh);assertEquals(400L,recovered.balanceWh)
        assertEquals(2.0,recovered.distanceKm,0.0)
    }
    @Test fun newMeterEpochOrBootStartsANewBaseline() {
        val r=ConsumptionRecorder()
        assertNull(r.accept(state(100.0,1),1000))
        assertNotNull(r.accept(state(100.3,4,used=60),4000))
        assertNull(r.accept(state(100.4,5,used=80,epoch=2),5000))
        assertNull(r.accept(state(100.5,6,used=0,boot="new"),6000))
    }
    @Test fun recoveredEnergyAndUntrackedBalanceRetainSigns() {
        val t=EnergyTotals(distanceKm=1.0,usedWh=100.0,recoveredWh=200.0,balanceWh=-80.0)
        assertEquals(-8.0,t.average!!,0.0)
        assertEquals(20.0,t.untrackedWh,0.0)
    }
    @Test fun regenerationCanDecreaseNetWhileMonotonicTotalsRemainValid() {
        val r=ConsumptionRecorder()
        assertNull(r.accept(state(100.0,2,used=200,recovered=20,balance=180),1000))
        val d=r.accept(state(100.1,4,used=200,recovered=40,balance=160),2000)!!
        assertEquals(0L,d.usedWh);assertEquals(20L,d.recoveredWh);assertEquals(-20L,d.balanceWh)
    }
    @Test fun plotUsesTrailingTenKmWithoutChangingStoredTotals() {
        val points=List(20) { i -> ConsumptionPoint(101.0+i,if(i==10)100.0 else 10.0,1,0) }
        val smooth=ConsumptionMath.smoothed(points)
        assertEquals(10.0,smooth[9].consumption,0.0)
        assertEquals(19.0,smooth[10].consumption,0.00001)
        assertEquals(19.0,smooth[19].consumption,0.00001)
        assertEquals(100.0,points[10].consumption,0.0)
        assertEquals(points[10].balanceWh,smooth[10].balanceWh,0.0)
        assertEquals(10.0,ConsumptionMath.smoothed(points+ConsumptionPoint(121.0,10.0,1,0)).last().consumption,0.0)
    }
    @Test fun smoothingWeightsDistanceClipsBoundaryAndRestartsAtMissingDistance() {
        val points=listOf(ConsumptionPoint(102.0,10.0,1,0,2.0),
            ConsumptionPoint(110.0,30.0,1,0,8.0),ConsumptionPoint(112.0,20.0,1,0,2.0),
            ConsumptionPoint(120.0,-10.0,2,0,1.0))
        val smooth=ConsumptionMath.smoothed(points)
        assertEquals(26.0,smooth[1].consumption,0.00001)
        assertEquals(28.0,smooth[2].consumption,0.00001)
        assertEquals(-10.0,smooth[3].consumption,0.00001)
    }
    @Test fun aaPauseMarksTheBoundaryWithoutSplittingContiguousDistanceOrSmoothing() {
        // Road capture: 60745.0 km before and after a 134-second AA interruption.
        val points=List(10) {i -> ConsumptionPoint(60736.0+i,10.0,1,0)}+
            ConsumptionPoint(60746.0,100.0,2,134000)
        assertEquals(1,ConsumptionMath.runs(points).size)
        assertEquals(listOf(60745.0),ConsumptionMath.pauses(points))
        assertEquals(19.0,ConsumptionMath.smoothed(points).last().consumption,0.00001)
        assertEquals(100.0,points.last().consumption,0.0)
        assertFalse(ConsumptionMath.totals(points,50).partial)
    }
    @Test fun missingDistanceSplitsHistoryEvenWithinTheSameAaSession() {
        val points=listOf(ConsumptionPoint(100.0,10.0,1,0),ConsumptionPoint(101.1,30.0,1,0))
        assertEquals(2,ConsumptionMath.runs(points).size)
        assertEquals(30.0,ConsumptionMath.smoothed(points).last().consumption,0.0)
        assertTrue(ConsumptionMath.contiguous(points[0],points[1].copy(odometerKm=101.0)))
    }
    private fun timed(km: Double,seq: Long,received: Long,age: Long?=0): PilotState {
        val s=state(km,seq,used=seq*10)
        return s.copy(energy=s.energy!!.copy(stamp=Stamp(age,received)))
    }
    @Test fun averageSpeedUsesObservedTimeAndIncludesStopsWithinTheMeasuredKm() {
        val r=ConsumptionRecorder();val b=EnergyBinner()
        assertNull(r.accept(timed(100.0,2,100000,1000),0)) // observed 99000
        val stopped=r.accept(timed(100.0,4,116000,2000),1)!! // 15 seconds
        assertTrue(b.accept(stopped).isEmpty())
        val moving=r.accept(timed(101.0,6,163000,4000),2)!! // 45 seconds
        val p=b.accept(moving).single()
        assertEquals(60000L,p.elapsedMs)
        assertEquals(60.0,p.averageSpeedKmh!!,0.00001)
        assertEquals(40.0,p.balanceWh,0.0)
    }
    @Test fun aaPauseDurationDoesNotBecomeDrivingTime() {
        val r=ConsumptionRecorder();val b=EnergyBinner()
        r.accept(timed(100.0,2,1000),0)
        r.breakSequence()
        assertNull(r.accept(timed(100.0,4,3_601_000),1))
        val p=b.accept(r.accept(timed(101.0,6,3_661_000),2)!!).single()
        assertEquals(60000L,p.elapsedMs)
        assertEquals(60.0,p.averageSpeedKmh!!,0.0)
    }
    @Test fun unavailableTimingInvalidatesOnlySpeedAndLegacyBinsHaveNoInventedSpeed() {
        val r=ConsumptionRecorder();val b=EnergyBinner()
        r.accept(timed(100.0,2,1000),0)
        val partial=r.accept(timed(100.5,4,2000,null),1)!!
        assertTrue(b.accept(partial).isEmpty())
        val p=b.accept(r.accept(timed(101.0,6,3000),2)!!).single()
        assertEquals(40.0,p.balanceWh,0.0)
        assertNull(p.elapsedMs);assertNull(p.averageSpeedKmh)
        assertNull(ConsumptionPoint(101.0,20.0,1,0).averageSpeedKmh)
    }
    @Test fun rangeRequiresMeasuredDistanceAndIsIndependentOfPlotZoom() {
        val points=List(10) {i -> ConsumptionPoint(101.0+i,20.0,1,0,1.0,250.0,50.0,200.0)}
        val energy=Reading(24.0,Stamp(0,1000))
        val estimate=ConsumptionMath.estimate(points,energy,1000,true)
        assertEquals(20.0,estimate.average!!,0.0);assertEquals(120.0,estimate.rangeKm!!,0.0)
        assertNull(ConsumptionMath.estimate(points.take(4),energy,1000,true).rangeKm)
        assertNull(ConsumptionMath.estimate(emptyList(),energy,1000,true).rangeKm)
        assertEquals(20.0,ConsumptionMath.totals(points,50).average!!,0.0)
        assertEquals(20.0,ConsumptionMath.totals(points,200).average!!,0.0)
    }
    @Test fun distanceWeightedTotalsKeepCoverageGapsVisible() {
        val points=listOf(ConsumptionPoint(101.0,10.0,1,0,1.0),ConsumptionPoint(102.0,30.0,1,0,1.0))
        assertEquals(20.0,ConsumptionMath.totals(points,50).average!!,0.0)
        val gap=points+ConsumptionPoint(106.0,20.0,2,0,1.0)
        assertTrue(ConsumptionMath.totals(gap,50).partial)
        assertNull(ConsumptionMath.estimate(gap,Reading(24.0,Stamp(0,1000)),1000,true).rangeKm)
        val window=DistanceWindow.of(points,50)
        assertEquals(100.0,window.start,0.0);assertEquals(150.0,window.end,0.0)
    }
}
