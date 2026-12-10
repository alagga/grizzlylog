package com.grizzlylog.core
import kotlin.test.Test
import kotlin.test.assertEquals

class PickerStartTest {
    @Test fun targetPrecedesCurrent() {
        val choices=TrainingInputs.rpeChoices
        assertEquals(choices.indexOf("8"),TrainingInputs.pickerStartIndex(choices,"8","9"))
        assertEquals(choices.indexOf("7,5"),TrainingInputs.pickerStartIndex(choices,"7–8","9"))
        assertEquals(choices.indexOf("8,5"),TrainingInputs.pickerStartIndex(choices,"","8,5"))
        assertEquals(choices.indexOf("9"),TrainingInputs.pickerStartIndex(choices,"AMRAP","9"))
        assertEquals(0,TrainingInputs.pickerStartIndex(choices,"",""))
        assertEquals(0,TrainingInputs.pickerStartIndex(emptyList(),"8","9"))
        val reps=TrainingInputs.repsChoices("5")
        assertEquals(5,TrainingInputs.pickerStartIndex(reps,"4-6","10"))
        assertEquals(10,TrainingInputs.pickerStartIndex(reps,"10","5"))
    }
}
