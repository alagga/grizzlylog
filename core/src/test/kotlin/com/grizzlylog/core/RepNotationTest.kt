package com.grizzlylog.core
import java.math.BigDecimal
import kotlin.test.*
class RepNotationTest {
    @Test fun exclusiveInputTransitions() {
        val clean=RepNotation(20)
        val half=RepNotation(20,half=true)
        val rough=RepNotation(20,rough=true)
        assertEquals(half,clean.swipe(true))
        assertEquals(rough,clean.swipe(false))
        assertEquals(clean,half.swipe(true))
        assertEquals(clean,rough.swipe(false))
        assertEquals(rough,half.swipe(false))
        assertEquals(half,rough.swipe(true))
        val legacy=RepNotation(20,true,true)
        assertEquals(half,legacy.swipe(true))
        assertEquals(rough,legacy.swipe(false))
        assertEquals(RepNotation(1000,rough=true),RepNotation(1000,rough=true).swipe(true))
        for (n in listOf(clean,half,rough)) {
            assertNotNull(TrainingInputs.actual(n.text,"100","8"))
            for (direction in listOf(false,true)) {
                val next=n.swipe(direction)
                assertFalse(next.half && next.rough)
            }
        }
    }
    @Test fun halfAndRoughRoundtrip() {
        val a=Actual(8,BigDecimal.ZERO,BigDecimal("9"),true,true)
        assertNull(TrainingInputs.actual("8,5~","BW","9"))
        assertEquals("8,5~",RepNotation.parse("8,5~")!!.text)
        assertFalse(a.recordEligible)
        val raw=EntryCodec.encode(a,Prescription(8,null,null),Layout.INDIVIDUAL)
        assertEquals("8,5~x0@9",raw)
        assertEquals(a,EntryCodec.decode(raw,8,Layout.INDIVIDUAL))
        assertEquals(a,ImportMeasurements.individual(raw,8)!!.editableActual)
        assertEquals("8,5",RepNotation.parse("8")!!.swipe(true).text)
        assertEquals("8~",RepNotation.parse("8")!!.swipe(false).text)
        assertEquals("Kreuzheben",ExerciseNames.feedbackName("Kreuzheben\nWK Stil"))
        assertTrue(ExerciseNames.bodyweightExercise("Klimmzüge"))
    }
}
