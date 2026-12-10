package com.grizzlylog.core

/** A checklist mark is not a measured weight, reps or RPE. Never synthesize an Actual. */
object WorkoutChecklist {
    fun key(e:PlanExercise,s:PlanSet?=null)=e.row.toString()+":"+(s?.index ?: 0)
    fun eligible(e:PlanExercise,s:PlanSet):Boolean =
        !s.film && !e.countMismatch && s.kg.isBlank() && s.rpe.isBlank()
    fun suggestedSharedWeight(e:PlanExercise,s:PlanSet):String? =
        e.raw.trim().takeIf { e.layout==Layout.GROUPED && eligible(e,s) && !s.ambiguousReps &&
            s.target.reps!=null && it.matches(Regex("[0-9]{1,4}(?:[.,][0-9]{1,4})?")) &&
            PlanParser.decimal(it)?.let { n->n.signum()>=0 && n<=java.math.BigDecimal("2000") }==true }
    fun total(plan:PlannedDay)=plan.exercises.sumOf { if(it.warmup) 1 else it.sets.size }
    fun isDone(key:String,actualKeys:Set<String>,checked:Set<String>,imported:Set<String>,reopened:Set<String>) =
        key !in reopened && (key in actualKeys || key in checked || key in imported)
    fun importedKeys(plan:PlannedDay):Set<String> = plan.exercises.flatMap { e->
        if(e.warmup) listOfNotNull(key(e).takeIf { e.completionMarker })
        else e.sets.filter { it.completed }.map { key(e,it) }
    }.toSet()
    fun done(plan:PlannedDay,actualKeys:Set<String>,checked:Set<String>,reopened:Set<String> = emptySet()):Int {
        val imported=importedKeys(plan)
        return plan.exercises.sumOf { e->
            if(e.warmup) { if(isDone(key(e),actualKeys,checked,imported,reopened)) 1 else 0 }
            else e.sets.count { s->isDone(key(e,s),actualKeys,checked,imported,reopened) }
        }
    }
}
