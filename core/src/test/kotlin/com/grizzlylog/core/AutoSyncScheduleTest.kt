package com.grizzlylog.core
import kotlin.test.*
class AutoSyncScheduleTest {
    @Test fun coalescesButDoesNotPostponeIndefinitely() {
        assertEquals(15000L,AutoSyncSchedule.delay(1000L,1000L))
        assertEquals(10000L,AutoSyncSchedule.delay(1000L,51000L))
        assertEquals(0L,AutoSyncSchedule.delay(1000L,61000L))
        assertEquals(0L,AutoSyncSchedule.delay(1000L,1001L,true))
        assertEquals(30000L,AutoSyncSchedule.retryDelay(1))
        assertEquals(300000L,AutoSyncSchedule.retryDelay(8))
    }
}
