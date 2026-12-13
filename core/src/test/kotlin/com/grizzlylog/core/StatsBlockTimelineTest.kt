package com.grizzlylog.core

import java.time.LocalDate
import kotlin.test.*

class StatsBlockTimelineTest {
    private fun date(month:Int,day:Int)=LocalDate.of(2026,month,day)
    @Test fun labeledHeaderDateOnly() {
        val grid=Grid(listOf(listOf("","Datum:","16.11.2026"),listOf("","Wettkampf","31.01.2027")))
        assertEquals(date(11,16),StatsBlockTimeline.headerStart(grid))
        assertNull(StatsBlockTimeline.headerStart(Grid(listOf(listOf("Wettkampf","31.01.2027")))))
        assertNull(StatsBlockTimeline.headerStart(Grid(listOf(listOf("Datum","31.02.2026")))))
    }
    @Test fun inferMissingStartWithConsecutiveWeeksAndCompatibleAnchors() {
        val blocks=mapOf("Block 1" to StatsBlockDate(date(1,5),4),
            "Block 2" to StatsBlockDate(null,4),"Block 3" to StatsBlockDate(date(3,2),4))
        val starts=StatsBlockTimeline.resolve(blocks)
        assertEquals(date(2,2),starts["Block 2"])
        assertNull(StatsBlockTimeline.resolve(mapOf("Block 1" to blocks.getValue("Block 1"),"Block 3" to StatsBlockDate(null,4)))["Block 3"])
    }
    @Test fun duplicateAnchorsAreReconstructedOnlyWhenCompatible() {
        val blocks=mapOf("Block 1" to StatsBlockDate(date(1,5),4),
            "Block 2" to StatsBlockDate(date(2,2),4),"Block 3" to StatsBlockDate(date(2,2),4),
            "Block 4" to StatsBlockDate(date(3,30),4))
        val starts=StatsBlockTimeline.resolve(blocks)
        assertEquals(date(2,2),starts["Block 2"])
        assertEquals(date(3,2),starts["Block 3"])
        assertNull(StatsBlockTimeline.resolve(blocks+("Block 4" to StatsBlockDate(date(3,9),4)))["Block 2"])
    }
    @Test fun actualDateWinsAndPlanWeekIsExplicitlyEstimated() {
        val actual=StatsMoment("a","Block 1","Week 2","Day 1",2,1,date=date(1,14))
        val unknown=actual.copy(id="b",date=null)
        val data=StatsDataset(sessions=listOf(StatsSession(actual,8.0),StatsSession(unknown,7.0)),
            blockDates=mapOf("Block 1" to StatsBlockDate(date(1,5),4))).withPlanDates()
        assertEquals(date(1,14),data.sessions.first().moment.date)
        assertFalse(data.sessions.first().moment.estimatedDate)
        assertEquals(date(1,12),data.sessions.last().moment.date)
        assertTrue(data.sessions.last().moment.estimatedDate)
    }
    @Test fun rangeByBlockAndYear() {
        val a=StatsPoint("a",1.0,1,1,block="Block 1",date=date(1,5))
        val b=a.copy(block="Block 2",date=LocalDate.of(2025,12,1))
        assertEquals(listOf(b),StatsBlockTimeline.blockRange(listOf(a,b),1))
        assertEquals(listOf(a),StatsBlockTimeline.yearRange(listOf(a,b),2026))
        assertEquals(listOf(a,b),StatsBlockTimeline.yearRange(listOf(a,b),0))
    }
}
