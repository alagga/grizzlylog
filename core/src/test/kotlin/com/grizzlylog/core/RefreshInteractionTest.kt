package com.grizzlylog.core
import kotlin.test.*
class RefreshInteractionTest {
    @Test fun onlyCachedSamePlanAutoReadIsInterruptible() {
        assertTrue(RefreshInteraction.interruptible(true,true,false,true,false,true))
        assertFalse(RefreshInteraction.interruptible(true,true,true,true,false,true))
        assertFalse(RefreshInteraction.interruptible(true,true,false,false,false,true))
        assertFalse(RefreshInteraction.interruptible(true,true,false,true,true,true))
        assertFalse(RefreshInteraction.interruptible(true,true,false,true,false,false))
        assertFalse(RefreshInteraction.interruptible(true,false,false,true,false,true))
        assertFalse(RefreshInteraction.blocksActions(true,true))
        assertTrue(RefreshInteraction.blocksActions(true,false))
    }
    @Test fun verifiedPatchKeepsEverythingElse() {
        val grid=Grid(listOf(listOf("Name","Actual","Notes"),listOf("Squat","","Coach"),listOf("Row","","")),
            hiddenRows=setOf(2),merges=listOf(MergeRegion(1,2,2,3)))
        val updated=VerifiedWritePatch.apply(grid,listOf(VerifiedCellChange(1,1,"","✓"),VerifiedCellChange(1,2,"Coach","Neu")))!!
        assertEquals(listOf("Squat","✓","Neu"),updated.rows[1])
        assertEquals(grid.rows[0],updated.rows[0]);assertEquals(grid.rows[2],updated.rows[2]);assertEquals(grid.merges,updated.merges)
        assertEquals(grid.hiddenRows,updated.hiddenRows)
        assertNull(VerifiedWritePatch.apply(grid,listOf(VerifiedCellChange(1,2,"Other","Neu"))))
        assertNull(VerifiedWritePatch.apply(grid,listOf(VerifiedCellChange(2,1,"","✓"))))
        assertNull(VerifiedWritePatch.apply(grid.copy(dateCells=setOf(1 to 1)),listOf(VerifiedCellChange(1,1,"","✓"))))
    }
}
