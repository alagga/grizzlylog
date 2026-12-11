package com.grizzlylog.core
import java.math.BigDecimal
import kotlin.test.*
class RepNotationTest {
    @Test fun halfAndRoughRoundtrip() {
        val a=TrainingInputs.actual("8,5~","BW","9")!!
        assertEquals(Actual(8,BigDecimal.ZERO,BigDecimal("9"),true,true),a)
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
