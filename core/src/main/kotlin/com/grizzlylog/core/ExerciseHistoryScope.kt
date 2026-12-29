package com.grizzlylog.core

/** Scope decisions use explicit day/order and exercise occurrence evidence, not just names. */
data class HistoryPosition(val block:String,val week:String,val day:String,val dayNumber:Int?,val dayRow:Int?,val exerciseRow:Int?,val uniqueExercise:Boolean=false,val tabId:Int?=null,val weekColumn:Int?=null,val uniqueWeek:Boolean=true)
/** Same newest-first order as the picker, independent of archive loading order.
 * Older local snapshots without an ID can use an exact, unique sheet title. */
class HistoryBlockOrder(tabs:List<BlockEntry>) {
    private val ordered=PlanSelection.blocks(tabs)
    private val byId=ordered.mapIndexed { i,b->b.id to i }.toMap()
    private val byTitle=ordered.indices.groupBy { ordered[it].title }.mapValues { it.value.singleOrNull() }
    fun index(title:String,id:Int?):Int?=if(id!=null) byId[id] else byTitle[title]

    fun earlier(source:String,sourceId:Int?,current:String,currentId:Int?):Boolean {
        val s=index(source,sourceId)
        val c=index(current,currentId)
        if(s!=null && c!=null) return s>c
        // Preserve the existing comparison for detached numbered sessions only.
        val previous=PlanSelection.number(source) ?: return false
        val active=PlanSelection.number(current) ?: return false
        return previous<active
    }
    companion object { val EMPTY=HistoryBlockOrder(emptyList()) }
}

object ExerciseHistoryScope {
    fun weekNumber(label:String)=Regex("[0-9]+").find(label)?.value?.toIntOrNull()
    fun includes(source:HistoryPosition,current:HistoryPosition,entire:Boolean,order:HistoryBlockOrder=HistoryBlockOrder.EMPTY):Boolean {
        val sw=weekNumber(source.week) ?: return false
        val cw=weekNumber(current.week) ?: return false
        val sameBlock=source.block==current.block && (source.tabId==null || current.tabId==null || source.tabId==current.tabId)
        if(!sameBlock) {
            return entire && order.earlier(source.block,source.tabId,current.block,current.tabId)
        }
        if(sw>cw) return false
        if(entire) return sw<cw || (source.uniqueWeek && current.uniqueWeek && source.week==current.week && (source.weekColumn==null || current.weekColumn==null || source.weekColumn==current.weekColumn) && source.dayNumber!=null && current.dayNumber!=null && source.dayNumber<current.dayNumber)
        return sw<cw && source.uniqueWeek && current.uniqueWeek && source.day==current.day && source.dayNumber!=null && source.dayNumber==current.dayNumber &&
            source.dayRow!=null && source.dayRow==current.dayRow && source.exerciseRow!=null && source.exerciseRow==current.exerciseRow &&
            source.uniqueExercise && current.uniqueExercise
    }
}
