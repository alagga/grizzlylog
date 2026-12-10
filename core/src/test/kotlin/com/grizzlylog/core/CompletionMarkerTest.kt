package com.grizzlylog.core

import kotlin.test.*

class CompletionMarkerTest {
    @Test fun independentCompletionAndPartialValues() {
        val a=ImportMeasurements.legacy("10","✓","8")!!
        assertTrue(a.completionMarker);assertEquals("10",a.reps?.toPlainString());assertEquals("8",a.rpe?.toPlainString());assertNull(a.kg);assertNull(a.actual)
        val b=ImportMeasurements.legacy("✓","100","8")!!
        assertTrue(b.completionMarker);assertEquals("100",b.kg?.toPlainString());assertNull(b.reps)
        val c=ImportMeasurements.legacy("5","100","✓")!!
        assertTrue(c.completionMarker);assertEquals(5,c.actual?.reps);assertNull(c.actual?.rpe)
        val blank=ImportMeasurements.individual("✓",5)!!
        assertTrue(blank.completionMarker);assertFalse(blank.hasKnownValues);assertNull(blank.actual)
        val partial=ImportMeasurements.individual("100@✓",5)!!
        assertTrue(partial.completionMarker);assertNull(partial.reps);assertEquals("100",partial.kg?.toPlainString())
        assertFalse(ImportMeasurements.legacy("5","100","✓",rpeDate=true)!!.completionMarker)
    }
    @Test fun groupedChecksKeepPositions() {
        val a=ImportMeasurements.grouped("✓ – ✓","10",3)!!
        assertEquals(listOf(true,null,true),a.map { it?.completionMarker })
        assertTrue(a.filterNotNull().all { !it.hasKnownValues && it.actual==null })
        val b=ImportMeasurements.grouped("5x150@8 ✓ 5x145@8","5",3)!!
        assertEquals(listOf(5,null,5),b.map { it?.actual?.reps })
        assertTrue(b[1]!!.completionMarker)
        val c=ImportMeasurements.grouped("✓x100@8 5x✓@8 5x100@✓","5",3)!!
        assertTrue(c.all { it?.completionMarker==true })
        assertNull(c[0]?.reps);assertNull(c[1]?.kg);assertNull(c[2]?.rpe)
        assertNull(ImportMeasurements.grouped("✓ ✓ ✓","5",2))
        assertNull(ImportMeasurements.grouped("✓ nonsense","5",2))
        assertTrue(ImportMeasurements.grouped("✓ ✓","30 Sek",2)!!.all { it?.completionMarker==true })
    }
    @Test fun warmupAndGroupProgressAndSafeWrites() {
        val rows=MutableList(5){MutableList(9){""}}
        rows[0][1]="Order";rows[0][2]="Tag 1";rows[0][3]="Woche 1"
        rows[1][1]="Nr";rows[1][2]="Übung"
        listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v->rows[1][3+i]=v }
        rows[2][2]="Warmup"
        rows[3][2]="Row";rows[3][3]="3";rows[3][4]="10"
        fun parse(grid:Grid):PlannedDay { val day=GridDiscovery.discover(grid).days.single();return PlanParser.day(grid,day,day.weeks.single()) }
        val grid=Grid(rows.map { it.toList() })
        val p=parse(grid)
        val checks=setOf("2:0","3:1","3:2","3:3")
        val candidates=SheetWritePreview.candidates(p,emptyMap(),grid,checks)
        assertEquals(listOf("✓","✓ ✓ ✓"),candidates.map { it.value })
        assertTrue(SheetWritePreview.candidates(p,emptyMap(),grid,setOf("3:1")).isEmpty())
        rows[2][5]="✓";rows[3][5]="✓ – ✓"
        val after=Grid(rows.map { it.toList() });val q=parse(after)
        assertEquals(4,WorkoutChecklist.total(q))
        assertEquals(3,WorkoutChecklist.done(q,emptySet(),emptySet()))
        assertEquals(2,WorkoutChecklist.done(q,emptySet(),emptySet(),setOf("2:0")))
        assertTrue(SheetWritePreview.candidates(q,emptyMap(),after,checks).isEmpty())
    }
}
