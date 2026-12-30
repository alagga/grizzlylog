package com.grizzlylog.core
import kotlin.test.*

class PlanSelectionTest {
    @Test fun structuralCatalogKeepsNamesAndExcludesEvenNumberedHelpers() {
        val standard=Grid(listOf(listOf("Order","Freitag","Woche 1"),
            listOf("Nr","Übung","Sätze","Wdh","Ist-Kg","Ziel-Kg","RPE","Notizen")))
        val legacy=Grid(listOf(listOf("Woche 1"),listOf("Montag"),
            listOf("Übung","Schema","Ist Gewicht","Ziel Gewicht","Wdh","Ist RPE","Ziel RPE","Erklärungen")))
        val helper=Grid(listOf(listOf("Order","Test","Woche 1"),listOf("Nr","Übung","Sätze","Wdh","RPE")))
        val tabs=listOf(BlockEntry(1,"Block 99") to helper,BlockEntry(2,"Coach's Plan ") to standard,
            BlockEntry(3,"Block 8") to standard,BlockEntry(4,"Übergangswoche ") to standard,
            BlockEntry(5,"Block 7") to legacy,BlockEntry(6,"Post Wettkampf") to helper)
        val accepted=tabs.filter { GridDiscovery.hasBlockStructure(it.second) }.map { it.first }
        val blocks=PlanSelection.blocks(accepted)
        assertEquals(listOf(2,3,4,5),blocks.map { it.id })
        assertEquals("Coach's Plan ",blocks.first().title)
        assertEquals(blocks,PlanSelection.blocks(accepted.asReversed()))
        assertEquals(setOf(2),PlanSelection.newBlocks(setOf(3,4,5),accepted))
        assertTrue(PlanSelection.newBlocks(emptySet(),accepted).isEmpty())
        assertFalse(GridDiscovery.hasBlockStructure(Grid(emptyList())))
        assertFalse(GridDiscovery.hasBlockStructure(Grid(listOf(listOf("Woche 1","Übung","RPE")))))
        assertTrue(GridDiscovery.hasBlockStructure(Grid(List(60) { emptyList<String>() }+standard.rows)))
    }
    @Test fun customOnlyTabsKeepPhysicalOrder() {
        val tabs=listOf(BlockEntry(1,"A"),BlockEntry(2,"B"))
        assertEquals(tabs,PlanSelection.blocks(tabs))
        assertEquals(tabs.reversed(),PlanSelection.blocks(tabs.reversed()))
    }
    @Test fun singleWeekAllowsSeparateDaysWithRepeatedHeadings() {
        val rows=List(4) { i->listOf(
            listOf("Order",if(i<2) "Tag "+i else "Freitag ","Woche 1","","","","","Session RPE: "),
            listOf("Nr","Übung","Sätze","Wdh ","Ist-Kg","Ziel-Kg","RPE","Notizen"),
            listOf("1","Demo "+i,"2","5","","","7","")
        ) }.flatten()
        val days=GridDiscovery.discover(Grid(rows)).days
        assertEquals(4,days.size)
        val filtered=GridDiscovery.discover(Grid(rows,hiddenRows=setOf(9,10,11))).days
        val visible=filtered.filter { it.publicationAt(2)==Publication.AVAILABLE }
        assertEquals(3,visible.size)
        assertEquals(1,visible.count { it.title=="Freitag" })
        assertEquals(Publication.HIDDEN,filtered.last().publicationAt(2))
        assertEquals(Publication.HIDDEN,filtered.last().publicationAt(8))
        assertEquals(listOf(8),visible.last().weeks.single().visibleExerciseRows)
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
