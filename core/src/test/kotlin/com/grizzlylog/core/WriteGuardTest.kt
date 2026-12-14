package com.grizzlylog.core

import kotlin.test.*

class WriteGuardTest {
    private fun grid():Grid {
        val rows=MutableList(16) { MutableList(15) { "" } }
        for(h in listOf(0,8)) {
            rows[h][1]="Order";rows[h][2]="Tag ${h/8+1}"
            rows[h+1][1]="Nr";rows[h+1][2]="Übung"
            for(c in listOf(3,9)) {
                rows[h][c]="Woche ${(c-3)/6+1}"
                listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v->rows[h+1][c+i]=v }
                rows[h+3][c]="2";rows[h+3][c+1]="5";rows[h+4][c+1]="5"
                rows[h+5][c]="3";rows[h+5][c+1]="10"
            }
            rows[h+2][2]="Warmup";rows[h+3][2]="Squat";rows[h+5][2]="Row"
        }
        return Grid(rows,merges=listOf(MergeRegion(3,5,2,3),MergeRegion(3,5,3,4),MergeRegion(3,5,9,10)))
    }
    private fun plan(g:Grid):PlannedDay {
        val day=GridDiscovery.discover(g).days.first()
        return PlanParser.day(g,day,day.weeks.first())
    }
    private fun changed(g:Grid,r:Int,c:Int,v:String)=g.copy(rows=g.rows.mapIndexed { i,row->if(i==r) row.toMutableList().apply { set(c,v) } else row })
    @Test fun boundedGuardsIncludeWarmupsAndBoundaryButNotOtherWorkoutData() {
        val g=grid()
        val w=WriteGuard.windows(g,plan(g))!!
        assertTrue(WriteGuard.contains(w,2,9))
        assertTrue(WriteGuard.contains(w,3,5))
        assertTrue(WriteGuard.contains(w,4,8))
        assertTrue(WriteGuard.contains(w,8,1))
        assertFalse(WriteGuard.contains(w,11,5))
        assertFalse(WriteGuard.contains(w,5,11))
        assertTrue(WriteGuard.matches(g,g,w))
        assertTrue(WriteGuard.matches(g,changed(g,11,5,"new"),w))
        assertFalse(WriteGuard.matches(g,changed(g,3,2,"Other squat"),w))
        assertFalse(WriteGuard.matches(g,changed(g,2,9,"2"),w))
        assertFalse(WriteGuard.matches(g,changed(g,4,8,"Coach edit"),w))
        assertFalse(WriteGuard.matches(g,changed(g,8,1,""),w))
        assertFalse(WriteGuard.matches(g,g.copy(hiddenRows=setOf(4)),w))
        assertFalse(WriteGuard.matches(g,g.copy(hiddenColumns=setOf(5)),w))
        assertFalse(WriteGuard.matches(g,g.copy(dateCells=setOf(4 to 4)),w))
        assertFalse(WriteGuard.matches(g,g.copy(literalRpeTextCells=setOf(4 to 4)),w))
        assertFalse(WriteGuard.matches(g,g.copy(merges=g.merges+MergeRegion(3,5,5,6)),w))
    }
    @Test fun batchedReadbackIncludesOnlyDestinationRows() {
        assertEquals(listOf(GridReadWindow(3,5,5,6),GridReadWindow(8,9,5,6),GridReadWindow(3,6,8,9)),
            WriteGuard.readbackWindows(listOf(NoteCell(3,5,""),NoteCell(4,5,""),NoteCell(8,5,""),NoteCell(3,8,"",MergeRegion(3,6,8,9)))))
        assertNull(WriteGuard.readbackWindows(listOf(NoteCell(3,8,"",MergeRegion(3,6,8,9)),NoteCell(4,8,""))))
    }
    @Test fun destinationReadbackIsOnlyOneColumn() {
        assertEquals(GridReadWindow(3,7,8,9),WriteGuard.readback(listOf(NoteCell(3,8,"",MergeRegion(3,5,8,9)),NoteCell(5,8,""),NoteCell(6,8,""))))
        assertEquals(GridReadWindow(3,4,5,6),WriteGuard.readback(listOf(NoteCell(3,5,""))))
        assertNull(WriteGuard.readback(listOf(NoteCell(3,5,""),NoteCell(4,8,""))))
        assertNull(WriteGuard.readback(listOf(NoteCell(3,5,""),NoteCell(3,5,""))))
    }
}
