package com.grizzlylog.core

/** Wall timestamps persist across process death and reboot. Elapsed duration includes breaks and time away. */
data class WorkoutTiming(val startedAt:Long?=null,val endedAt:Long?=null) {
    init { require(startedAt==null || startedAt>0);require(endedAt==null || (startedAt!=null && endedAt>=startedAt)) }
    val running:Boolean get()=startedAt!=null && endedAt==null
    fun start(now:Long):WorkoutTiming=if(startedAt==null) WorkoutTiming(now) else this
    fun finish(now:Long):WorkoutTiming=if(running) copy(endedAt=now.coerceAtLeast(startedAt!!)) else this
    fun elapsed(now:Long):Long?=startedAt?.let { ((endedAt ?: now)-it).coerceAtLeast(0) }
}

data class WeekProgress(val column:Int,val available:Boolean,val complete:Boolean)
/** A sheet week has no guaranteed calendar date. Choose first available unfinished week, otherwise latest available. */
fun currentWorkoutWeek(weeks:List<WeekProgress>):Int? =
    weeks.sortedBy { it.column }.firstOrNull { it.available && !it.complete }?.column
        ?: weeks.filter { it.available }.maxOfOrNull { it.column }
