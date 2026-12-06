package com.grizzlylog.core
import kotlin.test.*

class ExerciseIdentityTest {
    @Test fun distinctExercises() {
        assertTrue(ExerciseNames.sameExercise("Lowbar Kniebeuge","Low Bar Squat"))
        assertFalse(ExerciseNames.sameExercise("Lowbar Kniebeugen","High Bar Kniebeuge"))
        assertFalse(ExerciseNames.sameExercise("High Bar Kniebeuge","High Bar Pause Squat"))
        assertFalse(ExerciseNames.sameExercise("Latziehen","Rudern"))
        assertFalse(ExerciseNames.sameExercise("Kniebeuge","Bankdrücken"))
    }
    @Test fun preservesObservedHistory() {
        val first=HistoricalNames.resolve(null,"Low Bar","150@8")!!
        assertEquals(first,HistoricalNames.resolve(first,"High Bar","150@8"))
        assertEquals("High Bar",HistoricalNames.resolve(null,"High Bar","150@8")?.originalName)
        assertEquals("High Bar",HistoricalNames.resolve(first,"High Bar","155@8")?.originalName)
        assertNull(HistoricalNames.resolve(first,"High Bar",""))
    }
}
