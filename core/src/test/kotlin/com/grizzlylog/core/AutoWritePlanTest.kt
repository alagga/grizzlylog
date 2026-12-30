package com.grizzlylog.core
import java.math.BigDecimal
import kotlin.test.*

class AutoWritePlanTest {
    private fun fixture(raw:String="",coachRpe:String=""):Pair<Grid,PlannedDay> {
        val rows=MutableList(6){MutableList(9){""}}
        rows[0][1]="Order";rows[0][2]="Tag 1";rows[0][3]="Woche 1"
        rows[1][1]="Nr";rows[1][2]="Übung"
        listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v->rows[1][3+i]=v }
        rows[2][2]="Warmup";rows[3][2]="Row";rows[3][3]="3";rows[3][4]="10";rows[3][5]=raw;rows[3][7]=coachRpe
        val g=Grid(rows);val d=GridDiscovery.discover(g).days.single()
        return g to PlanParser.day(g,d,d.weeks.single())
    }
    private val a=Actual(10,BigDecimal("50"),BigDecimal("8"))
    @Test fun conflictLocationNeverBecomesWritePermission() {
        assertEquals("AA10",SyncIssue.address(9,26))
        assertEquals("ZZ1",SyncIssue.address(0,701))
        val (g,p)=fixture()
        val out=AutoWritePlan.build(p,g.copy(hiddenColumns=setOf(5)),mapOf("3:1" to a),emptySet(),emptySet(),emptyMap(),emptyMap())
        assertTrue(out.changes.isEmpty())
        assertEquals("F4",out.issues.single().range)
        assertEquals("Row",out.issues.single().exercise)
        assertEquals("destination",out.issues.single().reason)
    }
    @Test fun partialGroupsArePositionalAndOnlyConfirmed() {
        val (g,p)=fixture()
        val out=AutoWritePlan.build(p,g,mapOf("3:1" to a),setOf("2:0"),emptySet(),emptyMap(),emptyMap())
        assertEquals(0,out.conflicts)
        assertEquals(listOf("✓","10x50@8 – –"),out.changes.map { it.after })
        val m=ImportMeasurements.grouped(out.changes.last().after,"10",3)!!
        assertEquals(a,m[0]?.actual);assertNull(m[1]);assertNull(m[2])
    }
    @Test fun explicitActualsWithDateFormattedRepRange() {
        val (g0,_)=fixture()
        val g=g0.copy(rows=g0.rows.mapIndexed { i,r->if(i==3) r.toMutableList().apply { set(4,"8-12") } else r },dateCells=setOf(3 to 4))
        val d=GridDiscovery.discover(g).days.single()
        val p=PlanParser.day(g,d,d.weeks.single())
        assertTrue(p.exercises.last().sets.first().ambiguousReps)
        val b=Actual(8,BigDecimal.ZERO,BigDecimal("10"),half=true,rough=true)
        val result=AutoWritePlan.build(p,g,mapOf("3:1" to b),emptySet(),emptySet(),emptyMap(),emptyMap())
        assertEquals(0,result.conflicts)
        assertEquals("8,5~x0@10 – –",result.changes.single().after)
        assertEquals(b,ImportMeasurements.grouped(result.changes.single().after,"8-12",3)!!.first()!!.editableActual)
    }
    @Test fun fixedWeightUsesFreeRepsAndPreservesCoachValues() {
        val (base,_)=fixture("45")
        val g=base.copy(rows=base.rows.mapIndexed { i,r->if(i==3) r.toMutableList().apply { set(4,"");set(7,"8") } else r })
        fun parse(grid:Grid):PlannedDay {
            val d=GridDiscovery.discover(grid).days.single()
            return PlanParser.day(grid,d,d.weeks.single())
        }
        val p=parse(g)
        val sameWeight=a.copy(kg=BigDecimal("45"))
        val all=mapOf("3:1" to sameWeight,"3:2" to a,"3:3" to sameWeight)
        fun build(grid:Grid=g,plan:PlannedDay=p,actuals:Map<String,Actual> = all,owned:Map<Pair<Int,Int>,String> = emptyMap()) =
            AutoWritePlan.build(plan,grid,actuals,emptySet(),emptySet(),emptyMap(),owned)
        val result=build()
        assertEquals(0,result.conflicts)
        val cell=result.changes.single()
        assertEquals(AthleteField.VARIABLE_REPS,cell.field)
        assertEquals(4,cell.cell.column)
        assertEquals("10@8 10x50@8 10@8",cell.after)
        assertEquals("10@8 – –",build(actuals=mapOf("3:1" to sameWeight)).changes.single().after)
        val after=g.copy(rows=g.rows.mapIndexed { i,r->if(i==3) r.toMutableList().apply { set(4,cell.after) } else r })
        val read=parse(after)
        assertEquals(p.fingerprint,read.fingerprint)
        assertEquals(listOf(sameWeight,a,sameWeight),read.exercises.last().sets.map { it.actual })
        assertEquals("45",after.cell(3,5))
        assertEquals("8",after.cell(3,7))
        assertTrue(build(after,read).changes.isEmpty())
        val changed=all+("3:2" to sameWeight)
        assertTrue(build(after,read,changed).changes.isEmpty())
        assertEquals("10@8 10@8 10@8",build(after,read,changed,mapOf((3 to 4) to cell.after)).changes.single().after)
        assertTrue(build(grid=g.copy(dateCells=setOf(3 to 4))).changes.isEmpty())
        val full=g.copy(rows=g.rows.mapIndexed { i,r->if(i==3) r.toMutableList().apply { set(4,"10") } else r })
        // With prescribed reps the formerly blocked deviation is now a
        // complete paired transfer instead of a free-Wdh write.
        val paired=build(full,parse(full))
        assertEquals(0,paired.conflicts)
        assertEquals("45",paired.changes.single { it.field==AthleteField.PRESERVE_TARGET_WEIGHT }.after)
        assertEquals("10x45@8 10x50@8 10x45@8",paired.changes.single { it.field==AthleteField.FIXED_WEIGHT_ACTUAL }.after)
        val moved=VerifiedWritePatch.apply(full,paired.changes.map { VerifiedCellChange(it.cell.row,it.cell.column,it.cell.before,it.after,it.field) })!!
        assertEquals("10",moved.cell(3,4));assertEquals("8",moved.cell(3,7))
        assertEquals(all.values.toList(),parse(moved).exercises.last().sets.map { it.actual })
    }
    @Test fun fixedWeightAndRepsUseCompleteIstKgGroupNotCoachRpe() {
        val (g,p)=fixture("50","7")
        val kept=mapOf("3:1" to a,"3:2" to a.copy(reps=9),"3:3" to a.copy(rpe=null))
        val partial=AutoWritePlan.build(p,g,mapOf("3:1" to a),emptySet(),emptySet(),emptyMap(),emptyMap())
        assertTrue(partial.changes.isEmpty()) // preserve the load for still-outstanding sets
        val out=AutoWritePlan.build(p,g,kept,emptySet(),emptySet(),emptyMap(),emptyMap())
        assertEquals(0,out.conflicts)
        val c=out.changes.single()
        assertEquals(AthleteField.FIXED_WEIGHT_ACTUAL,c.field)
        assertEquals(NoteCell(3,5,"50"),c.cell)
        assertEquals("10x50@8 9x50@8 10x50",c.after)
        val after=VerifiedWritePatch.apply(g,listOf(VerifiedCellChange(3,5,"50",c.after,c.field)))!!
        val d=GridDiscovery.discover(after).days.single()
        val p2=PlanParser.day(after,d,d.weeks.single())
        assertEquals(p.fingerprint,p2.fingerprint)
        assertEquals(kept.values.toList(),p2.exercises.last().sets.map { it.actual })
        assertEquals("10",after.cell(3,4))
        assertEquals("7",after.cell(3,7))
        assertTrue(AutoWritePlan.build(p2,after,kept,emptySet(),emptySet(),emptyMap(),emptyMap()).changes.isEmpty())
    }
    @Test fun ownershipAndReopen() {
        val old="10x50@8 – –";val (g,p)=fixture(old)
        val updated=a.copy(kg=BigDecimal("55"))
        fun plan(owned:Map<Pair<Int,Int>,String>,reopened:Set<String> = emptySet())=
            AutoWritePlan.build(p,g,mapOf("3:1" to updated),emptySet(),reopened,emptyMap(),owned)
        assertTrue(plan(emptyMap()).changes.isEmpty());assertEquals(1,plan(emptyMap()).conflicts)
        val owned=mapOf((3 to 5) to old)
        assertEquals("10x55@8 – –",plan(owned).changes.single().after)
        assertTrue(plan(owned,setOf("3:1")).changes.isEmpty())
        assertTrue(plan(mapOf((3 to 5) to "other")).changes.isEmpty())
        val same=AutoWritePlan.build(p,g,mapOf("3:1" to a),emptySet(),emptySet(),emptyMap(),emptyMap())
        assertTrue(same.changes.isEmpty());assertEquals(0,same.conflicts)
    }
    @Test fun individuallyPrefilledWeightIsNotCompletedAndAppendsActual() {
        val (base,_)=fixture()
        val g=base.copy(rows=base.rows.mapIndexed { i,r->r.toMutableList().apply {
            if(i==3) { set(3,"2");set(4,"10");set(5,"50");set(7,"7") }
            if(i==4) { set(4,"10");set(5,"50");set(7,"8-9") }
        } },merges=listOf(MergeRegion(3,5,2,3),MergeRegion(3,5,3,4)))
        val d=GridDiscovery.discover(g).days.single()
        val p=PlanParser.day(g,d,d.weeks.single())
        assertFalse(p.exercises.last().sets.first().completed)
        val result=AutoWritePlan.build(p,g,mapOf("3:1" to a),emptySet(),emptySet(),emptyMap(),emptyMap())
        assertEquals(0,result.conflicts)
        val c=result.changes.single()
        assertEquals(AthleteField.FIXED_WEIGHT_ACTUAL,c.field)
        assertEquals(NoteCell(3,5,"50"),c.cell)
        assertEquals("50@8",c.after)
        val after=VerifiedWritePatch.apply(g,listOf(VerifiedCellChange(3,5,"50",c.after,c.field)))!!
        val p2=PlanParser.day(after,d,d.weeks.single())
        assertEquals(p.fingerprint,p2.fingerprint)
        assertEquals("7",p2.exercises.last().sets.first().rpe)
        assertEquals(a,p2.exercises.last().sets.first().actual)
    }
    @Test fun freeRepsPartialCheckAndUnknownRpeRoundTrip() {
        val (base,_)=fixture("45")
        val g=base.copy(rows=base.rows.mapIndexed { i,r->if(i==3) r.toMutableList().apply { set(4,"");set(7,"8") } else r })
        fun parse(grid:Grid):PlannedDay {
            val d=GridDiscovery.discover(grid).days.single()
            return PlanParser.day(grid,d,d.weeks.single())
        }
        val p=parse(g)
        val a2=Actual(9,BigDecimal("45"),null,half=true,rough=true)
        val result=AutoWritePlan.build(p,g,mapOf("3:2" to a2),setOf("3:1"),emptySet(),emptyMap(),emptyMap())
        assertEquals(0,result.conflicts)
        val c=result.changes.single()
        assertEquals("✓ 9,5~x45 –",c.after)
        val after=g.copy(rows=g.rows.mapIndexed { i,r->if(i==3) r.toMutableList().apply { set(4,c.after) } else r })
        val p2=parse(after)
        assertEquals(p.fingerprint,p2.fingerprint)
        assertTrue(p2.exercises.last().sets[0].completed)
        assertEquals(a2,p2.exercises.last().sets[1].actual)
        assertFalse(p2.exercises.last().sets[2].completed)
        assertEquals("45",after.cell(3,5))
        assertEquals("8",after.cell(3,7))
        assertTrue(AutoWritePlan.build(p2,after,mapOf("3:2" to a2),setOf("3:1"),emptySet(),emptyMap(),emptyMap()).changes.isEmpty())
    }

    private fun individualFixed(rpeText:String="",kgTarget:String="",dates:Set<Pair<Int,Int>> = emptySet()):Grid {
        val (base,_)=fixture()
        return base.copy(rows=base.rows.mapIndexed { i,r->r.toMutableList().apply {
            if(i==3) { set(3,"2");set(4,"10");set(5,"50");set(6,kgTarget);set(7,rpeText) }
            if(i==4) { set(4,"10");set(5,"50") }
        } },merges=listOf(MergeRegion(3,5,2,3),MergeRegion(3,5,3,4)),dateCells=dates)
    }
    private fun parse(grid:Grid):PlannedDay {
        val d=GridDiscovery.discover(grid).days.single()
        return PlanParser.day(grid,d,d.weeks.single())
    }
    private fun writeFixed(grid:Grid,actual:Actual=a,owned:Map<Pair<Int,Int>,String> = emptyMap()):SyncPlan =
        AutoWritePlan.build(parse(grid),grid,mapOf("3:1" to actual),emptySet(),emptySet(),emptyMap(),owned)

    @Test fun appendAndDeviationRoundTripWithStableFingerprintAndProtectedCoachColumns() {
        val g=individualFixed(rpeText="7")
        val cell=writeFixed(g).changes.single()
        assertEquals("50@8",cell.after)
        assertEquals("9x50@8",writeFixed(g,a.copy(reps=9)).changes.single().after)
        assertEquals("10,5x50@8",writeFixed(g,a.copy(half=true)).changes.single().after)
        assertEquals("10~x50@8",writeFixed(g,a.copy(rough=true)).changes.single().after)
        assertEquals("10x50",writeFixed(g,a.copy(rpe=null)).changes.single().after)
        val after=VerifiedWritePatch.apply(g,listOf(VerifiedCellChange(3,5,"50",cell.after,cell.field)))!!
        assertEquals(parse(g).fingerprint,parse(after).fingerprint)
        assertEquals(a,parse(after).exercises.last().sets.first().actual)
        assertEquals("7",after.cell(3,7));assertEquals("10",after.cell(3,4))
        assertTrue(writeFixed(after).changes.isEmpty())
        val update=a.copy(rpe=BigDecimal("9"))
        assertTrue(writeFixed(after,update).changes.isEmpty())
        assertEquals("50@9",writeFixed(after,update,mapOf((3 to 5) to "50@8")).changes.single().after)
        assertTrue(writeFixed(g,owned=mapOf((3 to 5) to "different")).changes.isEmpty())
        assertTrue(writeFixed(g.copy(hiddenColumns=setOf(5))).changes.isEmpty())
        assertTrue(writeFixed(g.copy(merges=g.merges+MergeRegion(3,4,5,6))).changes.isEmpty())
        assertTrue(writeFixed(individualFixed(dates=setOf(3 to 5))).changes.isEmpty())
    }
    @Test fun dateFormattedFreeRpeCannotFallBackToOverwritingWeight() {
        val g=individualFixed(dates=setOf(3 to 7))
        assertTrue(writeFixed(g).changes.isEmpty())
        assertNull(VerifiedWritePatch.apply(g,listOf(VerifiedCellChange(3,7,"","8",AthleteField.SET_RPE))))
    }
    @Test fun prescribedRepsAndLoadUseFreeRpeForBothLayouts() {
        for(g in listOf(individualFixed(),fixture("50").first)) {
            val p=parse(g)
            val actuals=p.exercises.last().sets.mapIndexed { i,s->
                WorkoutChecklist.key(p.exercises.last(),s) to if(i==0) a.copy(rpe=null) else a.copy(kg=BigDecimal("55"))
            }.toMap()
            fun sync(grid:Grid)=AutoWritePlan.build(parse(grid),grid,actuals,emptySet(),emptySet(),emptyMap(),emptyMap())
            val out=sync(g)
            assertEquals(0,out.conflicts)
            assertTrue(out.changes.isNotEmpty())
            assertTrue(out.changes.all { it.field==AthleteField.SET_RPE && it.cell.column==7 })
            assertTrue(out.changes.first().after.startsWith("10x50"))
            val after=VerifiedWritePatch.apply(g,out.changes.map { VerifiedCellChange(it.cell.row,7,"",it.after,it.field) })!!
            assertEquals("10",after.cell(3,4))
            assertEquals("50",after.cell(3,5))
            assertEquals("",after.cell(3,6))
            assertEquals(p.fingerprint,parse(after).fingerprint)
            assertEquals(actuals.values.toList(),parse(after).exercises.last().sets.map { it.actual })
            assertTrue(sync(after).changes.isEmpty())
            assertTrue(sync(g.copy(hiddenColumns=setOf(7))).changes.isEmpty())
        }
    }
    @Test fun partialRpeGroupOnlyExtendsVerifiedUnchangedResult() {
        val (g,_)=fixture("50")
        fun sync(grid:Grid,n:Int,receipt:Map<Pair<Int,Int>,String> = emptyMap())=
            AutoWritePlan.build(parse(grid),grid,(1..n).associate { "3:$it" to a.copy(rpe=null) },
                emptySet(),emptySet(),emptyMap(),receipt)
        fun apply(grid:Grid,change:SyncCell)=VerifiedWritePatch.apply(grid,listOf(
            VerifiedCellChange(3,7,change.cell.before,change.after,change.field)))!!
        val one=sync(g,1).changes.single()
        assertEquals(NoteCell(3,7,""),one.cell)
        assertEquals("10x50 – –",one.after)
        val after=apply(g,one)
        val receipt=mapOf((3 to 7) to one.after)
        assertTrue(sync(after,2).changes.isEmpty())
        val two=sync(after,2,receipt).changes.single()
        assertEquals("10x50 10x50 –",two.after)
        val edited=apply(g,one.copy(after="9x50 – –"))
        assertTrue(sync(edited,2,receipt).changes.isEmpty())
        assertTrue(sync(edited,2,receipt).conflicts>0)
        val done=apply(after,two)
        assertEquals("50",done.cell(3,5))
        assertEquals(parse(g).fingerprint,parse(done).fingerprint)
    }

    @Test fun onlyExactVerifiedRestoredTargetCanExplainChangedIdentity() {
        val raw="10x50 10x50 10x50"
        val (g,p)=fixture(raw)
        val after=VerifiedWritePatch.apply(g,listOf(VerifiedCellChange(3,6,"","50")))!!
        val owned=mapOf((3 to 5) to raw)
        fun check(grid:Grid,prior:String=p.fingerprint,receipt:Map<Pair<Int,Int>,String> = owned)=
            FixedWeightActualWrite.restoredTarget(parse(grid),grid,prior,receipt)
        assertEquals(3,check(after))
        assertNull(check(after,"other"))
        assertNull(check(after,receipt=emptyMap()))
        assertNull(check(after,receipt=owned+((3 to 6) to "50")))
        assertNull(check(VerifiedWritePatch.apply(g,listOf(VerifiedCellChange(3,6,"","51")))!!))
    }
    @Test fun fixedWeightRawGuardRequiresExactLiteralOrNumericEvidence() {
        fun allow(type:String,raw:String?,shown:String="145",effectiveStr:String?=null,effectiveNum:String?=null)=
            FixedWeightActualWrite.matchesRaw("145",type,raw,shown,effectiveStr,effectiveNum)
        assertTrue(allow("number","145.0",effectiveNum="145"))
        assertTrue(allow("string","145",effectiveStr="145"))
        assertFalse(allow("number","145.1",effectiveNum="145.1"))
        assertFalse(allow("formula","=145",effectiveNum="145"))
        assertFalse(allow("blank",null,effectiveNum="145"))
        assertFalse(allow("string","145",effectiveStr="146"))
        assertFalse(allow("number","145",shown="144",effectiveNum="145"))
    }
    @Test fun legacySplitRpeRemainsReadableButNeverWrittenEvenWithOwnership() {
        val g=individualFixed(rpeText="8").copy(literalRpeTextCells=setOf(3 to 7))
        assertEquals(a,parse(g).exercises.last().sets.first().actual)
        assertTrue(writeFixed(g).changes.isEmpty())
        val result=writeFixed(g,a.copy(rpe=BigDecimal("9")),mapOf((3 to 7) to "8"))
        assertTrue(result.changes.isEmpty())
        assertEquals(1,result.conflicts)
    }
    @Test fun differingPrefilledWeightPreservesOriginalInEmptyTargetAndUpdatesIdentity() {
        val different=a.copy(kg=BigDecimal("55"))
        val g=individualFixed(rpeText="7")
        val plan=parse(g)
        val out=writeFixed(g,different)
        assertEquals(0,out.conflicts)
        val target=out.changes.single { it.field==AthleteField.PRESERVE_TARGET_WEIGHT }
        val result=out.changes.single { it.field==AthleteField.FIXED_WEIGHT_ACTUAL }
        assertEquals(NoteCell(3,6,""),target.cell)
        assertEquals("50",target.after)
        assertEquals(NoteCell(3,5,"50"),result.cell)
        assertEquals("55@8",result.after)
        assertTrue(FixedWeightActualWrite.validPairs(plan,out.cells))
        assertFalse(FixedWeightActualWrite.validPairs(plan,listOf(result)))
        assertFalse(FixedWeightActualWrite.validPairs(plan,listOf(target)))
        assertFalse(FixedWeightActualWrite.validPairs(plan,listOf(result,target.copy(after="55"))))
        assertFalse(FixedWeightActualWrite.validPairs(plan,listOf(result,target.copy(cell=target.cell.copy(row=4)))))
        val after=VerifiedWritePatch.apply(g,out.changes.map { VerifiedCellChange(it.cell.row,it.cell.column,it.cell.before,it.after,it.field) })!!
        val parsed=parse(after)
        assertNotEquals(plan.fingerprint,parsed.fingerprint)
        assertEquals(FixedWeightActualWrite.transitionedFingerprint(plan,mapOf(3 to "50")),parsed.fingerprint)
        assertEquals(different,parsed.exercises.last().sets.first().actual)
        assertEquals(BigDecimal("50"),parsed.exercises.last().sets.first().target.kg)
        assertEquals("7",after.cell(3,7)); assertEquals("10",after.cell(3,4))
        assertTrue(writeFixed(after,different).changes.isEmpty())
        val owned=mapOf((3 to 5) to result.after)
        val corrected=different.copy(reps=9)
        assertEquals("9x55@8",writeFixed(after,corrected,owned).changes.single().after)
        val edited=after.copy(rows=after.rows.mapIndexed { i,r->if(i==3) r.toMutableList().apply { set(7,"9") } else r })
        assertNotEquals(parsed.fingerprint,parse(edited).fingerprint)
    }

    @Test fun transferBlockedWhenTargetUnsafeAndExistingTargetNeverOverwritten() {
        val different=a.copy(kg=BigDecimal("55"))
        val g=individualFixed(rpeText="7")
        for(grid in listOf(g.copy(hiddenColumns=setOf(6)),g.copy(dateCells=setOf(3 to 6)),
            g.copy(merges=g.merges+MergeRegion(3,4,6,7)),individualFixed(kgTarget="text"))) {
            assertTrue(writeFixed(grid,different).changes.isEmpty())
        }
        assertTrue(writeFixed(g,different,owned=mapOf((3 to 6) to "50")).changes.isEmpty())
        val existing=individualFixed(kgTarget="50",rpeText="7")
        val c=writeFixed(existing,different).changes.single()
        assertEquals("55@8",c.after)
        assertEquals(5,c.cell.column)
        assertTrue(writeFixed(g,a).changes.none { it.field==AthleteField.PRESERVE_TARGET_WEIGHT })
    }

    @Test fun sharedScalarTransferWaitsUntilAllSetsConfirmed() {
        val (g,p)=fixture("50","7")
        val changed=a.copy(kg=BigDecimal("55"))
        val all=mapOf("3:1" to a,"3:2" to changed,"3:3" to a)
        fun build(values:Map<String,Actual>)=AutoWritePlan.build(p,g,values,emptySet(),emptySet(),emptyMap(),emptyMap())
        assertTrue(build(all-"3:3").changes.isEmpty())
        val out=build(all)
        assertEquals(0,out.conflicts)
        assertEquals(setOf(AthleteField.FIXED_WEIGHT_ACTUAL,AthleteField.PRESERVE_TARGET_WEIGHT),out.changes.map { it.field }.toSet())
        assertTrue(FixedWeightActualWrite.validPairs(p,out.cells))
        val after=VerifiedWritePatch.apply(g,out.changes.map { VerifiedCellChange(it.cell.row,it.cell.column,it.cell.before,it.after,it.field) })!!
        val parsed=parse(after)
        assertEquals(FixedWeightActualWrite.transitionedFingerprint(p,mapOf(3 to "50")),parsed.fingerprint)
        assertEquals(all.values.toList(),parsed.exercises.last().sets.map { it.actual })
        assertTrue(parsed.exercises.last().sets.all { it.target.kg==BigDecimal("50") })
    }

    @Test fun sessionRpeWritesOnlyUniqueHeaderAndProtectsExternalScore() {
        val (base,_)=fixture()
        fun withHeader(text:String)=base.copy(rows=base.rows.mapIndexed { i,r->if(i==0) r.toMutableList().apply { set(8,text) } else r })
        fun build(g:Grid,score:String="8.5",owned:Map<Pair<Int,Int>,String> = emptyMap()):SyncPlan {
            val d=GridDiscovery.discover(g).days.single();val p=PlanParser.day(g,d,d.weeks.single())
            return AutoWritePlan.build(p,g,emptyMap(),emptySet(),emptySet(),emptyMap(),owned,BigDecimal(score))
        }
        val g=withHeader("Session RPE: ")
        val out=build(g)
        val cell=out.changes.single()
        assertEquals(AthleteField.SESSION_RPE,cell.field)
        assertEquals(NoteCell(0,8,"Session RPE: "),cell.cell)
        assertEquals("Session RPE: 8,5",cell.after)
        val d=GridDiscovery.discover(g).days.single();val p=PlanParser.day(g,d,d.weeks.single())
        assertTrue(WriteGuard.contains(WriteGuard.windows(g,p)!!,0,8))
        val after=VerifiedWritePatch.apply(g,listOf(VerifiedCellChange(0,8,cell.cell.before,cell.after)))!!
        val d2=GridDiscovery.discover(after).days.single()
        assertEquals("8,5",d2.weeks.single().sessionRpeText)
        assertEquals(p.fingerprint,PlanParser.day(after,d2,d2.weeks.single()).fingerprint)
        assertTrue(build(after).changes.isEmpty())
        assertEquals(1,build(after,"9").conflicts)
        assertEquals("Session RPE: 9",build(after,"9",mapOf((0 to 8) to cell.after)).changes.single().after)
        assertTrue(build(g.copy(merges=listOf(MergeRegion(0,1,7,9)))).changes.isEmpty())
        assertTrue(build(g.copy(dateCells=setOf(0 to 8))).changes.isEmpty())
        assertTrue(build(withHeader("Session RPE: unknown")).changes.isEmpty())
        assertTrue(build(base).changes.isEmpty())
    }

    @Test fun allGroupedSheetResultsUseSpacesAndKeepLegacyReads() {
        val (g,p)=fixture()
        val actuals=mapOf("3:1" to a,"3:2" to a.copy(rpe=null),"3:3" to a.copy(reps=9,half=true))
        val out=AutoWritePlan.build(p,g,actuals,emptySet(),emptySet(),emptyMap(),emptyMap())
        assertEquals(0,out.conflicts)
        val cell=out.changes.single()
        assertEquals("10x50@8 10x50 9,5x50@8",cell.after)
        for(raw in listOf(cell.after,"10x50@8; 10x50@?; 9,5x50@8")) {
            assertEquals(actuals.values.toList(),ImportMeasurements.grouped(raw,"10",3)!!.map { it?.editableActual })
        }
        val after=VerifiedWritePatch.apply(g,listOf(VerifiedCellChange(3,5,"",cell.after)))!!
        val day=GridDiscovery.discover(after).days.single()
        val p2=PlanParser.day(after,day,day.weeks.single())
        assertEquals(p.fingerprint,p2.fingerprint)
        assertTrue(AutoWritePlan.build(p2,after,actuals,emptySet(),emptySet(),emptyMap(),emptyMap()).changes.isEmpty())
        val old="10x50@8; 10x50@?; 9,5x50@8"
        val historical=VerifiedWritePatch.apply(g,listOf(VerifiedCellChange(3,5,"",old)))!!
        val d=GridDiscovery.discover(historical).days.single()
        assertTrue(AutoWritePlan.build(PlanParser.day(historical,d,d.weeks.single()),historical,actuals,emptySet(),emptySet(),emptyMap(),emptyMap()).changes.isEmpty())
    }
}
