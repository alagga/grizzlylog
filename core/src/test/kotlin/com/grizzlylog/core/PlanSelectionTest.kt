package com.grizzlylog.core
import kotlin.test.*

class PlanSelectionTest {
    @Test fun blockOrderingAndNewIds() {
        val tabs=listOf(BlockEntry(1,"Block 9"),BlockEntry(2,"Block 21 "),BlockEntry(3,"RPE Table Calculator"),BlockEntry(4,"Block 10"),BlockEntry(5,"Post Wettkampf"))
        assertEquals(listOf(2,4,1,5),PlanSelection.blocks(tabs).map { it.id })
        assertEquals(setOf(2),PlanSelection.newBlocks(setOf(1,4,5),tabs))
        assertTrue(PlanSelection.newBlocks(emptySet(),tabs).isEmpty())
    }
    @Test fun weekCompletionRequiresReleasedDays() {
        assertTrue(PlanSelection.completedWeek(listOf(Publication.AVAILABLE,Publication.HIDDEN),listOf(true)))
        assertFalse(PlanSelection.completedWeek(listOf(Publication.AVAILABLE,Publication.NOT_RELEASED),listOf(true)))
        assertFalse(PlanSelection.completedWeek(listOf(Publication.AVAILABLE,Publication.AVAILABLE),listOf(true,false)))
        assertFalse(PlanSelection.completedWeek(listOf(Publication.HIDDEN),emptyList()))
    }
    @Test fun newestReleasedWeek() {
        fun w(n:Int,c:Int,p:Publication)=WeekPreview("Woche "+n,n,c,0,p,emptyList(),null)
        assertEquals(10,PlanSelection.newestWeek(listOf(w(1,3,Publication.AVAILABLE),w(2,10,Publication.AVAILABLE),w(3,17,Publication.NOT_RELEASED))))
    }
}
