package com.grizzlylog.core
import java.math.BigDecimal
import kotlin.test.*

class AutoWritePlanTest {
    private fun fixture(raw:String=""):Pair<Grid,PlannedDay> {
        val rows=MutableList(6){MutableList(9){""}}
        rows[0][1]="Order";rows[0][2]="Tag 1";rows[0][3]="Woche 1"
        rows[1][1]="Nr";rows[1][2]="Übung"
        listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v->rows[1][3+i]=v }
        rows[2][2]="Warmup";rows[3][2]="Row";rows[3][3]="3";rows[3][4]="10";rows[3][5]=raw
        val g=Grid(rows);val d=GridDiscovery.discover(g).days.single()
        return g to PlanParser.day(g,d,d.weeks.single())
    }
    private val a=Actual(10,BigDecimal("50"),BigDecimal("8"))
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
        assertEquals(1,build(full,parse(full)).conflicts)
        assertTrue(build(full,parse(full)).changes.isEmpty())
    }
    @Test fun fixedWeightAndRepsUseFreeSetRpeOnly() {
        val (g,p)=fixture("45")
        val result=AutoWritePlan.build(p,g,mapOf("3:1" to a),emptySet(),emptySet(),emptyMap(),emptyMap())
        val c=result.changes.single()
        assertEquals(AthleteField.SET_RPE,c.field)
        assertEquals(7,c.cell.column)
        assertEquals("10x50@8 – –",c.after)
        val after=g.copy(rows=g.rows.mapIndexed { i,r->if(i==3) r.toMutableList().apply { set(7,c.after) } else r })
        val d=GridDiscovery.discover(after).days.single()
        val p2=PlanParser.day(after,d,d.weeks.single())
        assertEquals(p.fingerprint,p2.fingerprint)
        assertEquals(a,p2.exercises.last().sets.first().actual)
        assertEquals("45",after.cell(3,5))
        assertEquals("10",after.cell(3,4))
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
    @Test fun individualScalarUsesFreeRpeAndDoesNotCountAsCompleted() {
        val (base,_)=fixture()
        val g=base.copy(rows=base.rows.mapIndexed { i,r->r.toMutableList().apply {
            if(i==3) { set(3,"2");set(4,"10");set(5,"45") }
            if(i==4) { set(4,"10");set(5,"46") }
        } },merges=listOf(MergeRegion(3,5,2,3),MergeRegion(3,5,3,4)))
        val d=GridDiscovery.discover(g).days.single()
        val p=PlanParser.day(g,d,d.weeks.single())
        assertFalse(p.exercises.last().sets.first().completed)
        val result=AutoWritePlan.build(p,g,mapOf("3:1" to a),emptySet(),emptySet(),emptyMap(),emptyMap())
        assertEquals(0,result.conflicts)
        val c=result.changes.single()
        assertEquals(AthleteField.SET_RPE,c.field)
        assertEquals(7,c.cell.column)
        assertEquals("",c.cell.before)
        assertEquals("10x50@8",c.after)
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
        assertEquals("✓ 9,5~@? –",c.after)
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
}
