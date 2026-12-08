package com.grizzlylog.core

import kotlin.test.*

class ExerciseComparisonTest {
    @Test fun explicitTempoAlwaysVisibleAndDistinct() {
        for(name in listOf("Beinpresse 3-0-3","Bankdrücken 3-0-0","Bankdrücken Tempo TnG 3-0-0","Safety Bar 3-0-0","Spoto Press 0-2-0")) {
            assertEquals(name,ExerciseNames.presentation(name).title)
        }
        assertEquals("Bankdrücken 3-0-0",ExerciseNames.presentation("Bankdrücken 3-0-0","3-0-0").title)
        assertNotEquals(ExerciseNames.historyKey("Beinpresse"),ExerciseNames.historyKey("Beinpresse 3-0-3"))
        assertNotEquals(ExerciseNames.historyKey("Bankdrücken WK-Stil"),ExerciseNames.historyKey("Bankdrücken 3-0-0"))
        assertNotEquals(ExerciseNames.historyKey("Beinpresse 3-0-0"),ExerciseNames.historyKey("Beinpresse 3-0-3"))
        assertNotEquals(ExerciseNames.historyKey("Spoto Press"),ExerciseNames.historyKey("Spoto Press 0-2-0"))
    }
    @Test fun standardCompetitionAliasesOnly() {
        for(name in listOf("Bankdrücken","Kniebeuge","Kreuzheben")) {
            assertEquals(ExerciseNames.historyKey(name),ExerciseNames.historyKey("A1) $name im Wettkampfstil"))
            assertEquals(ExerciseNames.historyKey(name),ExerciseNames.historyKey("$name WK Stil"))
            assertEquals(name,ExerciseNames.presentation("$name im Wettkampfstil").title)
            assertFalse(ExerciseNames.sameExercise(name,"$name WK-Stil"))
        }
        assertNotEquals(ExerciseNames.historyKey("Low Bar Kniebeuge"),ExerciseNames.historyKey("High Bar Kniebeuge"))
        assertNotEquals(ExerciseNames.historyKey("Low Bar Kniebeuge"),ExerciseNames.historyKey("Kniebeuge WK-Stil"))
        assertNotEquals(ExerciseNames.historyKey("Sumo Kreuzheben"),ExerciseNames.historyKey("Kreuzheben WK-Stil"))
        assertNotEquals(ExerciseNames.historyKey("Bankdrücken eng"),ExerciseNames.historyKey("Bankdrücken"))
    }
    @Test fun onlyMatchingSpotoExplanationIsRedundant() {
        val base="Spoto Press 0-2-0"
        val explanation="2 Sek knapp über der Brust pausiert"
        for(raw in listOf("$base $explanation","$base, $explanation","$base 2 Sek. knapp über der Brust pausiert")) {
            assertEquals(base,ExerciseNames.presentation(raw).title)
            assertEquals(ExerciseNames.historyKey(base),ExerciseNames.historyKey(raw))
            assertNotEquals(ExerciseNames.key(base),ExerciseNames.key(raw))
        }
        assertNotEquals(ExerciseNames.historyKey(base),ExerciseNames.historyKey("$base 3 Sek knapp über der Brust pausiert"))
        assertNotEquals(ExerciseNames.historyKey(base),ExerciseNames.historyKey("Spoto Press $explanation"))
        assertNotEquals(ExerciseNames.historyKey(base),ExerciseNames.historyKey("Spoto Press 0-3-0 3 Sek knapp über der Brust pausiert"))
        assertNotEquals(ExerciseNames.historyKey("Kreuzheben"),ExerciseNames.historyKey("Kreuzheben pausiert am Knie"))
        assertNotEquals(ExerciseNames.historyKey("Row"),ExerciseNames.historyKey("Row einarmig"))
        assertNotEquals(ExerciseNames.historyKey("Low Row"),ExerciseNames.historyKey("Low Row (Neu)"))
    }
}
