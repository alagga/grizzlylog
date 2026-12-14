package com.grizzlylog.core

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.*

class ProjectionCodecTest {
    private fun decimal(s:String)=BigDecimal(s)
    @Test fun roundTripRetainsPlanIdentityReviewAndStatistics() {
        val w=WeekPreview("Woche 1",1,3,0,Publication.AVAILABLE,listOf(2),9,sessionRpeText="8")
        val d=DayPreview("Montag",0,listOf(w,w.copy(label="Woche 2",number=2,startColumn=10)))
        val m=ImportedMeasurement("3x120,5@8","3","120,5","8",decimal("3"),decimal("120.5"),decimal("8"),
            NumericInterval(decimal("7"),decimal("8")),annotation="note",repsFromPrescription=true,rpeDate=true,
            rpeSides=NumericInterval(decimal("8"),decimal("9")))
        val s=PlanSet(1,2,"3","120.5","8","3x120,5@8",Actual(3,decimal("120.5"),decimal("8"),true,true),true,"Test",
            ambiguousReps=true,importDetail="qualifier",ambiguousKg=true,ambiguousRpe=true,identityAmbiguousReps=false,
            measurement=m,coachWeight="120",resultOffset=4)
        val e=PlanExercise("Squat",2,2,Layout.INDIVIDUAL,listOf(s),"raw",true,"note",false,"text","suffix")
        val p=PlannedDay(d,w,listOf(e),listOf(e.copy(name="High bar squat")))
        val f=ImportFinding(ReviewKind.COUNT_MISMATCH,w.label,d.title,2,3,e.name,"detail",1,"2",true,true,true,2,1,"2",true)
        val date=LocalDate.of(2026,1,1)
        val meta=StatsBlockDate(date,4)
        val moment=StatsMoment("context","Block 1",w.label,d.title,1,1,3,date,true)
        val dataset=StatsDataset(listOf(StatsSet("set","Squat",moment,3.5,120.5,8.0,false,timed=true,comparable=false)),
            listOf(StatsSession(moment,8.0)),setOf("Block 1"),2,mapOf("Block 1" to meta))
        val value=CachedProjection(Discovery(listOf(d),listOf("warning")),listOf(1 to p),listOf(f),meta,dataset)
        val restored=ProjectionCodec.decode(ProjectionCodec.encode(value))
        assertEquals(value,restored)
        assertEquals(p.fingerprint,restored.days.single().second.fingerprint)
        assertEquals(f.acknowledgementKey("sheet",1),restored.review.single().acknowledgementKey("sheet",1))
        assertEquals(value.copy(statistics=null),ProjectionCodec.decode(ProjectionCodec.encode(value.copy(statistics=null))))
    }
    @Test fun malformedOrOldPayloadIsRejected() {
        val value=CachedProjection(Discovery(emptyList(),emptyList()),emptyList(),emptyList(),null)
        val bytes=ProjectionCodec.encode(value)
        assertFails { ProjectionCodec.decode(bytes.copyOf(bytes.size-1)) }
        assertFails { ProjectionCodec.decode(bytes+byteArrayOf(0)) }
        assertFails { ProjectionCodec.decode(bytes.copyOf().apply { this[3]=0 }) }
    }
    @Test fun canonicalKeyIncludesParserInputsAndIsOrderIndependent() {
        val grid=Grid(listOf(listOf("A","2"),listOf("B","8")),hiddenRows=setOf(8,9),hiddenColumns=setOf(8),
            merges=listOf(MergeRegion(0,1,0,2)),dateCells=setOf(0 to 1),confirmedNonDateCells=setOf(0 to 1))
        val red=setOf(0 to 1,1 to 1)
        val links=mapOf((0 to 0) to listOf("https://example.com/a"),(1 to 0) to listOf("https://example.com/b"))
        val names=mapOf((0 to 0) to "A",(1 to 0) to "B")
        fun key(g:Grid=grid,r:Set<Pair<Int,Int>> = red,l:Map<Pair<Int,Int>,List<String>> = links,
                n:Map<Pair<Int,Int>,String> = names,sheet:String="source",tab:Int=1,title:String="Block 1") =
            ProjectionCodec.inputKey(sheet,tab,title,g,r,l,n)
        val original=key()
        assertEquals(original,key(grid.copy(rows=grid.rows.map { it+"" },hiddenRows=linkedSetOf(9,8)),
            linkedSetOf(1 to 1,0 to 1),links.entries.reversed().associate { it.toPair() },names.entries.reversed().associate { it.toPair() }))
        for(changed in listOf(key(grid.copy(rows=listOf(listOf("A","3"),listOf("B","8")))),
            key(grid.copy(hiddenRows=emptySet())),key(grid.copy(hiddenColumns=emptySet())),key(grid.copy(merges=emptyList())),
            key(grid.copy(dateCells=emptySet())),key(grid.copy(confirmedNonDateCells=emptySet())),key(grid.copy(literalRpeTextCells=setOf(0 to 1))),key(r=emptySet()),key(l=emptyMap()),
            key(n=emptyMap()),key(sheet="other"),key(tab=2),key(title="Block 2"))) assertNotEquals(original,changed)
    }
}
