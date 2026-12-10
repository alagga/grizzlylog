package com.grizzlylog.core

import kotlin.test.*

class TourPolicyTest {
    @Test fun onlySafeUnseenFirstVisitStarts() {
        assertTrue(TourPolicy.shouldAutoStart(false,true,false,false))
        assertFalse(TourPolicy.shouldAutoStart(true,true,false,false))
        assertFalse(TourPolicy.shouldAutoStart(false,false,false,false))
        assertFalse(TourPolicy.shouldAutoStart(false,true,true,false))
        assertFalse(TourPolicy.shouldAutoStart(false,true,false,true))
    }
    @Test fun versionsAndDestinationsAreIndependent() {
        assertNotEquals(TourPolicy.key("review",1),TourPolicy.key("review",2))
        assertNotEquals(TourPolicy.key("review",1),TourPolicy.key("training",1))
        assertFailsWith<IllegalArgumentException>{TourPolicy.key("review",0)}
    }
    @Test fun finalStepEndsRatherThanLoops() {
        assertEquals(1,TourPolicy.next(0,5))
        assertEquals(-1,TourPolicy.next(4,5))
        assertFailsWith<IllegalArgumentException>{TourPolicy.next(-1,5)}
    }
}
