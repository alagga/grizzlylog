package com.grizzlylog.core

import kotlin.test.*

class RepRowTest {
    @Test fun slideOneSlotAtATime() {
        val half=RepRow.WHOLE.step(true,20)
        assertEquals("20,5",half.notation(20).text)
        assertEquals(half,half.step(true,20))
        val whole=half.step(false,20)
        assertEquals("20",whole.notation(20).text)
        val rough=whole.step(false,20)
        assertEquals("20~",rough.notation(20).text)
        assertEquals(rough,rough.step(false,20))
        assertEquals(whole,rough.step(true,20))
        assertEquals(whole,whole.step(true,1000))
        for(mode in RepRow.values()) assertEquals(mode,RepRow.initial(mode.notation(20)))
    }

    @Test fun rpeKeepsHalfValuesAndBounds() {
        val values=TrainingInputs.rpeChoices
        assertEquals("0",values.first())
        assertEquals("10",values.last())
        assertEquals("7,5",values[TrainingInputs.pickerStartIndex(values,"6","6","7,5")])
    }
}
