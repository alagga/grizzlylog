package com.grizzlylog.core

import kotlin.test.*

class WorkoutTimingTest {
    @Test fun lifecycle() {
        val blank=WorkoutTiming()
        assertNull(blank.elapsed(2000))
        val active=blank.start(1000)
        assertTrue(active.running)
        assertEquals(5000L,active.elapsed(6000))
        assertEquals(active,active.start(6000))
        val done=active.finish(8000)
        assertFalse(done.running)
        assertEquals(7000L,done.elapsed(10000))
        assertEquals(done,done.finish(10000))
        assertEquals(done,done.start(10000))
        assertEquals(0L,active.elapsed(500))
        assertEquals(0L,active.finish(500).elapsed(10000))
        assertEquals(blank,blank.finish(10000))
    }
    @Test fun defaultWeek() {
        assertEquals(10,currentWorkoutWeek(listOf(WeekProgress(3,true,true),WeekProgress(10,true,false),WeekProgress(17,true,false))))
        assertEquals(3,currentWorkoutWeek(listOf(WeekProgress(3,true,true),WeekProgress(10,false,false))))
        assertNull(currentWorkoutWeek(listOf(WeekProgress(3,false,false))))
    }
    @Test fun explicitPauseAndFinish() {
        val a=WorkoutTiming().start(1000)
        val p=a.pause(5000)
        assertTrue(p.running)
        assertTrue(p.paused)
        assertEquals(4000L,p.elapsed(15000))
        assertEquals(p,p.pause(18000))
        val r=p.resume(15000)
        assertFalse(r.paused)
        assertEquals(7000L,r.elapsed(18000))
        assertEquals(4000L,p.finish(15000).elapsed(18000))
        assertEquals(7000L,r.finish(18000).elapsed(21000))
    }
}
