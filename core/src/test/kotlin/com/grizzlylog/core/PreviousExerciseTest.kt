package com.grizzlylog.core

import kotlin.test.*

class PreviousExerciseTest {
    private val cols=listOf(3,10,17,24)
    private fun fixture(): Grid {
        val rows=MutableList(3){MutableList(30){""}}
        rows[0][1]="Order"; rows[0][2]="Montag"; rows[1][1]="Nr"; rows[1][2]="Übung"
        rows[2][2]="High Bar Kniebeuge"
        cols.forEachIndexed { index,c ->
            rows[0][c]="Woche ${index+1}"
            listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v -> rows[1][c+i]=v }
            rows[2][c]="3"; rows[2][c+1]="5"; rows[2][c+4]="8"
            if(index<3) rows[2][c+2]="${150+index*5}@8"
        }
        return Grid(rows)
    }
    @Test fun replacementOnlyInAdjacentWeek() {
        val grid=fixture(); val day=GridDiscovery.discover(grid).days.single()
        val observed=mapOf((2 to 3) to "Low Bar Kniebeuge",(2 to 10) to "Low Bar Kniebeuge",(2 to 17) to "High Bar Kniebeuge")
        assertFalse(PreviousExercises.find(grid,day,day.weeks[1],2,observed)!!.replacement)
        val transition=PreviousExercises.find(grid,day,day.weeks[2],2,observed)!!
        assertTrue(transition.replacement)
        assertEquals("Low Bar Kniebeuge",transition.name)
        assertEquals("155@8",transition.rawActual)
        assertFalse(PreviousExercises.find(grid,day,day.weeks[3],2,observed)!!.replacement)
    }
    @Test fun anyReplacementNotOnlyVariants() {
        val grid=fixture(); val day=GridDiscovery.discover(grid).days.single()
        val observed=mapOf((2 to 10) to "Bankdrücken")
        assertTrue(PreviousExercises.find(grid,day,day.weeks[2],2,observed)!!.replacement)
    }
    @Test fun noGuessWithoutSnapshotOrAcrossGap() {
        val grid=fixture(); val day=GridDiscovery.discover(grid).days.single()
        assertNull(PreviousExercises.find(grid,day,day.weeks[2],2,emptyMap()))
        val hidden=grid.copy(hiddenColumns=setOf(10)); val hd=GridDiscovery.discover(hidden).days.single()
        assertNull(PreviousExercises.find(hidden,hd,hd.weeks[2],2,mapOf((2 to 3) to "Low Bar")))
        val duplicate=day.copy(weeks=day.weeks.mapIndexed{i,w->if(i==1) w.copy(number=3) else w})
        assertNull(PreviousExercises.find(grid,duplicate,duplicate.weeks[2],2,mapOf((2 to 10) to "Low Bar")))
    }
}
