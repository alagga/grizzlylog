package com.grizzlylog.core

import kotlin.test.*
import java.math.BigDecimal

class TrainingStatisticsTest {
    private val m=StatsMoment("d1","Block 1","Woche 1","Tag 1",1,1)
    private fun set(id:String,name:String="Kniebeuge",r:Double?=5.0,k:Double?=100.0,p:Double?=8.0,clean:Boolean=true)=StatsSet(id,name,m,r,k,p,clean)
    @Test fun metricsUseIndependentCoverage() {
        val data=listOf(set("1"),set("2",r=null,k=110.0,p=9.0,clean=false),set("3",r=4.0,k=null,p=null,clean=false))
        val volume=TrainingStatistics.points(data,StatsMetric.VOLUME).single()
        assertEquals(500.0,volume.value);assertEquals(1,volume.known);assertEquals(3,volume.recorded)
        assertEquals(110.0,TrainingStatistics.points(data,StatsMetric.LOAD).single().value)
        assertEquals(8.5,TrainingStatistics.points(data,StatsMetric.RPE).single().value)
        assertEquals(100.0*(1+7.0/30),TrainingStatistics.e1rm(data.first())!!,0.0001)
        assertNull(TrainingStatistics.e1rm(data[1]))
        assertNull(TrainingStatistics.e1rm(set("4",r=10.0)))
        assertNull(TrainingStatistics.e1rm(set("5",clean=false)))
        assertNull(TrainingStatistics.e1rm(set("6",name="Dips")))
        assertNull(TrainingStatistics.points(listOf(set("7",r=null,k=null,p=null)),StatsMetric.VOLUME).single().value)
    }
    @Test fun variantsStaySeparateAndArchiveOverlapIsExplicit() {
        val data=StatsDataset(listOf(set("1"),set("2","Kniebeuge WK-Stil"),set("3","High Bar Squat"),set("4","Dips")),blocks=setOf("Block 1"))
        val exercises=TrainingStatistics.exercises(data)
        assertEquals(3,exercises.size)
        assertEquals(2,exercises.first { it.category==StatsCategory.MAIN }.sets.size)
        assertEquals(1,exercises.count { it.category==StatsCategory.VARIANT })
        val older=StatsDataset(blocks=setOf("Block 1","Block 2","Other"))
        val (all,skipped)=TrainingStatistics.combined(data,listOf(older))
        assertEquals(setOf("Block 1","Block 2"),all.blocks);assertEquals(2,skipped)
    }
    @Test fun weeklyGroupingDoesNotSplitDaySpecificColumns() {
        val a=set("1")
        val b=a.copy(id="2",moment=m.copy(id="d2",day="Tag 2",dayNumber=2,weekColumn=25))
        val points=TrainingStatistics.points(listOf(a,b),StatsMetric.VOLUME,weekly=true)
        assertEquals(1,points.size);assertEquals(1000.0,points.single().value)
        val rpe=TrainingStatistics.sessionPoints(listOf(StatsSession(m,8.0),StatsSession(m,9.0)))
        assertEquals(1,rpe.size);assertEquals(8.0,rpe.single().value)
    }
    @Test fun halfRepsAreNotCleanAndGapsDoNotInventZero() {
        val a=TrainingStatistics.local("1","Bankdrücken",m,Actual(8,BigDecimal("100"),BigDecimal("9"),half=true))
        assertEquals(850.0,TrainingStatistics.points(listOf(a),StatsMetric.VOLUME).single().value)
        assertNull(TrainingStatistics.e1rm(a))
        val later=a.copy(id="2",moment=m.copy(id="d2",week="Woche 4",weekNumber=4),kg=null)
        val points=TrainingStatistics.points(listOf(later,a),StatsMetric.VOLUME)
        assertTrue(points.last().breakBefore);assertNull(points.last().value)
        assertEquals(0.0,TrainingStatistics.scalar("0"));assertNull(TrainingStatistics.scalar("8-9"))
    }
}
