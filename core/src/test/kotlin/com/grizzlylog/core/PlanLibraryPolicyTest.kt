package com.grizzlylog.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class PlanLibraryPolicyTest {
    private data class Snapshot(val id:Int,val stamp:Long,val label:String)
    @Test fun restoreNeverReplacesExistingBlock() {
        val old=Snapshot(1,10,"existing")
        val incoming=Snapshot(1,20,"different")
        val missing=Snapshot(2,1,"new")
        assertEquals(listOf(old,missing),PlanLibraryPolicy.merge(listOf(old),listOf(incoming,missing),{it.id},{it.stamp},true))
    }
    @Test fun archivalPreservesOlderDistinctBlocksAndUpdatesNewerVersion() {
        val a=Snapshot(1,20,"latest")
        val b=Snapshot(2,10,"old block")
        val stale=Snapshot(1,1,"stale")
        val newer=Snapshot(2,30,"renamed")
        assertEquals(listOf(a,newer),PlanLibraryPolicy.merge(listOf(a,b),listOf(stale,newer),{it.id},{it.stamp},false))
        assertEquals(listOf(a,b),PlanLibraryPolicy.merge(listOf(a,b),emptyList(),{it.id},{it.stamp},false))
    }
    @Test fun removalOnlyAllowsKnownDetachedPlans() {
        assertTrue(PlanLibraryPolicy.canRemove("old","active","active",true))
        assertFalse(PlanLibraryPolicy.canRemove("active","active","active",true))
        assertFalse(PlanLibraryPolicy.canRemove("configured",null,"configured",true))
        assertFalse(PlanLibraryPolicy.canRemove("missing","active","active",false))
        assertFalse(PlanLibraryPolicy.canRemove("",null,null,true))
    }
    @Test fun connectedPlanAlwaysVisible() {
        assertTrue(PlanLibraryPolicy.visible("active","active",setOf("active","archive")))
        assertFalse(PlanLibraryPolicy.visible("archive","active",setOf("archive")))
        assertTrue(PlanLibraryPolicy.visible("archive","active",emptySet()))
    }
}
