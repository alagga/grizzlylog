package com.grizzlylog.core

import kotlin.test.*

class PlanParserTest {
    @Test fun legacyGroups() {
        assertEquals(listOf(12,11),PlanParser.groupedActual("12x150@8 11@8,5","10-12",2)?.map { it.reps })
        assertEquals(listOf(12,11),PlanParser.groupedActual("235","12@8 11@8,5",2)?.map { it.reps })
        assertNull(PlanParser.groupedActual("12x150@8/7 11@8","10-12",2))
        assertNull(PlanParser.groupedActual("12@8 11@8","12",2))
        assertNull(PlanParser.groupedActual("12x150@8; 11x150@8; 10x150@8","12",2))
        assertNull(PlanParser.groupedActual("235","12",2))
    }
    @Test fun mergedSetsAndMismatch() {
        val rows=MutableList(8){MutableList(9){""}}
        rows[0][1]="Order";rows[0][2]="Monday";rows[0][3]="Woche 1"
        rows[1][1]="Nr";rows[1][2]="Übung"
        listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v -> rows[1][3+i]=v }
        rows[2][2]="Squat";rows[2][3]="2";rows[2][4]="5";rows[2][5]="100@7";rows[3][4]="4";rows[3][7]="8"
        rows[5][2]="Row";rows[5][3]="3";rows[5][4]="8-12";rows[5][7]="8"
        val grid=Grid(rows,merges=listOf(MergeRegion(2,5,2,3),MergeRegion(2,5,3,4)))
        val day=GridDiscovery.discover(grid).days.single()
        val plan=PlanParser.day(grid,day,day.weeks.single(),setOf(3 to 5))
        assertEquals(2,plan.exercises.first().sets.size)
        assertTrue(plan.exercises.first().sets[1].film)
        assertFalse(plan.exercises.first().countMismatch)
        assertEquals(Layout.GROUPED,plan.exercises[1].layout)
        assertEquals(3,plan.exercises[1].sets.size)
        val hidden=grid.copy(hiddenRows=setOf(3))
        val hd=GridDiscovery.discover(hidden).days.single()
        assertTrue(PlanParser.day(hidden,hd,hd.weeks.single()).exercises.first().countMismatch)
        assertNotEquals(plan.fingerprint,PlanParser.day(hidden,hd,hd.weeks.single()).fingerprint)
    }
    @Test fun preservePartialWithoutShifting() {
        val x=PlanParser.groupedSlots("11x60@10; 10,5x57,5@10; 8x55@9","10-15",3)!!
        assertEquals(11,x[0]?.reps)
        assertNull(x[1])
        assertEquals(8,x[2]?.reps)
        assertNull(PlanParser.groupedSlots("bad; 9@8","10",2))
        val a=PlanParser.individualActual("160@6-6,5",6)!!
        assertEquals(6,a.reps)
        assertNull(a.rpe)
        assertNull(PlanParser.individualActual("@6",6))
    }
    @Test fun digestRemainsCompatible() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",PlanParser.digest("abc"))
        val raw="Woche 4 – Kniebeuge"
        val expected=java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
        assertEquals(expected,PlanParser.digest(raw))
    }
    @Test fun uncertainAndFractionalGroupsPreserveFollowingSet() {
        val a=PlanParser.groupedSlots("12x50@9/8 10@8","8-12",2)!!
        assertEquals(12,a[0]?.reps)
        assertEquals("8.5",a[0]?.rpe?.toPlainString())
        assertEquals(10,a[1]?.reps)
        assertEquals("50",a[1]?.kg?.toPlainString())
        val b=PlanParser.groupedSlots("10,5x40@9 9@8","8-12",2)!!
        assertNull(b[0])
        assertEquals(9,b[1]?.reps)
        assertEquals("40",b[1]?.kg?.toPlainString())
        val c=PlanParser.groupedSlots("40","12@8/7 10@8",2)!!
        assertEquals("7.5",c[0]?.rpe?.toPlainString())
        assertEquals(10,c[1]?.reps)
        assertNull(PlanParser.groupedSlots("10@8 9@8","8-12",2))
        val d=PlanParser.groupedSlots("12x50@8;bad;9@8","8-12",3)!!
        assertNull(d[1])
        assertNull(d[2])
        val e=PlanParser.groupedSlots("12x50@8 ?x45@8 10@8","8-12",3)!!
        assertEquals(12,e[0]?.reps)
        assertNull(e[1])
        assertEquals("45",e[2]?.kg?.toPlainString())
        val f=PlanParser.groupedSlots("12x50@8 x45@8 10@8","8-12",3)!!
        assertNull(f[1])
        assertEquals(10,f[2]?.reps)
        assertEquals(2,PlanParser.groupedSlots("12x50@8 10@8 (+2)","8-12",2)?.count { it!=null })
        assertEquals(12,PlanParser.groupedSlots("12x50@8 ?","8-12",2)?.first()?.reps)
    }
    @Test fun formattedDateMetadataDoesNotDetachExistingPlan() {
        val rows=MutableList(4){MutableList(9){""}}
        rows[0][1]="Order";rows[0][2]="Monday";rows[0][3]="Woche 1"
        rows[1][1]="Nr";rows[1][2]="Übung"
        listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v -> rows[1][3+i]=v }
        rows[2][2]="Row";rows[2][3]="2";rows[2][4]="8";rows[2][7]="7,5"
        val old=Grid(rows,dateCells=setOf(2 to 4,2 to 7,3 to 7))
        val verified=old.copy(confirmedNonDateCells=setOf(2 to 4,2 to 7))
        fun plan(g:Grid):PlannedDay {
            val d=GridDiscovery.discover(g).days.single()
            return PlanParser.day(g,d,d.weeks.single())
        }
        assertEquals(plan(old).fingerprint,plan(verified).fingerprint)
        assertEquals(8,plan(verified).exercises.single().sets.first().target.reps)
        assertEquals("7.5",plan(verified).exercises.single().sets.first().target.rpe?.toPlainString())
        assertFalse(old.ambiguousDate(3,7))
        assertTrue(old.ambiguousDate(2,7))
        assertTrue(PlanParser.isRange("6-10"))
    }
}
