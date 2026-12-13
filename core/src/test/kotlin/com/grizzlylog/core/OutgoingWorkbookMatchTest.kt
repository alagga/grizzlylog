package com.grizzlylog.core

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class OutgoingWorkbookMatchTest {
    private fun fixture(load:String="50",extraWeek:Boolean=false):Grid {
        val width=if(extraWeek) 16 else 9
        val rows=MutableList(5){MutableList(width){""}}
        rows[0][1]="Order";rows[0][2]="Day";rows[0][3]="Woche 1"
        rows[1][1]="Nr";rows[1][2]="Übung"
        val headers=listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen")
        headers.forEachIndexed { i,v -> rows[1][3+i]=v }
        rows[2][1]="1";rows[2][2]="Lift";rows[2][3]="2";rows[2][4]="8";rows[2][5]=load;rows[2][7]="8"
        if(extraWeek) {
            rows[0][10]="Woche 2";headers.forEachIndexed { i,v->rows[1][10+i]=v }
            rows[2][10]="2";rows[2][11]="8";rows[2][12]="55"
        }
        return Grid(rows)
    }
    @Test fun equivalentNumericAndExactValuesMatch() {
        assertTrue(OutgoingWorkbookMatch.matches(fixture(),fixture("50.0")))
        assertTrue(OutgoingWorkbookMatch.matches(fixture("50,5"),fixture("50.5")))
    }
    @Test fun changedCoachValueOrNewPublishedWeekDoesNotMatch() {
        assertFalse(OutgoingWorkbookMatch.matches(fixture(),fixture("51")))
        assertFalse(OutgoingWorkbookMatch.matches(fixture(),fixture(extraWeek=true)))
        assertFalse(OutgoingWorkbookMatch.matches(fixture(),fixture().copy(dateCells=setOf(2 to 5))))
        assertFalse(OutgoingWorkbookMatch.matches(Grid(emptyList()),Grid(emptyList())))
    }
}
