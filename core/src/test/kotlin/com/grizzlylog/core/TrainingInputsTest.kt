package com.grizzlylog.core

import kotlin.test.*
import java.math.BigDecimal

class TrainingInputsTest {
    @Test fun defaultsAndStep() {
        val target=Prescription(5,null,BigDecimal("8"))
        assertEquals(BigDecimal("8"),TrainingInputs.defaultRpe(null,target))
        assertNull(TrainingInputs.defaultRpe(Actual(5,BigDecimal("100"),null),target))
        assertEquals("8,5",TrainingInputs.stepRpe("8",1,target.rpe))
        assertEquals("10",TrainingInputs.stepRpe("10",1,target.rpe))
        assertEquals("0,5",TrainingInputs.stepRpe("1",-1,target.rpe))
        assertEquals("0",TrainingInputs.stepRpe("0",-1,target.rpe))
        assertEquals(0,TrainingInputs.actual("0","100","0")?.reps)
        assertEquals("0",TrainingInputs.rpeChoices.first())
        assertEquals("10",TrainingInputs.rpeChoices.last())
        assertEquals("50",TrainingInputs.repsChoices("").last())
        assertEquals("75",TrainingInputs.repsChoices("75").last())
        assertNull(TrainingInputs.actual("5","100","10,5"))
        assertEquals(BigDecimal("7.5"),TrainingInputs.actual("5","100","7,5")?.rpe)
        assertNull(TrainingInputs.actual("5","1e999","8"))
    }
    @Test fun copiedNotesNotDuplicatedOrCrossed() {
        assertEquals(listOf("Grip") to listOf("Pause"),TrainingInputs.notes(listOf("Grip"),listOf("Grip ","Pause"),true))
        assertEquals(listOf("Grip") to emptyList<String>(),TrainingInputs.notes(listOf("Grip"),listOf("Pause"),false))
    }
}
