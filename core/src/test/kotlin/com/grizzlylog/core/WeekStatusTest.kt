package com.grizzlylog.core
import kotlin.test.*

class WeekStatusTest {
    private val open=DayEvidence(Publication.AVAILABLE)
    private val done=open.copy(confirmed=true)
    private val imported=open.copy(importedProgress=true,importedFull=true)
    @Test fun noFalseCompletion() {
        assertEquals(WeekStatus.UNKNOWN,WeekStatusPolicy.status(listOf(imported,imported),false))
        assertEquals(WeekStatus.UNKNOWN,WeekStatusPolicy.status(listOf(imported,open),true))
        assertEquals(WeekStatus.COMPLETE,WeekStatusPolicy.status(listOf(done,DayEvidence(Publication.HIDDEN)),false))
        assertEquals(WeekStatus.IN_PROGRESS,WeekStatusPolicy.status(listOf(done,DayEvidence(Publication.NOT_RELEASED)),false))
        assertEquals(WeekStatus.IN_PROGRESS,WeekStatusPolicy.status(listOf(done,open),false))
    }
    @Test fun pendingAndStarted() {
        assertEquals(WeekStatus.UPCOMING,WeekStatusPolicy.status(listOf(open),false))
        assertEquals(WeekStatus.UNKNOWN,WeekStatusPolicy.status(listOf(open),true))
        assertEquals(WeekStatus.IN_PROGRESS,WeekStatusPolicy.status(listOf(imported,open),false))
        assertEquals(WeekStatus.IN_PROGRESS,WeekStatusPolicy.status(listOf(open.copy(localProgress=true)),true))
        assertEquals(WeekStatus.UPCOMING,WeekStatusPolicy.status(listOf(DayEvidence(Publication.NOT_RELEASED)),false))
    }
}
