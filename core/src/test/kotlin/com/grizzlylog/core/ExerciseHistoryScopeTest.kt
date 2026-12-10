package com.grizzlylog.core
import kotlin.test.*

class ExerciseHistoryScopeTest {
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
