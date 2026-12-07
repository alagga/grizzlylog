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
    @Test fun splitExerciseLabelAndExplicitSharedWeight() {
        val rows=MutableList(10){MutableList(8){""}}
        rows[0][0]="Woche 1";rows[1][0]="Tag 1"
        listOf("Übung","Schema","Ist Gewicht","Ziel Gewicht","Wdh.","Ist RPE","Ziel RPE","Erklärungen").forEachIndexed { i,v->rows[2][i]=v }
        rows[3][0]="A1) Squat";rows[3][2]="100";rows[3][4]="5";rows[3][5]="7"
        rows[4][0]="WK Stil";rows[4][4]="4";rows[4][5]="7,5"
        rows[5][4]="3";rows[5][5]="8"
        rows[6][0]="B1) Row";rows[6][1]="1x8";rows[6][2]="50";rows[6][4]="8";rows[6][5]="7"
        val grid=Grid(rows,merges=listOf(MergeRegion(3,5,2,3)),dateCells=setOf(4 to 5),confirmedNonDateCells=setOf(4 to 5))
        val day=GridDiscovery.discover(grid).days.single()
        val ex=PlanParser.day(grid,day,day.weeks.single()).exercises
        assertEquals(listOf("Squat WK-Stil","Row"),ex.map { it.name })
        assertEquals(3,ex.first().sets.size)
        assertEquals("100",ex.first().sets[1].actual?.kg?.toPlainString())
        assertEquals("7.5",ex.first().sets[1].actual?.rpe?.toPlainString())
        assertNull(ex.first().sets[2].actual)
    }
    @Test fun techniqueContinuationKeepsAllPhysicalSets() {
        val rows=MutableList(16){MutableList(8){""}}
        rows[0][0]="Woche 1";rows[1][0]="Tag 1"
        listOf("Übung","Schema","Ist Gewicht","Ziel Gewicht","Wdh.","Ist RPE","Ziel RPE","Erklärungen").forEachIndexed { i,v->rows[2][i]=v }
        rows[3][0]="A1) Bankdrücken";rows[3][2]="130";rows[3][4]="3"
        rows[4][0]="WK-Stil";rows[4][2]="125";rows[4][4]="4"
        rows[5][2]="125";rows[5][4]="4"
        rows[6][0]="B1) Spoto Press 0-2-0";rows[6][2]="100";rows[6][4]="4"
        rows[7][0]="2 Sek knapp über der Brust pausiert";rows[7][2]="100";rows[7][4]="4"
        rows[8][0]="C1) Row";rows[8][1]="2x8";rows[8][2]="60";rows[8][4]="8"
        rows[9][0]="Unilateral, wenn möglich";rows[9][4]="7"
        rows[10][0]="D1) Press";rows[10][2]="90";rows[10][4]="3"
        rows[11][0]="3 Sek pausiert";rows[11][2]="80";rows[11][4]="4"
        rows[12][0]="E1) Trizeps über Kopf nsch Wahl";rows[12][1]="1x8"
        rows[13][0]="F1) Squat";rows[14][0]="Wk Stil";rows[14][2]="100";rows[14][4]="3"
        val g=Grid(rows)
        val d=GridDiscovery.discover(g).days.single()
        val p=PlanParser.day(g,d,d.weeks.single())
        assertEquals(listOf("Bankdrücken WK-Stil","Spoto Press 0-2-0 2 Sek knapp über der Brust pausiert","Row Unilateral, wenn möglich","Press 3 Sek pausiert","Trizeps über Kopf nach Wahl","Squat WK-Stil"),p.exercises.map { it.name })
        assertEquals(listOf(3,2,2,2,1,1),p.exercises.map { it.sets.size })
        assertEquals(listOf(3,4,5),p.exercises[0].sets.map { it.row })
        assertEquals(7,p.exercises[2].sets[1].measurement?.reps?.intValueExact())
        assertNull(p.exercises[2].sets[1].actual)
        assertEquals(14,p.exercises.last().sets.single().row)
    }
    @Test fun independentSchemaAndHiddenBoundaryAreNotJoined() {
        val rows=MutableList(8){MutableList(8){""}}
        rows[0][0]="Woche 1";rows[1][0]="Tag 1"
        listOf("Übung","Schema","Ist Gewicht","Ziel Gewicht","Wdh.","Ist RPE","Ziel RPE","Erklärungen").forEachIndexed { i,v->rows[2][i]=v }
        rows[3][0]="A1) Row";rows[3][1]="1x8"
        rows[4][0]="3 Sek pausiert";rows[4][1]="1x5";rows[4][2]="50";rows[4][4]="5"
        rows[5][0]="B1) Row";rows[5][1]="1x8"
        rows[6][0]="WK-Stil";rows[6][2]="40";rows[6][4]="8"
        val g=Grid(rows,hiddenRows=setOf(5))
        val d=GridDiscovery.discover(g).days.single()
        val p=PlanParser.day(g,d,d.weeks.single())
        assertEquals(listOf("Row","3 Sek pausiert","WK-Stil"),p.exercises.map { it.name })
    }
}
