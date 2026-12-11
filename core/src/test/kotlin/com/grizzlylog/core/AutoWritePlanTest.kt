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
}
