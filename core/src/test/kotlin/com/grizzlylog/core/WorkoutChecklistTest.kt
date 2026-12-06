package com.grizzlylog.core
import kotlin.test.*

class WorkoutChecklistTest {
    @Test fun sharedWeightAndUnweightedSets() {
        val s=PlanSet(1,16,"20","","","",null,false,"")
        val e=PlanExercise("Kettlebell Jumps",16,2,Layout.GROUPED,listOf(s,s.copy(index=2)),raw="8")
        assertTrue(WorkoutChecklist.eligible(e,s))
        assertEquals("8",WorkoutChecklist.suggestedSharedWeight(e,s))
        assertNull(WorkoutChecklist.suggestedSharedWeight(e.copy(raw="8@7"),s))
        assertFalse(WorkoutChecklist.eligible(e,s.copy(film=true)))
        assertFalse(WorkoutChecklist.eligible(e,s.copy(kg="100")))
        assertFalse(WorkoutChecklist.eligible(e,s.copy(rpe="8")))
        assertEquals("16:2",WorkoutChecklist.key(e,s.copy(index=2)))
    }
}
