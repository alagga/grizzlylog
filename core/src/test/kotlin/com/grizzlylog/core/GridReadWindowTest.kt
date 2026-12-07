package com.grizzlylog.core

import kotlin.test.*

class GridReadWindowTest {
    @Test fun largeGridExactCoverage() {
        val rows=1336
        val columns=100
        val windows=GridReadWindow.partition(rows,columns)
        val seen=HashSet<Pair<Int,Int>>()
        for(w in windows) {
            assertTrue((w.lastRow-w.firstRow)*(w.lastColumn-w.firstColumn)<=GridReadWindow.MAX_CELLS)
            for(r in w.firstRow until w.lastRow) for(c in w.firstColumn until w.lastColumn)
                assertTrue(seen.add(r to c))
        }
        assertEquals(rows*columns,seen.size)
        assertEquals("A1:CV60",windows.first().a1())
        assertEquals(rows,windows.last().lastRow)
        assertEquals(columns,windows.last().lastColumn)
    }
    @Test fun wideGridAndMergedExtent() {
        assertEquals(350,GridReadWindow.extent(1336,342,listOf(MergeRegion(340,350,2,3),MergeRegion(800,900,2,3))))
        assertEquals(0,GridReadWindow.extent(1336,0,emptyList()))
        assertEquals(emptyList(),GridReadWindow.partition(0,80))
        assertEquals(listOf("A1:Z1","AA1:AZ1","BA1:BB1"),GridReadWindow.partition(1,54,26).map { it.a1() })
    }
    @Test fun terminalOutcomeAndRetry() {
        assertEquals(ArchiveRefresh.Outcome.ABORTED,ArchiveRefresh.outcome(true,false,8,11,0))
        assertEquals(ArchiveRefresh.Outcome.INCOMPLETE,ArchiveRefresh.outcome(true,true,8,11,3))
        assertEquals(ArchiveRefresh.Outcome.INCOMPLETE,ArchiveRefresh.outcome(true,true,11,11,1))
        assertEquals(ArchiveRefresh.Outcome.COMPLETE,ArchiveRefresh.outcome(true,true,11,11,0))
        assertEquals(ArchiveRefresh.Outcome.CACHED,ArchiveRefresh.outcome(false,false,11,11,0))
        assertFalse(ArchiveRefresh.forceAll(true,11,8,0))
        assertFalse(ArchiveRefresh.forceAll(true,11,11,1))
        assertTrue(ArchiveRefresh.forceAll(true,11,11,0))
        assertFalse(ArchiveRefresh.shouldFetch(false,false,1000,2000))
        assertTrue(ArchiveRefresh.shouldFetch(false,true,1000,2000))
        assertTrue(ArchiveRefresh.shouldFetch(false,false,null,2000))
    }
}
