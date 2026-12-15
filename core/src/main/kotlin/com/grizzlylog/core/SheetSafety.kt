package com.grizzlylog.core

// This is a pure preflight decision, not a transport or atomic write guarantee.
enum class AthleteField { ACTUAL, VARIABLE_REPS, SESSION_RPE, NOTES, SET_RPE, FIXED_WEIGHT_ACTUAL }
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

/** A prefilled scalar in the explicitly designated Ist-Kg result column can
 * be completed with an actual, without touching Wdh, Ziel-Kg or RPE.
 * Initial numeric and literal string inputs are allowed only after exact
 * fresh raw/display/effective-value checks, never a formula or rounded value. */
object FixedWeightActualWrite {
    fun permits(e:PlanExercise,s:PlanSet,before:String,after:String):Boolean {
        if(e.warmup || e.countMismatch || s.coachWeight.isBlank() || s.resultOffset!=2 ||
            s.coachWeight!=before.trim() || s.durationSeconds!=null) return false
        val initial=PlanParser.decimal(before) ?: return false
        val results=if(e.layout==Layout.INDIVIDUAL) listOf(ImportMeasurements.individual(after,s.target.reps))
            else ImportMeasurements.grouped(after,s.reps,e.count) ?: return false
        // Never erase a shared load while any grouped set is still outstanding.
        return results.size==(if(e.layout==Layout.INDIVIDUAL) 1 else e.count) &&
            results.all { m->m?.takeIf { it.isEditableStrict }?.editableActual?.let { a->
                a.kg.compareTo(initial)==0 || (s.kg.isNotBlank() && !s.ambiguousKg && (s.target.kg!=null || s.kgRange!=null))
            }==true }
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
