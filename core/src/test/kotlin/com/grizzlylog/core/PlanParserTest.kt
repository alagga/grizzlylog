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
    @Test fun scalarCoachWeightsAreTargetsNotPerformedSets() {
        val rows=MutableList(10){MutableList(9){""}}
        rows[0][1]="Order";rows[0][2]="Monday";rows[0][3]="Woche 1"
        rows[1][1]="Nr";rows[1][2]="Übung"
        listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v -> rows[1][3+i]=v }
        rows[2][2]="Lift";rows[2][3]="2";rows[2][4]="3";rows[2][5]="105,5";rows[3][4]="3";rows[3][5]="110";rows[3][7]="7"
        rows[4][2]="Accessory";rows[4][3]="2";rows[4][5]="55";rows[4][7]="8"
        rows[5][2]="Warmup jumps";rows[5][3]="2";rows[5][4]="10";rows[5][5]="6"
        rows[6][2]="Explicit target";rows[6][3]="2";rows[6][4]="8-12";rows[6][5]="60";rows[6][6]="65";rows[6][7]="8"
        rows[7][2]="Old record";rows[7][3]="2";rows[7][4]="12@8 10@9";rows[7][5]="70"
        rows[8][2]="Date";rows[8][3]="2";rows[8][4]="10";rows[8][5]="42"
        val g=Grid(rows,merges=listOf(MergeRegion(2,4,2,3),MergeRegion(2,4,3,4)),dateCells=setOf(8 to 5))
        fun plan(grid:Grid):PlannedDay { val day=GridDiscovery.discover(grid).days.single();return PlanParser.day(grid,day,day.weeks.single()) }
        val p=plan(g)
        val lift=p.exercises.first()
        assertEquals(listOf("105,5","110"),lift.sets.map { it.targetKg })
        assertEquals(listOf("105.5","110"),lift.sets.map { it.target.kg?.toPlainString() })
        assertTrue(lift.sets.none { it.completed || it.measurement!=null })
        val accessory=p.exercises[1]
        assertEquals(listOf("55","55"),accessory.sets.map { it.target.kg?.toPlainString() })
        assertTrue(accessory.sets.all { it.target.reps==null && it.target.rpe?.toPlainString()=="8" && !it.completed })
        assertEquals("6",p.exercises[2].sets.first().targetKg)
        assertEquals("65",p.exercises[3].sets.first().targetKg)
        assertEquals(listOf(12,10),p.exercises[4].sets.map { it.actual?.reps })
        assertTrue(p.exercises[5].sets.all { it.target.kg==null && !it.completed })
        assertEquals(2,WorkoutChecklist.importedKeys(p).size)
        assertFalse(WorkoutChecklist.hasImportedProgress(p.copy(exercises=p.exercises.take(4))))
        assertTrue(WorkoutChecklist.hasImportedProgress(p))
        val updated=g.copy(rows=g.rows.mapIndexed { i,r->if(i==2) r.toMutableList().apply { set(5,"105,5@7") } else r })
        val after=plan(updated)
        assertTrue(after.exercises.first().sets.first().completed)
        assertEquals(p.fingerprint,after.fingerprint)
    }
}
