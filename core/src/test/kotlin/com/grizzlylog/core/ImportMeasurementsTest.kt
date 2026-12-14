package com.grizzlylog.core

import kotlin.test.*

class ImportMeasurementsTest {
    @Test fun exactDecimalAndSignedEvidenceWithoutInventingActual() {
        val a=ImportMeasurements.grouped("7,5x55@10 6,5@10 5,5@10","6-10",3)!!
        assertEquals(listOf("7.5","6.5","5.5"),a.map { it?.reps?.toPlainString() })
        assertTrue(a.all { it?.kg?.toPlainString()=="55" && it?.actual==null })
        val b=ImportMeasurements.grouped("10x-36@10 7~@10","8-12",2)!!
        assertEquals("-36",b[0]?.kg?.toPlainString())
        assertNull(b[0]?.actual)
        assertEquals("7",b[1]?.reps?.toPlainString())
        assertEquals("-36",b[1]?.kg?.toPlainString())
        val c=ImportMeasurements.legacy("12","","")!!
        assertEquals("12",c.reps?.toPlainString());assertNull(c.kg);assertNull(c.actual)
        assertNull(ImportMeasurements.legacy("","",""))
        assertNull(ImportMeasurements.legacy("06. Aug","100","8",repDate=true)?.reps)
    }
    @Test fun positionalSlotsAndAnnotations() {
        val a=ImportMeasurements.grouped("12x50@8;;10x40@9","8-12",3)!!
        assertEquals(12,a[0]?.actual?.reps)
        assertNull(a[1]);assertEquals(10,a[2]?.actual?.reps)
        assertNull(PlanParser.groupedActual("12x50@8;;10x40@9","8-12",3))
        val b=ImportMeasurements.grouped("9x52,5@10 (long rest) 8,5@10 7@10","8-12",3)!!
        assertEquals("(long rest)",b[0]?.annotation)
        assertEquals("8.5",b[1]?.reps?.toPlainString())
        assertEquals("52.5",b[2]?.actual?.kg?.toPlainString())
        val c=ImportMeasurements.grouped("11@140@9 7x140@9","8-12",2)!!
        assertNull(c[0]?.actual);assertEquals(7,c[1]?.actual?.reps)
        assertNull(ImportMeasurements.grouped("12x50@8 10@8 9@8","8-12",2))
        val d=ImportMeasurements.grouped("8x2??@7,5","8-12",1)!!.single()!!
        assertEquals("8",d.reps?.toPlainString());assertNull(d.kg)
        assertNull(ImportMeasurements.grouped("12x50@810@8","8-12",2)?.firstOrNull()?.actual)
    }
    @Test fun rpeAndTargetsRemainRanges() {
        val m=ImportMeasurements.individual("160@6,5-7",6)!!
        assertEquals(6,m.actual?.reps);assertNull(m.actual?.rpe)
        assertEquals("6.5",m.rpeRange?.low?.toPlainString())
        assertEquals("7",m.rpeRange?.high?.toPlainString())
        assertEquals("8",NumericInterval.parse("8-12",java.math.BigDecimal.ONE,java.math.BigDecimal("1000"))?.low?.toPlainString())
        assertNull(NumericInterval.parse("6-11",java.math.BigDecimal.ONE,java.math.BigDecimal.TEN))
    }
    @Test fun textPrescriptionAndRepsOnlySurviveHistoricalImport() {
        val rows=MutableList(8){MutableList(8){""}}
        rows[0][0]="Woche 1";rows[1][0]="Tag 1"
        listOf("Übung","Schema","Ist Gewicht","Ziel Gewicht","Wdh.","Ist RPE","Ziel RPE","Erklärungen").forEachIndexed { i,v->rows[2][i]=v }
        rows[3][0]="A1) Push-ups";rows[3][1]="50 Reps mit BW"
        rows[4][0]="B1) Row";rows[4][1]="2x10-15";rows[4][4]="11,5"
        rows[5][4]="10";rows[5][5]="8"
        val g=Grid(rows)
        val d=GridDiscovery.discover(g).days.single()
        val p=PlanParser.day(g,d,d.weeks.single())
        assertEquals(2,p.exercises.size)
        assertEquals("50 Reps mit BW",p.exercises[0].prescriptionText)
        assertTrue(p.exercises[0].sets.isEmpty())
        assertEquals(2,p.exercises[1].sets.size)
        assertEquals("11.5",p.exercises[1].sets[0].measurement?.reps?.toPlainString())
        assertTrue(p.exercises[1].sets[0].rawActual.isNotBlank())
        assertEquals("10-15",p.exercises[1].sets[0].reps)
        assertNull(p.exercises[1].sets[0].actual)
    }
    @Test fun sessionRpeAndOrderPrefix() {
        val rows=MutableList(4){MutableList(9){""}}
        rows[0][1]="Order";rows[0][2]="Monday";rows[0][3]="Woche 1";rows[0][8]="Session RPE: 7,5"
        rows[1][1]="Nr";rows[1][2]="Übung"
        listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v -> rows[1][3+i]=v }
        rows[2][2]="Row";rows[2][3]="2";rows[2][4]="8"
        val w=GridDiscovery.discover(Grid(rows)).days.single().weeks.single()
        assertEquals("7,5",w.sessionRpeText)
        assertEquals(ExerciseNames.historyKey("A1) Kniebeuge"),ExerciseNames.historyKey("B1) Squat"))
        assertEquals(ExerciseNames.historyKey("A1) Kniebeuge WK Stil"),ExerciseNames.historyKey("Kniebeuge"))
        assertEquals(ExerciseNames.historyKey("A1) Kniebeuge WK-Stil"),ExerciseNames.historyKey("Kniebeuge \nWK Stil"))
        assertNotEquals(ExerciseNames.historyKey("Low Row (Neu)"),ExerciseNames.historyKey("Low Row"))
    }
    @Test fun timedLoadDoesNotBecomeRepetitionsOrPerformedDuration() {
        val a=ImportMeasurements.grouped("160 160 164 168","30 Sek",4)!!
        assertEquals(listOf("160","160","164","168"),a.map { it?.kg?.toPlainString() })
        assertTrue(a.all { it?.durationLoad==true && it?.reps==null && it?.actual==null })
        val b=ImportMeasurements.grouped("158@8,5 138@8 120@7,5 120@7,5","45 Sek",4)!!
        assertEquals("158",b[0]?.kg?.toPlainString());assertEquals("8.5",b[0]?.rpe?.toPlainString())
        assertNull(b[0]?.reps);assertNull(b[0]?.actual)
        assertNull(ImportMeasurements.grouped("180","30 Sek",4))
        val gap=ImportMeasurements.grouped("160;;168","30 Sek",3)!!
        assertEquals("160",gap[0]?.kg?.toPlainString());assertNull(gap[1]);assertEquals("168",gap[2]?.kg?.toPlainString())
        assertEquals("45",ImportMeasurements.durationSeconds("45 Sek")?.toPlainString())
    }
    @Test fun mixedDelimitersAndTerminalAnnotation() {
        val a=ImportMeasurements.grouped("12x50@8 10@8; 9@9","8-12",3)!!
        assertEquals(listOf(12,10,9),a.map { it?.actual?.reps })
        val b=ImportMeasurements.grouped("7x80@7 (other setup) 10x60@7 - usual setup","8-12",2)!!
        assertEquals(7,b[0]?.actual?.reps);assertEquals(10,b[1]?.actual?.reps)
        assertFalse(b[0]!!.recordEligible);assertFalse(b[1]!!.recordEligible)
        assertEquals("- usual setup",b[1]?.annotation)
        assertTrue(ImportMeasurements.legacy("","Done","")!!.completionMarker)
    }
    @Test fun uncertaintyAndSidesDoNotInventValues() {
        val a=ImportMeasurements.individual("180@7?",5)!!
        assertEquals("180",a.kg?.toPlainString());assertNull(a.rpe);assertTrue(a.recognizedNotation)
        assertNull(ImportMeasurements.individual("180?@7",5)?.kg)
        val sides=ImportMeasurements.individual("130@8/9",5)!!
        assertEquals("8",sides.rpeSides?.first?.toPlainString())
        assertEquals("9",sides.rpeSides?.last?.toPlainString())
        assertEquals("8.5",sides.rpe?.toPlainString());assertNull(sides.rpeRange)
        assertEquals(7,ImportMeasurements.grouped("7~x50@8","8",1)?.single()?.actual?.reps)
        assertNull(ImportMeasurements.individual("@8",5)?.kg)
        assertNull(ImportMeasurements.grouped("12@8 10@9","8-12",2)?.first()?.kg)
        assertNull(ImportMeasurements.legacy("12","","8")?.kg)
        assertFalse(ImportMeasurements.individual("0x180@10",5)!!.recordEligible)
    }
    @Test fun conservativeNotationRepairsAndPartialData() {
        val sets=ImportMeasurements.grouped("10,5x100@10 8,5,5@10","8-12",2)!!
        assertEquals("8.5",sets[1]?.reps?.toPlainString())
        assertEquals("8,5,5@10",sets[1]?.raw)
        assertNull(sets[1]?.actual)
        assertEquals("100",sets[1]?.kg?.toPlainString())
        val a=ImportMeasurements.individual("140,@4,5",5)!!
        assertEquals("140",a.kg?.toPlainString());assertEquals("140,@4,5",a.raw)
        val r=ImportMeasurements.grouped("@8 @9","8-12",2)!!
        assertEquals("8",r[0]?.rpe?.toPlainString());assertNull(r[0]?.kg);assertNull(r[0]?.reps)
        val b=ImportMeasurements.grouped("11@140@9 7x140@9","8-12",2)!!
        assertNull(b[0]?.actual);assertEquals("11x140@9",ImportMeasurements.correctionHint(b[0]!!.raw))
        assertEquals(7,b[1]?.actual?.reps)
        assertNull(ImportMeasurements.correctionHint("11@140@99"))
        assertNull(ImportMeasurements.individual("140,5,5@8",5)?.actual)
        assertNull(ImportMeasurements.grouped("13,5 11,5 11","8-12",3))
    }

    @Test fun omittedRpeIsExplicitMeasurementNotScalarCoachLoad() {
        val a=Actual(20,java.math.BigDecimal("8"),null)
        assertEquals(a,ImportMeasurements.individual("20x8",20)?.editableActual)
        assertEquals(a,ImportMeasurements.individual("20x8@?",20)?.editableActual)
        assertEquals(a,ImportMeasurements.grouped("20x8; 20x8","20",2)?.first()?.editableActual)
        assertEquals(listOf(a,a),ImportMeasurements.grouped("20x8 20x8","20",2)?.map { it?.editableActual })
        assertEquals(a,ImportMeasurements.fixedWeightResults("20x8","8",1,false,20,true)?.single()?.editableActual)
        assertNull(ImportMeasurements.grouped("8","20",2))
        assertNull(ImportMeasurements.fixedWeightResults("8","50",1,false,20,false))
        assertNull(ImportMeasurements.fixedWeightResults("8","50",2,false,20,true))
        val r=ImportMeasurements.fixedWeightResults("8 –","50",2,false,20,false)!!
        assertEquals(Actual(20,java.math.BigDecimal("50"),java.math.BigDecimal("8")),r.first()?.editableActual)
        assertNull(r.last())
    }
}
