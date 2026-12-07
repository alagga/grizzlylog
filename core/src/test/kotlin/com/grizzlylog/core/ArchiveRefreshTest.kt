package com.grizzlylog.core
import kotlin.test.*

class ArchiveRefreshTest {
    @Test fun missingOldAndFutureSnapshotsAreDue() {
        val now=200_000_000L
        assertTrue(ArchiveRefresh.due(0,now))
        assertTrue(ArchiveRefresh.due(now-ArchiveRefresh.INTERVAL_MS,now))
        assertFalse(ArchiveRefresh.due(now-ArchiveRefresh.INTERVAL_MS+1,now))
        assertTrue(ArchiveRefresh.due(now+1,now))
    }
}
