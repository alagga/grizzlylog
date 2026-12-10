package com.grizzlylog.core
import kotlin.test.*
class RestTimerPolicyTest {
    @Test fun consentIsRequiredBeforeTimer() {
        assertEquals(RestTimerDisplay.ASK,RestTimerPolicy.display(false,true,true,false,false))
        assertEquals(RestTimerDisplay.ASK,RestTimerPolicy.display(false,false,true,false,false))
        assertEquals(RestTimerDisplay.TIMER,RestTimerPolicy.display(true,true,true,false,false))
        assertEquals(RestTimerDisplay.HIDDEN,RestTimerPolicy.display(true,false,true,false,false))
        assertEquals(RestTimerDisplay.HIDDEN,RestTimerPolicy.display(true,true,true,false,true))
        assertEquals(RestTimerDisplay.HIDDEN,RestTimerPolicy.display(false,true,false,false,false))
        assertEquals(RestTimerDisplay.HIDDEN,RestTimerPolicy.display(true,true,false,true,false))
    }
}
