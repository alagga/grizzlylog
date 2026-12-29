package com.grizzlylog.core
import kotlin.test.*

class PlanSelectionTest {
    @Test fun blockOrderingAndNewIds() {
        val tabs=listOf(BlockEntry(1,"Block 9"),BlockEntry(2,"Block 21 "),BlockEntry(3,"RPE Table Calculator"),BlockEntry(4,"Block 10"),BlockEntry(5,"Post Wettkampf"))
        assertEquals(listOf(2,4,1,5),PlanSelection.blocks(tabs).map { it.id })
        assertEquals(setOf(2),PlanSelection.newBlocks(setOf(1,4,5),tabs))
        assertTrue(PlanSelection.newBlocks(emptySet(),tabs).isEmpty())
    }
    @Test fun transitionWeekPreservesSheetIdentityAndBecomesCurrent() {
        val transition=BlockEntry(41,"Übergangswoche ")
        val tabs=listOf(BlockEntry(6,"Calculator"),transition,BlockEntry(1,"Block 8"),BlockEntry(2,"Block 7"),BlockEntry(3,"Post Wettkampf"))
        val blocks=PlanSelection.blocks(tabs)
        assertEquals(listOf(41,1,2,3),blocks.map { it.id })
        assertEquals("Übergangswoche ",blocks.first().title)
        assertNull(PlanSelection.number(transition.title))
        assertEquals(setOf(41),PlanSelection.newBlocks(setOf(1,2,3),tabs))
        assertEquals(blocks,PlanSelection.blocks(tabs.asReversed()))
        assertEquals(blocks,PlanSelection.blocks(blocks))
    }
    @Test fun newerBlockTakesPriorityAndUnrelatedTabsStayOut() {
        val tabs=listOf(BlockEntry(1,"Block 9"),BlockEntry(2," ÜBERGANGS-WOCHE "),BlockEntry(3,"Block 8"),
            BlockEntry(4,"Übergangswoche Notizen"),BlockEntry(5,"Calculator"))
        assertEquals(listOf(1,2,3),PlanSelection.blocks(tabs).map { it.id })
        assertEquals(listOf(1,2,3),PlanSelection.blocks(tabs.asReversed()).map { it.id })
        assertEquals(listOf(2),PlanSelection.blocks(tabs.filter { it.id in setOf(2,4,5) }).map { it.id })
        assertTrue(PlanSelection.isTransition("Uebergangswoche"))
        assertEquals(tabs.takeLast(2),PlanSelection.blocks(tabs.takeLast(2)))
    }
    @Test fun singleWeekAllowsSeparateDaysWithRepeatedHeadings() {
        val rows=List(4) { i->listOf(
            listOf("Order",if(i<2) "Tag "+i else "Freitag ","Woche 1","","","","","Session RPE: "),
            listOf("Nr","Übung","Sätze","Wdh ","Ist-Kg","Ziel-Kg","RPE","Notizen"),
            listOf("1","Demo "+i,"2","5","","","7","")
        ) }.flatten()
        val days=GridDiscovery.discover(Grid(rows)).days
        assertEquals(4,days.size)
        assertEquals(4,days.map { it.headerRow }.distinct().size)
        assertTrue(days.all { it.weeks.single().publication==Publication.AVAILABLE })
        assertEquals(2,PlanSelection.newestWeek(days.flatMap { it.weeks }))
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
