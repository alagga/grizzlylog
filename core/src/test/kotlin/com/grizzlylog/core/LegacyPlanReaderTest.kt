package com.grizzlylog.core
import kotlin.test.*

class LegacyPlanReaderTest {
    @Test fun historicalColumnsAndRows() {
        val rows=MutableList(14){MutableList(18){""}}
        val headers=listOf("Übung","Schema","Ist Gewicht","Ziel Gewicht","Wdh.","Ist RPE","Ziel RPE","Erklärungen")
        for(c in listOf(0,9)) {
            rows[0][c]="Woche 1"
            rows[1][c]="Tag 1"
            headers.forEachIndexed { i,v->rows[2][c+i]=v }
            rows[3][c]="Squat"; rows[3][c+1]="3x4"; rows[3][c+2]="160";rows[3][c+4]="4";rows[3][c+5]="6"
            rows[4][c+2]="165";rows[4][c+4]="4";rows[4][c+5]="6-7"
            rows[5][c+2]="167,5";rows[5][c+4]="3,5";rows[5][c+5]="7"
            rows[6][c]="Jumps";rows[6][c+1]="2x20"
            rows[8][c]="Tag 2";headers.forEachIndexed { i,v->rows[9][c+i]=v }
        }
        val grid=Grid(rows,hiddenColumns=(9..16).toSet())
        val d=GridDiscovery.discover(grid)
        assertEquals(2,d.days.size)
        val day=d.days.first()
        assertTrue(day.weeks.first().legacy)
        assertEquals(Publication.HIDDEN,day.weeks.last().publication)
        val plan=PlanParser.day(grid,day,day.weeks.first())
        assertEquals(2,plan.exercises.size)
        val sets=plan.exercises.first().sets
        assertEquals(3,sets.size)
        assertEquals(4,sets[0].actual?.reps)
        assertNull(sets[1].actual?.rpe)
        assertNull(sets[2].actual)
        assertTrue(sets[2].rawActual.contains("3,5"))
        assertEquals(2,plan.exercises[1].sets.size)
        assertNull(plan.exercises[1].sets.first().actual)
        assertEquals(Publication.NOT_RELEASED,d.days[1].weeks.first().publication)
    }
}
