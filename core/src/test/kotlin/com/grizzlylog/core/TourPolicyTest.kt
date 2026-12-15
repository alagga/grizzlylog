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
    @Test fun appTourRequiresSyntheticPlanArchiveAndTheCorrectTab() {
        assertTrue(AppIntroPolicy.shouldAutoStart(false,true,false,false))
        assertFalse(AppIntroPolicy.shouldAutoStart(false,false,false,false))
        assertFalse(AppIntroPolicy.shouldAutoStart(false,true,true,false))
        assertFalse(AppIntroPolicy.shouldAutoStart(false,true,false,true))
        assertFalse(AppIntroPolicy.shouldAutoStart(true,true,false,false))
        assertFalse(AppIntroPolicy.canAdvance(AppIntroStep.PLAN,0,false,false))
        assertTrue(AppIntroPolicy.canAdvance(AppIntroStep.PLAN,0,true,false))
        assertFalse(AppIntroPolicy.canAdvance(AppIntroStep.ARCHIVE,0,true,false))
        for(step in AppIntroStep.entries.drop(2)) {
            assertFalse(AppIntroPolicy.canAdvance(step,step.tab,true,false))
            assertFalse(AppIntroPolicy.canAdvance(step,(step.tab+1)%5,true,true))
            assertTrue(AppIntroPolicy.canAdvance(step,step.tab,true,true))
        }
        assertEquals(listOf(0,0,1,2,3,4,4),AppIntroStep.entries.map { it.tab })
    }
    @Test fun finalStepEndsRatherThanLoops() {
        assertEquals(1,TourPolicy.next(0,5))
        assertEquals(-1,TourPolicy.next(4,5))
        assertFailsWith<IllegalArgumentException>{TourPolicy.next(-1,5)}
    }
}
