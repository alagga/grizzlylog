package com.grizzlylog.core
import kotlin.test.*

class ExerciseHistoryScopeTest {
    @Test fun entireHistoryUsesPickerOrderAcrossCustomBlocks() {
        val tabs=listOf(BlockEntry(7,"Block 3"),BlockEntry(8,"Übergangswoche "),BlockEntry(9,"Block 2"),BlockEntry(10,"Base"))
        val current=HistoryPosition("Übergangswoche ","Woche 1","Tag 1",1,10,14,true,8)
        val old=current.copy(block="Block 2",week="Woche 5",tabId=9)
        val next=current.copy(block="Block 3",tabId=7)
        for(order in listOf(HistoryBlockOrder(tabs),HistoryBlockOrder(tabs.reversed()))) {
            assertTrue(ExerciseHistoryScope.includes(old,current,true,order))
            assertTrue(ExerciseHistoryScope.includes(old.copy(tabId=null),current,true,order))
            assertTrue(ExerciseHistoryScope.includes(old.copy(block="Base",tabId=10),current,true,order))
            assertTrue(ExerciseHistoryScope.includes(current,next,true,order))
            assertFalse(ExerciseHistoryScope.includes(next,current,true,order))
            assertFalse(ExerciseHistoryScope.includes(old,current,false,order))
            assertFalse(ExerciseHistoryScope.includes(old.copy(block="Unknown",tabId=null),current,true,order))
            assertFalse(ExerciseHistoryScope.includes(current.copy(block="Previous title"),current,true,order))
        }
    }
    @Test fun freelyNamedBlocksRespectPhysicalOrderAndStableIds() {
        val order=HistoryBlockOrder(listOf(BlockEntry(11,"Peak"),BlockEntry(12,"Base")))
        assertTrue(order.earlier("Base",null,"Peak",11))
        assertTrue(order.earlier("Old title",12,"Peak",11))
        assertFalse(order.earlier("Peak",11,"Base",12))
        assertFalse(order.earlier("Base",99,"Peak",11))
    }

    @Test fun sameDayAndBlockByDefault() {
        val current=HistoryPosition("Block 3","Woche 4","Tag 2",2,30,35,true,7)
        val earlier=current.copy(week="Woche 3")
        val other=earlier.copy(day="Tag 1",dayNumber=1,dayRow=0,exerciseRow=5)
        assertTrue(ExerciseHistoryScope.includes(earlier,current,false))
        assertFalse(ExerciseHistoryScope.includes(other,current,false))
        assertTrue(ExerciseHistoryScope.includes(other,current,true))
        assertFalse(ExerciseHistoryScope.includes(earlier.copy(uniqueExercise=false),current,false))
        assertFalse(ExerciseHistoryScope.includes(current,current,true))
        assertTrue(ExerciseHistoryScope.includes(other.copy(week="Woche 4"),current,true))
        assertFalse(ExerciseHistoryScope.includes(other.copy(week="Woche 5"),current,true))
        assertTrue(ExerciseHistoryScope.includes(other.copy(block="Block 2",tabId=5),current,true))
        assertFalse(ExerciseHistoryScope.includes(other.copy(block="Block 2",tabId=5),current,false))
    }
}
