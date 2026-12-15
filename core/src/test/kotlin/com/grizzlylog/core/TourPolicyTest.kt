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
    @Test fun appTourOnlyRequiresAddingPlanAndVisitingFiveTabs() {
        assertTrue(AppIntroPolicy.shouldAutoStart(false,true,false,false))
        assertFalse(AppIntroPolicy.shouldAutoStart(false,false,false,false))
        assertFalse(AppIntroPolicy.shouldAutoStart(false,true,true,false))
        assertFalse(AppIntroPolicy.shouldAutoStart(false,true,false,true))
        assertFalse(AppIntroPolicy.shouldAutoStart(true,true,false,false))
        assertEquals(AppIntroStep.PLAN,AppIntroPolicy.advance(AppIntroStep.PLAN,false))
        assertEquals(listOf(0,1,2,3,4),AppIntroStep.entries.map { it.tab })
        for(step in AppIntroStep.entries) {
            assertEquals(AppIntroStep.entries.getOrNull(step.ordinal+1),AppIntroPolicy.advance(step,true))
            assertEquals(AppIntroStep.entries[(step.ordinal-1).coerceAtLeast(0)],AppIntroPolicy.previous(step))
        }
    }
    @Test fun resetMakesAnAlreadyAcknowledgedNoticeEligibleAgain() {
        assertTrue(NoticePolicy.shouldAutoShow(true,false,false,0L,-1L))
        assertFalse(NoticePolicy.shouldAutoShow(true,false,false,0L,0L))
        assertFalse(NoticePolicy.shouldAutoShow(true,false,true,0L,-1L))
        assertTrue(NoticePolicy.shouldAutoShow(true,false,false,1L,0L))
        assertFalse(NoticePolicy.shouldAutoShow(false,false,false,1L,0L))
        assertFalse(NoticePolicy.shouldAutoShow(true,true,false,1L,0L))
        assertFalse(NoticePolicy.shouldAutoShow(true,false,false,1L,1L))
        assertTrue(NoticePolicy.shouldAutoShow(true,false,false,2L,1L))
    }
    @Test fun finalStepEndsRatherThanLoops() {
        assertEquals(1,TourPolicy.next(0,5))
        assertEquals(-1,TourPolicy.next(4,5))
        assertFailsWith<IllegalArgumentException>{TourPolicy.next(-1,5)}
    }
}
