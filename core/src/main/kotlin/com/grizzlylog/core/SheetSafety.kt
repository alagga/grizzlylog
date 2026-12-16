package com.grizzlylog.core

// This is a pure preflight decision, not a transport or atomic write guarantee.
enum class AthleteField { ACTUAL, VARIABLE_REPS, SESSION_RPE, NOTES, SET_RPE, FIXED_WEIGHT_ACTUAL, PRESERVE_TARGET_WEIGHT }
data class CellIdentity(val spreadsheet: String, val sheetId: Int, val row: Int, val column: Int,
    val structureFingerprint: String)
data class CellSnapshot(val identity: CellIdentity, val rawValue: String?, val rawType: String,
    val field: AthleteField?, val hidden: Boolean, val formula: Boolean, val protected: Boolean,
    val richText: Boolean, val uniqueMapping: Boolean)
enum class WriteDecision { ALLOW, CONFLICT, UNSAFE }
fun preflight(baseline: CellSnapshot, fresh: CellSnapshot): WriteDecision {
    if (baseline.field == null || fresh.field == null || !baseline.uniqueMapping || !fresh.uniqueMapping ||
        baseline.hidden || fresh.hidden || baseline.formula || fresh.formula || baseline.protected ||
        fresh.protected || baseline.richText || fresh.richText) return WriteDecision.UNSAFE
    if (baseline.identity != fresh.identity || baseline.field != fresh.field ||
        baseline.rawType != fresh.rawType || baseline.rawValue != fresh.rawValue) return WriteDecision.CONFLICT
    return WriteDecision.ALLOW
}

/** Complete a literal initial Ist-Kg load. Only a paired, empty Ziel-Kg
 * destination can preserve a differing standalone coach weight. Never write RPE. */
object FixedWeightActualWrite {
    data class Decision(val preserveTarget:String?=null)
    fun decision(e:PlanExercise,s:PlanSet,before:String,after:String):Decision? {
        if(e.warmup || e.countMismatch || s.coachWeight.isBlank() || s.resultOffset!=2 ||
            s.coachWeight!=before.trim() || s.durationSeconds!=null) return null
        val initial=PlanParser.decimal(before)?.takeIf { it.signum()>=0 } ?: return null
        val results=if(e.layout==Layout.INDIVIDUAL) listOf(ImportMeasurements.individual(after,s.target.reps))
            else ImportMeasurements.grouped(after,s.reps,e.count) ?: return null
        if(results.size!=(if(e.layout==Layout.INDIVIDUAL) 1 else e.count)) return null
        val actuals=results.map { it?.takeIf { m->m.isEditableStrict }?.editableActual ?: return null }
        if(actuals.all { it.kg.compareTo(initial)==0 }) return Decision()
        if(s.kg.isBlank()) return Decision(before)
        return Decision().takeIf { !s.ambiguousKg && (s.target.kg!=null || s.kgRange!=null) }
    }
    fun permits(e:PlanExercise,s:PlanSet,before:String,after:String):Boolean =
        decision(e,s,before,after)?.let { it.preserveTarget==null }==true

    /** Independently enforce a complete one-to-one pairing before any transport. */
    fun validPairs(plan:PlannedDay,cells:List<SyncCell>):Boolean {
        val fixed=cells.filter { it.field==AthleteField.FIXED_WEIGHT_ACTUAL }
        val preserves=cells.filter { it.field==AthleteField.PRESERVE_TARGET_WEIGHT }
        val expected=mutableListOf<SyncCell>()
        for(t in fixed) {
            if(t.cell.column!=plan.week.startColumn+2 || t.cell.merge!=null) return false
            val exercise=plan.exercises.singleOrNull { e->e.sets.any { s->s.row==t.cell.row } } ?: return false
            val set=exercise.sets.first { it.row==t.cell.row }
            val decision=decision(exercise,set,t.cell.before,t.after) ?: return false
            decision.preserveTarget?.let { expected.add(SyncCell(NoteCell(t.cell.row,t.cell.column+1,""),it,AthleteField.PRESERVE_TARGET_WEIGHT)) }
        }
        return expected.size==preserves.size && expected.toSet()==preserves.toSet()
    }

    /** Exact new identity for only the verified target-cell additions. No
     * unrelated coach edits can gain a valid session association. */
    fun transitionedFingerprint(plan:PlannedDay,targets:Map<Int,String>):String {
        if(targets.isEmpty()) return plan.fingerprint
        return plan.copy(exercises=plan.exercises.map { e->e.copy(sets=e.sets.map { s->
            targets[s.row]?.let { s.copy(kg=it) } ?: s
        }) }).fingerprint
    }

    fun matchesRaw(before:String,rawType:String,rawValue:String?,formatted:String,
                   effectiveString:String?,effectiveNumber:String?):Boolean {
        if(formatted!=before || before.isBlank()) return false
        val shown=PlanParser.decimal(before) ?: return false
        if(shown.signum()<0) return false
        return when(rawType) {
            "string" -> rawValue==before && effectiveString==before
            "number" -> rawValue?.toBigDecimalOrNull()?.compareTo(shown)==0 &&
                effectiveNumber?.toBigDecimalOrNull()?.compareTo(shown)==0
            else -> false
        }
    }
}
