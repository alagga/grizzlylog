package com.grizzlylog.core
import kotlin.test.*

class ArchiveRefreshTest {
    @Test fun ageAloneNeverInvalidatesHistory() {
        val now=365L*86400000L
        assertFalse(ArchiveRefresh.shouldFetch(false,false,1,now))
        assertTrue(ArchiveRefresh.shouldFetch(false,false,0,now))
        assertTrue(ArchiveRefresh.shouldFetch(false,false,now+1,now))
        assertTrue(ArchiveRefresh.shouldFetch(false,false,null,now))
        assertTrue(ArchiveRefresh.shouldFetch(false,true,1,now))
        assertTrue(ArchiveRefresh.shouldFetch(true,false,1,now))
    }
    @Test fun warmStartAndExplicitRefresh() {
        val cached=List(10){ 1000L }
        fun count(force:Boolean)=cached.count { ArchiveRefresh.shouldFetch(force,false,it,200000000) }
        assertEquals(0,count(false))
        assertEquals(10,count(true))
    }
}
