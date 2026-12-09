package com.grizzlylog.core

import kotlin.test.*

class ReviewRangeTest {
    private fun fixture(value:String="11@140@9",hidden:Set<Int> = emptySet(),name:String="Bankdrücken"):Grid {
        val rows=MutableList(6){MutableList(9){""}}
        rows[0][1]="Order";rows[0][2]="Monday";rows[0][3]="Woche 1"
        rows[1][1]="Nr";rows[1][2]="Übung"
        listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v -> rows[1][3+i]=v }
        rows[2][2]=name;rows[2][3]="2";rows[2][4]="8-12";rows[2][5]=value+" 7x140@9"
        return Grid(rows,hiddenRows=hidden)
    }
    private fun plans(g:Grid):List<PlannedDay> = GridDiscovery.discover(g).days.flatMap { d->d.weeks.filter { it.publication==Publication.AVAILABLE }.map { PlanParser.day(g,d,it) } }
    private fun findings(g:Grid)=ImportReview.collect(g,GridDiscovery.discover(g),plans(g))
    @Test fun patchOnlyTargetAndVerifyCorrectedMeasurement() {
        val old=fixture()
        val f=findings(old).single { it.kind==ReviewKind.UNKNOWN_PATTERN }
        val w=ReviewRange.windows(old,plans(old),f)!!
        val fresh=fixture("11x140@9")
        val patched=ReviewRange.patch(old,fresh,w,f.row!!,f.column!!)!!
        assertEquals(fresh,patched)
        assertEquals("11x140@9 7x140@9",ReviewRange.correctedValue(patched,plans(patched),findings(patched),f))
        assertEquals("11@140@9 7x140@9",old.cell(2,5))
        assertEquals(2,plans(patched).single().exercises.single().sets.count { it.actual!=null })
    }
    @Test fun changedContextAndHiddenRowsAreNotFastPatches() {
        val old=fixture()
        val f=findings(old).single { it.kind==ReviewKind.UNKNOWN_PATTERN }
        val w=ReviewRange.windows(old,plans(old),f)!!
        assertNull(ReviewRange.patch(old,fixture("11x140@9",name="Kniebeuge"),w,2,5))
        assertNull(ReviewRange.patch(old,fixture("11x140@9",hidden=setOf(2)),w,2,5))
        assertNull(ReviewRange.patch(old,fixture("11x140@9").copy(merges=listOf(MergeRegion(2,4,2,3))),w,2,5))
        assertNull(ReviewRange.windows(old,plans(old),f.copy(legacy=true)))
        assertNull(ReviewRange.windows(old,plans(old),f.copy(prescriptionIssue=true)))
    }
    @Test fun disappearedFindingDoesNotProveRepair() {
        val old=fixture()
        val f=findings(old).single { it.kind==ReviewKind.UNKNOWN_PATTERN }
        for(g in listOf(old,fixture("11x140@9",hidden=setOf(2)),fixture("11x140@9",name="Kniebeuge"),
                fixture("garbage@140@9"),fixture("?"),fixture("11x140@9").copy(rows=fixture("11x140@9").rows.mapIndexed { i,r->if(i==2) r.toMutableList().apply { set(5,"") } else r }))) {
            assertNull(ReviewRange.correctedValue(g,plans(g),findings(g),f))
        }
    }
    @Test fun activeModernCountCorrectionAndFormattingTail() {
        val base=fixture("11x140@9")
        val rows=(base.rows+List(920){List(50){""}}).map { it.toMutableList() }
        rows[2][3]="3"
        rows[3][4]="8";rows[3][5]="140@9"
        // Individual layout: two physical rows, declared three.
        rows[2][4]="8";rows[2][5]="140@9"
        val old=Grid(rows,merges=listOf(MergeRegion(2,4,2,3),MergeRegion(2,4,3,4)))
        val f=findings(old).single { it.kind==ReviewKind.COUNT_MISMATCH }
        val w=ReviewRange.windows(old,plans(old),f)!!
        assertTrue(w.maxOf { it.lastRow }<20);assertTrue(w.maxOf { it.lastColumn }<50)
        assertTrue(w.sumOf { (it.lastRow-it.firstRow)*(it.lastColumn-it.firstColumn) }<=64)
        val newRows=rows.map { it.toMutableList() };newRows[2][3]="2"
        val fresh=old.copy(rows=newRows)
        val patched=ReviewRange.patch(old,fresh,w,2,3)!!
        assertEquals("2",ReviewRange.correctedValue(patched,plans(patched),findings(patched),f))
        assertNull(ReviewRange.correctedValue(old,plans(old),findings(old),f))
        val hidden=fresh.copy(hiddenRows=setOf(2))
        assertNull(ReviewRange.correctedValue(hidden,plans(hidden),findings(hidden),f))
    }
    @Test fun onlyExerciseAndHeaderGuardsNotWholeDay() {
        val old=fixture().copy(rows=fixture().rows.map { it+List(120){""} })
        val f=findings(old).single { it.kind==ReviewKind.UNKNOWN_PATTERN }
        val windows=ReviewRange.windows(old,plans(old),f)!!
        assertEquals(4,windows.size)
        assertTrue(windows.sumOf { (it.lastRow-it.firstRow)*(it.lastColumn-it.firstColumn) }<=48)
        assertTrue(windows.none { ReviewRange.inside(it,2 to 100) })
        val fresh=fixture("11x140@9").copy(rows=old.rows.mapIndexed { i,r->if(i==2) r.toMutableList().apply { set(5,"11x140@9 7x140@9");set(100,"unrelated") } else r })
        val patched=ReviewRange.patch(old,fresh,windows,2,5)!!
        assertEquals("",patched.cell(2,100))
        assertEquals("11x140@9 7x140@9",patched.cell(2,5))
    }
}
