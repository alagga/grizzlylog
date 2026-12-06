package com.grizzlylog.core

import kotlin.test.*

class GridDiscoveryTest {
    private fun fixture(): Grid {
        val rows = MutableList(8) { MutableList(16) { "" } }
        fun day(r: Int, name: String) {
            rows[r][1] = "Order"
            rows[r][2] = name
            rows[r+1][1] = "Nr"
            rows[r+1][2] = "Übung"
            for (c in listOf(3,10)) {
                rows[r][c] = "Woche 1"
                rows[r][c+5] = "Session RPE: "
                listOf("Sätze","Wdh ","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v -> rows[r+1][c+i]=v }
            }
            rows[r+2][2]="Synthetic squat"
            rows[r+2][3]="3"
            rows[r+2][4]="5"
            rows[r+2][7]="8"
        }
        day(0,"Montag"); day(4,"Dienstag")
        return Grid(rows)
    }
    @Test fun physicalGroupsAndPartialRelease() {
        val p=GridDiscovery.discover(fixture())
        assertEquals(2,p.days.size)
        assertEquals(listOf(3,10),p.days.first().weeks.map{it.startColumn})
        assertEquals(listOf(Publication.AVAILABLE,Publication.NOT_RELEASED),p.days.first().weeks.map{it.publication})
        assertEquals(8,p.days.first().weeks.first().sessionRpeLabelColumn)
        assertEquals(listOf(2),p.days.first().weeks.first().visibleExerciseRows)
    }
    @Test fun hiddenDataIsNotActive() {
        val p=GridDiscovery.discover(fixture().copy(hiddenRows=setOf(2,4),hiddenColumns=setOf(10)))
        assertEquals(Publication.NOT_RELEASED,p.days[0].weeks[0].publication)
        assertEquals(Publication.HIDDEN,p.days[0].weeks[1].publication)
        assertTrue(p.days[1].weeks.all { it.publication==Publication.HIDDEN })
    }
    @Test fun unsupportedHeaderNeverAvailable() {
        val f=fixture()
        val rows=f.rows.map { it.toMutableList() }
        rows[1][5]="unknown"
        assertEquals(Publication.NEEDS_REVIEW,GridDiscovery.discover(f.copy(rows=rows)).days[0].weeks[0].publication)
    }
}
