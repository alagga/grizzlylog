package com.grizzlylog.core

import kotlin.test.*

class ArchiveSnapshotPolicyTest {
    @Test fun equivalentExcelExportPreservesWholeReviewedGoogleGrid() {
        val old=Grid(listOf(listOf("Order","Montag","Woche 1"),listOf("Nr","Übung","Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen"),
            listOf("1","Squat","2","6-10","167,5","","6-7")),hiddenRows=setOf(3),
            dateCells=setOf(2 to 3,2 to 6),confirmedNonDateCells=setOf(2 to 3))
        val export=Grid(listOf(listOf("Order","Montag","Woche 1"),listOf("Nr","Übung","Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen"),
            listOf("1.0","Squat","2.0","06.10.2026","167.50","","06.07.2026")),hiddenRows=setOf(3,4),
            dateCells=setOf(2 to 3,2 to 6))
        assertSame(old,ArchiveSnapshotPolicy.reconcile(old,export))
        assertEquals(GridDiscovery.discover(old),GridDiscovery.discover(ArchiveSnapshotPolicy.reconcile(old,export)))
        assertTrue(ArchiveSnapshotPolicy.equivalent("12 9 2008","12.09.2008",true))
        assertTrue(ArchiveSnapshotPolicy.equivalent("8/7","08.07.2026",true))
        assertFalse(ArchiveSnapshotPolicy.equivalent("8-7","08.07.2026",false))
        assertFalse(ArchiveSnapshotPolicy.equivalent("08.07.2025","08.07.2026",true))
    }
    @Test fun genuineChangesAreRetainedWithoutReinterpretingUnchangedValues() {
        val previous=Grid(listOf(listOf("2","6-10","167,5","5x100@8")),dateCells=setOf(0 to 1))
        val export=Grid(listOf(listOf("2.0","06.10.2026","167.50","5x105@8")),dateCells=setOf(0 to 1))
        val result=ArchiveSnapshotPolicy.reconcile(previous,export)
        assertEquals(listOf("2","6-10","167,5","5x105@8"),result.rows.single())
        assertEquals(previous.dateCells,result.dateCells)
    }
    @Test fun editChangesOnlyOneCellAndPreservesOtherMetadata() {
        val old=Grid(listOf(listOf("6-10","2"),listOf("hidden")),hiddenRows=setOf(1),dateCells=setOf(0 to 0),
            merges=listOf(MergeRegion(0,1,1,3)))
        val changed=ArchiveSnapshotPolicy.edit(old,0,0,"6-10","8-12")
        assertEquals("8-12",changed.cell(0,0))
        assertEquals("2",changed.cell(0,1))
        assertEquals(old.hiddenRows,changed.hiddenRows)
        assertEquals(old.merges,changed.merges)
        assertFalse(0 to 0 in changed.dateCells)
        assertFails { ArchiveSnapshotPolicy.edit(old,0,0,"stale","8") }
        assertFails { ArchiveSnapshotPolicy.edit(old,1,0,"hidden","x") }
        assertFails { ArchiveSnapshotPolicy.edit(old,0,2,"","x") }
    }
}
