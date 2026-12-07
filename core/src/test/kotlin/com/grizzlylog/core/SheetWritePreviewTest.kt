package com.grizzlylog.core
import kotlin.test.*

class SheetWritePreviewTest {
    private val id=CellIdentity("synthetic",7,3,5,"fingerprint")
    private val blank=CellSnapshot(id,null,"blank",AthleteField.ACTUAL,false,false,false,false,true)
    @Test fun onlyEmptyVerifiedCells() {
        assertTrue(SheetWritePreview.canFill(blank,blank))
        assertFalse(SheetWritePreview.canFill(blank,blank.copy(rawType="string",rawValue="100@7")))
        assertFalse(SheetWritePreview.canFill(blank,blank.copy(formula=true)))
        assertFalse(SheetWritePreview.canFill(blank,blank.copy(protected=true)))
        assertFalse(SheetWritePreview.canFill(blank,blank.copy(hidden=true)))
        assertFalse(SheetWritePreview.canFill(blank,blank.copy(richText=true)))
        assertFalse(SheetWritePreview.canFill(blank,blank.copy(identity=id.copy(structureFingerprint="changed"))))
        assertFalse(SheetWritePreview.canFill(blank,blank.copy(field=AthleteField.SESSION_RPE)))
        assertFalse(SheetWritePreview.canFill(blank.copy(rawValue=""),blank.copy(rawValue="")))
        assertEquals("AA4",SheetWritePreview.a1(3,26))
    }
    @Test fun groupedRequiresAllSets() {
        val w=WeekPreview("Woche 1",1,3,0,Publication.AVAILABLE,listOf(2),null)
        val d=DayPreview("Tag 1",0,listOf(w))
        val s=PlanSet(1,2,"10","","8","",null,false,"")
        val e=PlanExercise("Row",2,2,Layout.GROUPED,listOf(s,s.copy(index=2)))
        val p=PlannedDay(d,w,listOf(e))
        val grid=Grid(List(4){List(10){""}})
        val a=Actual(10,"20".toBigDecimal(),"8".toBigDecimal())
        val one=mapOf("2:1" to a)
        val both=one+("2:2" to a)
        assertTrue(SheetWritePreview.candidates(p,one,grid).isEmpty())
        assertEquals("10x20@8; 10x20@8",SheetWritePreview.candidates(p,both,grid).single().value)
        assertTrue(SheetWritePreview.candidates(p,both,grid.copy(hiddenRows=setOf(2))).isEmpty())
        assertTrue(SheetWritePreview.candidates(p.copy(week=w.copy(legacy=true)),both,grid).isEmpty())
        assertTrue(SheetWritePreview.candidates(p,both,grid.copy(merges=listOf(MergeRegion(2,3,5,6)))).isEmpty())
    }
}
