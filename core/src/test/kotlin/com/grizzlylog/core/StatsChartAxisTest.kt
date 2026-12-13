package com.grizzlylog.core
import kotlin.test.*

class StatsChartAxisTest {
    @Test fun niceTicksContainValuesAndAreDistinct() {
        for(values in listOf(listOf(102.5,127.5,150.0),listOf(100.0),listOf(0.0),listOf(1.002,1.003),listOf(5000.0,28000.0))) {
            val a=StatsChartAxis.build(values)
            assertTrue(a.high>a.low)
            assertTrue(a.low<=values.minOrNull()!! && a.high>=values.maxOrNull()!!)
            assertTrue(a.ticks.zipWithNext().all { (x,y)->y>x })
            assertEquals(0.0,a.fraction(a.low));assertEquals(1.0,a.fraction(a.high))
        }
    }
    @Test fun volumeAndRpeAxes() {
        assertEquals(0.0,StatsChartAxis.build(listOf(500.0,600.0),zeroBaseline=true).low)
        assertEquals(listOf(0.0,2.0,4.0,6.0,8.0,10.0),StatsChartAxis.build(listOf(7.5),rpe=true).ticks)
        assertEquals(listOf(0,5,11),StatsChartAxis.xIndices(12))
        assertEquals(listOf(0),StatsChartAxis.xIndices(1))
        assertEquals(-1,StatsChartAxis.selectedIndex(.5,0))
        assertEquals(11,StatsChartAxis.selectedIndex(1.5,12))
        assertEquals(0,StatsChartAxis.selectedIndex(-.2,12))
    }
    @Test fun onlyKnownBlockWeekDayGetCompactLabels() {
        val m=StatsMoment("a","Block 2","Woche 3","Tag 4",3,4)
        assertEquals("2/3/4",m.axisLabel(false));assertEquals("2/3",m.axisLabel(true))
        assertNull(m.copy(dayNumber=null).axisLabel(false))
        assertNull(m.copy(block="Unbekannt").axisLabel(true))
    }
}
