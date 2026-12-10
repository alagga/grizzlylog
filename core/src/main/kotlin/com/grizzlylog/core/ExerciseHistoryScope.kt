package com.grizzlylog.core

/** Scope decisions use explicit day/order and exercise occurrence evidence, not just names. */
data class HistoryPosition(val block:String,val week:String,val day:String,val dayNumber:Int?,val dayRow:Int?,val exerciseRow:Int?,val uniqueExercise:Boolean=false,val tabId:Int?=null,val weekColumn:Int?=null,val uniqueWeek:Boolean=true)
object ExerciseHistoryScope {
    fun weekNumber(label:String)=Regex("[0-9]+").find(label)?.value?.toIntOrNull()
    fun includes(source:HistoryPosition,current:HistoryPosition,entire:Boolean):Boolean {
        val sw=weekNumber(source.week) ?: return false
        val cw=weekNumber(current.week) ?: return false
        val sameBlock=source.block==current.block && (source.tabId==null || current.tabId==null || source.tabId==current.tabId)
        if(!sameBlock) {
            if(!entire) return false
            val sb=PlanSelection.number(source.block) ?: return false
            val cb=PlanSelection.number(current.block) ?: return false
            return sb<cb
        }
        if(sw>cw) return false
        if(entire) return sw<cw || (source.uniqueWeek && current.uniqueWeek && source.week==current.week && (source.weekColumn==null || current.weekColumn==null || source.weekColumn==current.weekColumn) && source.dayNumber!=null && current.dayNumber!=null && source.dayNumber<current.dayNumber)
        return sw<cw && source.uniqueWeek && current.uniqueWeek && source.day==current.day && source.dayNumber!=null && source.dayNumber==current.dayNumber &&
            source.dayRow!=null && source.dayRow==current.dayRow && source.exerciseRow!=null && source.exerciseRow==current.exerciseRow &&
            source.uniqueExercise && current.uniqueExercise
    }
}
