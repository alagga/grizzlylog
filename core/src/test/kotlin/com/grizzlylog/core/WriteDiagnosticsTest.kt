package com.grizzlylog.core

import kotlin.test.*

class WriteDiagnosticsTest {
    private val id=CellIdentity("synthetic",1,2,3,"fingerprint")
    private val safe=CellSnapshot(id,null,"blank",AthleteField.ACTUAL,false,false,false,false,true)
    @Test fun rejectedDestinationReasonsNeverContainValuesOrIdentity() {
        val unsafe=safe.copy(rawValue="private",hidden=true,formula=true,protected=true,richText=true,uniqueMapping=false)
        assertEquals(WriteDecision.UNSAFE,preflight(safe,unsafe))
        assertEquals(listOf("mapping","hidden","formula","protected","rich_text"),WriteDiagnostics.snapshotReasons(unsafe))
        assertEquals(listOf("type_changed","value_changed"),WriteDiagnostics.changedReasons(safe,safe.copy(rawType="string",rawValue="private")))
        assertTrue(WriteDiagnostics.snapshotReasons(safe).isEmpty())
    }
    @Test fun guardReasonsPreserveExactPredicate() {
        val cached=Grid(listOf(listOf("a","b"),listOf("c","d")))
        val windows=listOf(GridReadWindow(0,2,0,2))
        assertNull(WriteGuard.mismatchReason(cached,cached,windows))
        assertTrue(WriteGuard.matches(cached,cached,windows))
        val modified=cached.copy(rows=listOf(listOf("a","different"),listOf("c","d")))
        assertEquals("value_changed",WriteGuard.mismatchReason(cached,modified,windows))
        assertFalse(WriteGuard.matches(cached,modified,windows))
        assertEquals("row_visibility",WriteGuard.mismatchReason(cached,cached.copy(hiddenRows=setOf(1)),windows))
        assertEquals("column_visibility",WriteGuard.mismatchReason(cached,cached.copy(hiddenColumns=setOf(1)),windows))
        assertEquals("date_changed",WriteGuard.mismatchReason(cached,cached.copy(dateCells=setOf(0 to 1)),windows))
        assertEquals("empty_windows",WriteGuard.mismatchReason(cached,cached,emptyList()))
    }
}
