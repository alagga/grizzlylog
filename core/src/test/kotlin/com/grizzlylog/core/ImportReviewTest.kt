package com.grizzlylog.core
import kotlin.test.*

class ImportReviewTest {
    @Test fun identicalConnectedAndArchivedCopiesHaveSamePriorityAndSection() {
        val active=listOf(BlockEntry(11,"Block 3"),BlockEntry(12,"Block 4"),BlockEntry(13,"Post Wettkampf"))
        val archived=listOf(BlockEntry(21,"Post Wettkampf"),BlockEntry(22,"Block 4"),BlockEntry(23,"Block 3"))
        val count=ImportFinding(ReviewKind.COUNT_MISMATCH,"Woche 2","Monday",3,2,exercise="Squat",expectedCount=3,actualCount=2)
        val prescription=count.copy(kind=ReviewKind.DATE_VALUE,prescriptionIssue=true)
        val missing=count.copy(kind=ReviewKind.MISSING_WEIGHT)
        val a=ImportReview.referenceBlock(active)
        val b=ImportReview.referenceBlock(archived)
        assertEquals(12,a);assertEquals(22,b)
        assertNull(ImportReview.referenceBlock(listOf(BlockEntry(1,"Post Wettkampf"))))
        for(f in listOf(count,prescription,missing)) {
            assertEquals(f.priority(a==12),f.priority(b==22))
            assertEquals(f.section(a==12),f.section(b==22))
            assertEquals(f.priority(a==11),f.priority(b==23))
        }
        assertEquals(ReviewPriority.PLAN,count.priority(b==22))
        assertEquals(ReviewPriority.WARNING,count.priority(b==23))
        assertFalse(ImportReview.isIgnored(count,true,true))
        assertTrue(ImportReview.isIgnored(count,false,true))
        assertFalse(ImportReview.isIgnored(count,false,false))
        assertNotEquals(count.acknowledgementKey("active",12),count.acknowledgementKey("archived",22))
    }
    @Test fun labelIsPresentationOnly() {
        val raw="Spoto Press 0-2-0 2 Sek knapp über der Brust pausiert"
        val label=ExerciseNames.presentation(raw)
        assertEquals("Spoto Press 0-2-0",label.title)
        assertEquals("2 Sek knapp über der Brust pausiert",label.detail)
        assertEquals(ExerciseLabel("Bankdrücken","WK-Stil"),ExerciseNames.presentation("A1) Bankdrücken WK Stil"))
        assertEquals(ExerciseLabel("Row mit engem Griff"),ExerciseNames.presentation("Row mit engem Griff","mit engem Griff"))
        assertEquals("Low Bar Kniebeuge",ExerciseNames.presentation("Low Bar Kniebeuge").title)
        assertEquals(ExerciseLabel("Kreuzheben pausiert am Knie"),ExerciseNames.presentation("Kreuzheben pausiert am Knie"))
        assertEquals(ExerciseLabel("Bankdrücken Tempo TnG 3-0-0"),ExerciseNames.presentation("Bankdrücken Tempo TnG 3-0-0"))
        assertEquals(ExerciseLabel("Katana Extensions einarmig"),ExerciseNames.presentation("Katana Extensions einarmig"))
        assertEquals(ExerciseLabel("Latziehen breit zur Brust"),ExerciseNames.presentation("Latziehen breit zur Brust"))
        assertEquals(ExerciseLabel("Drop Jumps (10 cm Höhe)"),ExerciseNames.presentation("Drop Jumps (10 cm Höhe)"))
        assertEquals(ExerciseNames.historyKey("Bankdrücken WK-Stil"),ExerciseNames.historyKey("Bankdrücken"))
        assertEquals(raw,PlanExercise(raw,2,1,Layout.GROUPED,emptyList()).name)
    }
    @Test fun separatesPatternsCountsAndSourceWithoutFlaggingValidFractionsOrRanges() {
        val rows=MutableList(8){MutableList(9){""}}
        rows[0][1]="Order";rows[0][2]="Monday";rows[0][3]="Woche 1"
        rows[1][1]="Nr";rows[1][2]="Übung"
        listOf("Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen").forEachIndexed { i,v -> rows[1][3+i]=v }
        rows[2][2]="Row";rows[2][3]="2";rows[2][4]="8-12";rows[2][5]="7,5x50@8-9 7@8"
        rows[3][2]="Press";rows[3][3]="2";rows[3][4]="8";rows[3][5]="unrecognized source"
        rows[4][2]="Squat";rows[4][3]="2";rows[4][4]="5";rows[4][5]="100@8"
        val g=Grid(rows,merges=listOf(MergeRegion(4,6,2,3),MergeRegion(4,6,3,4)))
        val d=GridDiscovery.discover(g);val day=d.days.single()
        val p=PlanParser.day(g,day,day.weeks.single())
        val findings=ImportReview.collect(g,d,listOf(p))
        assertTrue(findings.none { it.exercise=="Row" })
        val pattern=findings.single { it.kind==ReviewKind.UNKNOWN_PATTERN }
        assertEquals("F4",pattern.cell);assertEquals("Press",pattern.exercise);assertEquals("Woche 1",pattern.week)
        val count=findings.single { it.kind==ReviewKind.COUNT_MISMATCH }
        assertEquals(2,count.expectedCount);assertEquals(1,count.actualCount)
    }
    @Test fun historicalMissingWeightIsSourceNotPattern() {
        val rows=MutableList(6){MutableList(8){""}}
        rows[0][0]="Woche 3";rows[1][0]="Tag 1"
        listOf("Übung","Schema","Ist Gewicht","Ziel Gewicht","Wdh.","Ist RPE","Ziel RPE","Erklärungen").forEachIndexed { i,v->rows[2][i]=v }
        rows[3][0]="A1) Row";rows[3][1]="1x8";rows[3][4]="7,5";rows[3][5]="8"
        val g=Grid(rows);val d=GridDiscovery.discover(g);val day=d.days.single()
        val issue=ImportReview.collect(g,d,listOf(PlanParser.day(g,day,day.weeks.single()))).single()
        assertEquals(ReviewKind.MISSING_WEIGHT,issue.kind);assertEquals("C4",issue.cell)
        assertEquals("Row",issue.exercise);assertEquals(1,issue.set)
        assertEquals("",issue.cellValue);assertTrue(issue.raw.contains("7,5"))
    }
    @Test fun reviewSeverityAndAcknowledgement() {
        assertEquals(ReviewSeverity.ERROR,ReviewKind.UNKNOWN_PATTERN.severity)
        assertEquals(ReviewSeverity.WARNING,ReviewKind.COUNT_MISMATCH.severity)
        assertEquals(ReviewSeverity.WARNING,ReviewKind.MISSING_WEIGHT.severity)
        val f=ImportFinding(ReviewKind.MISSING_WEIGHT,"Woche 1","Tag 1",3,2,raw="12@8")
        assertNotEquals(f.acknowledgementKey("sheet",1),f.copy(raw="12@9").acknowledgementKey("sheet",1))
        assertNotEquals(f.acknowledgementKey("sheet",1),f.acknowledgementKey("sheet",2))
        assertNotEquals(f.acknowledgementKey("sheet",1),f.acknowledgementKey("other",1))
    }
    @Test fun importPriorityDoesNotConflateMovementAndIdentity() {
        fun finding(k:ReviewKind,name:String)=ImportFinding(k,"Woche 1","Tag 1",3,2,exercise=name)
        for(n in listOf("Kniebeuge 3-0-3","High Bar Squat","Low Bar Kniebeuge","Safety Bar","Spoto Press 0-2-0","Close Grip Bench Press","Larsen Press","Sumo Kreuzheben","Romanian Deadlift","RDLs","Close Grip","Feet Up Bench Medium Grip","Stiff Leg Deadlift")) {
            assertNotNull(ImportPolicy.family(n),n)
            assertEquals(ReviewPriority.MAIN_LIFTS,finding(ReviewKind.UNKNOWN_PATTERN,n).priority(false))
            assertEquals(ReviewPriority.WARNING,finding(ReviewKind.MISSING_WEIGHT,n).priority(true))
        }
        for(n in listOf("Latziehen breit zur Brust","Incline DB Side Raises","Beinpresse","Katana Extensions","Hack Squat","Belt Squat 3-0-3","Barbell Wallsit","SSB Good Mornings")) assertNull(ImportPolicy.family(n),n)
        assertEquals(ReviewPriority.OTHER,finding(ReviewKind.UNKNOWN_PATTERN,"Row").priority(false))
        assertEquals(ReviewPriority.PLAN,finding(ReviewKind.MISSING_ANCHOR,"Row").priority(false))
        assertEquals(ReviewPriority.PLAN,finding(ReviewKind.COUNT_MISMATCH,"Row").priority(true))
        assertEquals(ReviewPriority.WARNING,finding(ReviewKind.COUNT_MISMATCH,"Row").priority(false))
        assertEquals(ReviewPriority.PLAN,finding(ReviewKind.DATE_VALUE,"Row").copy(prescriptionIssue=true).priority(true))
        assertNotEquals(ExerciseNames.historyKey("Low Bar Kniebeuge"),ExerciseNames.historyKey("High Bar Kniebeuge"))
    }
    @Test fun warningSectionsAreIndependentOfSeverity() {
        fun f(kind:ReviewKind,name:String)=ImportFinding(kind,"Woche 1","Tag 1",3,2,exercise=name)
        assertEquals(ReviewSection.MAIN_WARNING,f(ReviewKind.MISSING_WEIGHT,"Bankdrücken 3-0-0").section(true))
        assertEquals(ReviewSection.MISSING_VALUES,f(ReviewKind.MISSING_WEIGHT,"Row").section(false))
        assertEquals(ReviewSection.UNCERTAIN_VALUES,f(ReviewKind.AMBIGUOUS_VALUE,"Row").section(false))
        assertEquals(ReviewSection.STRUCTURE_WARNING,f(ReviewKind.COUNT_MISMATCH,"Kniebeuge").section(false))
        assertEquals(ReviewSection.PLAN,f(ReviewKind.COUNT_MISMATCH,"Kniebeuge").section(true))
        assertEquals(ReviewSection.MAIN_LIFTS,f(ReviewKind.UNKNOWN_PATTERN,"Spoto Press").section(false))
        assertEquals(ReviewSection.OTHER,f(ReviewKind.UNKNOWN_PATTERN,"Row").section(false))
    }
}
