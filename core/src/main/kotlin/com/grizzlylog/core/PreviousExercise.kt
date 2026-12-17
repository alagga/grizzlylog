package com.grizzlylog.core

/** A previous-week reference, never part of the current exercise's history or suggestions. */
data class PreviousExercise(val name: String, val rawActual: String, val prescribedReps: String, val replacement: Boolean)

object PreviousExercises {
    fun find(grid: Grid, day: DayPreview, current: WeekPreview, row: Int,
             observedNames: Map<Pair<Int,Int>,String>): PreviousExercise? {
        if (current.publication != Publication.AVAILABLE || row !in current.visibleExerciseRows) return null
        val weeks = day.weeks.sortedBy { it.startColumn }
        val index = weeks.indexOfFirst { it.startColumn == current.startColumn }
        if (index <= 0) return null
        val previous = weeks[index-1]
        // Never skip an unpublished, hidden or ambiguous week or repeated labels.
        if (previous.number != current.number-1 || previous.publication != Publication.AVAILABLE ||
            row !in previous.visibleExerciseRows ||
            weeks.count { it.number == previous.number } != 1 ||
            weeks.count { it.number == current.number } != 1) return null
        val anchor = (0 until grid.width).firstOrNull { grid.cell(day.headerRow,it).equals("Order",true) } ?: return null
        val currentName = observedNames[row to current.startColumn] ?: grid.cell(row,anchor+1)
        val oldName = observedNames[row to previous.startColumn] ?: return null
        val actual = grid.cell(row,previous.startColumn+2)
        if (currentName.isBlank() || oldName.isBlank() || actual.isBlank()) return null
        return PreviousExercise(oldName,actual,grid.cell(row,previous.startColumn+1),
            !ExerciseNames.sameExercise(currentName,oldName))
    }
}

enum class WeekChange { ADDED, REPLACED, EXTRA_SET }

fun PlannedDay.weekChange(e:PlanExercise,set:PlanSet?=null):WeekChange? {
    if(week.legacy || e.warmup || e.countMismatch || previous.none { !it.warmup }) return null
    val old=prior(e)
    if(old==null) return if(set==null && previous.none { ExerciseNames.sameExercise(it.name,e.name) }) WeekChange.ADDED else null
    if(old.countMismatch) return null
    if(!ExerciseNames.sameExercise(old.name,e.name)) return if(set==null) WeekChange.REPLACED else null
    return if(set!=null && set.index>old.count) WeekChange.EXTRA_SET else null
}
