package com.grizzlylog.core

import java.time.LocalDate
import java.util.Locale
import kotlin.test.*

class StatsXAxisTest {
    private fun point(block:String,week:Int,date:LocalDate?=null)=StatsPoint("fixture",100.0,1,1,block=block,weekNumber=week,date=date)
    @Test fun blockLabelsAndWeekSpacing() {
        val points=listOf(point("Block 19",1),point("Block 19",1),point("Block 19",3),point("Block 20",1))
        val axis=StatsXAxis.blocks(points)
        assertEquals(listOf("B19","B20"),axis.labels.map { it.label })
        assertEquals(listOf(.0625,.1875,.625,.875),axis.positions)
        assertEquals(listOf(.25,.5),axis.minorGrid)
        assertEquals(listOf(0.0,.75,1.0),axis.majorGrid)
        assertEquals(2,axis.nearest(.63))
    }
    @Test fun timeUsesActualDatesAndBreaksAcrossUndatedPoints() {
        val a=point("Block 1",1,LocalDate.of(2026,1,1))
        val unknown=point("Block 1",2)
        val c=point("Block 1",3,LocalDate.of(2026,2,1))
        val shown=StatsXAxis.datedPoints(listOf(a,unknown,c))
        assertEquals(listOf(a.date,c.date),shown.map { it.date })
        assertTrue(shown.last().breakBefore)
        val axis=StatsXAxis.calendar(shown,Locale.US)
        assertEquals(listOf("Jan 26","Feb 26"),axis.labels.map { it.label })
        assertEquals(0.0,axis.positions.first())
        assertEquals(31.0/59.0,axis.positions.last(),1e-8)
        assertTrue(StatsXAxis.calendar(listOf(unknown)).positions.isEmpty())
    }
    @Test fun longSpansUseYearsAndPreserveDateOrdering() {
        val a=point("Block 3",1,LocalDate.of(2023,1,1))
        val b=point("Block 4",1,LocalDate.of(2026,1,1))
        val shown=StatsXAxis.datedPoints(listOf(b,a))
        assertEquals(listOf(a.date,b.date),shown.map { it.date })
        assertEquals(listOf("2023","2024","2025","2026"),StatsXAxis.calendar(shown,Locale.US).labels.map { it.label })
    }
    @Test fun weeklyAggregateRequiresDatesForEveryContributingSession() {
        val a=StatsMoment("a","Block 1","Week 1","Day 1",1,1,date=LocalDate.of(2026,1,1))
        val b=a.copy(id="b",dayNumber=2,date=null)
        val sets=listOf(StatsSet("a","Squat",a,5.0,100.0,8.0,true),StatsSet("b","Squat",b,5.0,100.0,8.0,true))
        assertNull(TrainingStatistics.points(sets,StatsMetric.VOLUME,true).single().date)
        assertEquals(a.date,TrainingStatistics.points(sets.take(1),StatsMetric.VOLUME,true).single().date)
    }
}
