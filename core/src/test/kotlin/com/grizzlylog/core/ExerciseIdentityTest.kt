package com.grizzlylog.core
import kotlin.test.*

class ExerciseIdentityTest {
    @Test fun aliasesAndVariants() {
        assertEquals(ExerciseRelation.SAME_VARIANT,ExerciseNames.relation("Lowbar Kniebeuge","Low Bar Squat"))
        assertEquals(ExerciseRelation.VARIANT_CHANGE,ExerciseNames.relation("Lowbar Kniebeugen","High Bar Kniebeuge"))
        assertEquals(ExerciseRelation.VARIANT_CHANGE,ExerciseNames.relation("High Bar Kniebeuge","High Bar Pause Squat"))
        assertEquals(ExerciseRelation.DIFFERENT_OR_UNKNOWN,ExerciseNames.relation("Latziehen","Rudern"))
        assertEquals(ExerciseRelation.DIFFERENT_OR_UNKNOWN,ExerciseNames.relation("Kniebeuge","Bankdrücken"))
    }
}
