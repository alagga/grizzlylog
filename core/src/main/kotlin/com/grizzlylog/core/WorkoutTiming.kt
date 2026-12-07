package com.grizzlylog.core

/** Persisted wall timestamps; ordinary time away counts, only explicit pauses are excluded. */
data class WorkoutTiming(val startedAt:Long?=null,val endedAt:Long?=null,
                         val pausedAt:Long?=null,val pausedMillis:Long=0) {
    init {
        require(startedAt==null || startedAt>0)
        require(endedAt==null || (startedAt!=null && endedAt>=startedAt))
        require(pausedAt==null || (startedAt!=null && endedAt==null && pausedAt>=startedAt))
        require(pausedMillis>=0 && (startedAt!=null || pausedMillis==0L))
    }
    val running:Boolean get()=startedAt!=null && endedAt==null
    val paused:Boolean get()=running && pausedAt!=null
    fun start(now:Long):WorkoutTiming=if(startedAt==null) WorkoutTiming(now) else this
    fun pause(now:Long):WorkoutTiming=if(running && !paused) copy(pausedAt=now.coerceAtLeast(startedAt!!)) else this
    fun resume(now:Long):WorkoutTiming=if(paused) copy(pausedMillis=pausedMillis+(now-pausedAt!!).coerceAtLeast(0),pausedAt=null) else this
    fun finish(now:Long):WorkoutTiming=if(running) {
        val end=now.coerceAtLeast(startedAt!!)
        resume(end).copy(endedAt=end)
    } else this
    fun elapsed(now:Long):Long?=startedAt?.let { ((endedAt ?: pausedAt ?: now)-it-pausedMillis).coerceAtLeast(0) }
}

data class WeekProgress(val column:Int,val available:Boolean,val complete:Boolean)
/** A sheet week has no guaranteed calendar date. Choose first available unfinished week, otherwise latest available. */
fun currentWorkoutWeek(weeks:List<WeekProgress>):Int? =
    weeks.sortedBy { it.column }.firstOrNull { it.available && !it.complete }?.column
        ?: weeks.filter { it.available }.maxOfOrNull { it.column }
