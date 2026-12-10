package com.grizzlylog.core
import kotlin.test.*

class NoteDistributionTest {
    @Test fun splitKeepsTextExactly() {
        val note="Stand breiter. Rücken fest.\n\nTiefe beachten. Rest unverändert."
        val chunks=NoteDistribution.split(note,3)
        assertEquals(3,chunks.size)
        assertEquals(note,NoteDistribution.join(chunks))
        assertEquals(listOf(note),NoteDistribution.split(note,1))
        assertEquals(listOf("Ein langes Wort",""),NoteDistribution.split("Ein langes Wort",2))
        assertEquals("Coach\nAthlet",NoteDistribution.join(listOf("Coach","Athlet")))
        assertEquals("A. B. C.",NoteDistribution.join(NoteDistribution.split("A. B. C.",2)))
        assertEquals(listOf("",""),NoteDistribution.split("",2))
    }
    @Test fun captureAndConflictProtectExactNotesAndMerges() {
        val rows=MutableList(6){MutableList(9){""}}
        rows[0][1]="Order";rows[0][2]="Tag 1";rows[0][3]="Woche 1"
        rows[1][1]="Nr";rows[1][2]="Übung"
        listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v->rows[1][3+i]=v }
        rows[2][2]="Squat";rows[2][3]="2";rows[2][4]="5";rows[3][4]="5"
        rows[2][8]="Coach. ";rows[3][8]="Tiefe"
        val grid=Grid(rows.map { it.toList() },merges=listOf(MergeRegion(2,4,2,3),MergeRegion(2,4,3,4)))
        val d=GridDiscovery.discover(grid).days.single();val plan=PlanParser.day(grid,d,d.weeks.single())
        val e=plan.exercises.single();val key=ExerciseNames.key(e.name)
        assertEquals("Coach. Tiefe",e.noteText())
        val baseline=NoteWritePreview.capture(plan,e,grid)!!
        val c=NoteWritePreview.candidate(plan,key,"Neu. Noch etwas.",baseline,grid)!!
        assertEquals(listOf("Neu. ","Noch etwas."),c.values)
        assertEquals(listOf(0,1),c.changedIndices())
        rows[3][8]="Coach changed"
        assertNull(NoteWritePreview.candidate(plan,key,c.text,baseline,grid.copy(rows=rows.map { it.toList() })))
        assertNull(NoteWritePreview.capture(plan,e,grid.copy(hiddenRows=setOf(3))))
        assertNull(NoteWritePreview.capture(plan,e,grid.copy(merges=grid.merges+MergeRegion(2,5,8,9))))
        val sparse=grid.copy(rows=grid.rows.mapIndexed { i,r->if(i==3) r.take(8) else r })
        assertEquals("",NoteWritePreview.capture(plan,e,sparse)?.cells?.last()?.before)
        val mergedRows=grid.rows.map { it.toMutableList() };mergedRows[3][8]=""
        val merged=grid.copy(rows=mergedRows,merges=grid.merges+MergeRegion(2,4,8,9))
        val anchor=NoteWritePreview.capture(plan,e,merged)!!
        assertEquals(1,anchor.cells.size);assertEquals(MergeRegion(2,4,8,9),anchor.cells.single().merge)
    }
    @Test fun rawPreflightRequiresLiteralMatchingValue() {
        val id=CellIdentity("synthetic",7,2,8,"fp")
        val b=CellSnapshot(id,"Coach. ","string",AthleteField.NOTES,false,false,false,false,true)
        assertTrue(NoteWritePreview.matchesExpected(b,"Coach. "))
        assertFalse(NoteWritePreview.matchesExpected(b,"Coach."))
        assertFalse(NoteWritePreview.matchesExpected(b.copy(formula=true),"Coach. "))
        assertFalse(NoteWritePreview.matchesExpected(b.copy(protected=true),"Coach. "))
        assertFalse(NoteWritePreview.matchesExpected(b.copy(field=AthleteField.ACTUAL),"Coach. "))
        assertTrue(NoteWritePreview.matchesExpected(b.copy(rawType="blank",rawValue=null),""))
    }
}
