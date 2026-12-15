package com.grizzlylog.core

// This is a pure preflight decision, not a transport or atomic write guarantee.
enum class AthleteField { ACTUAL, VARIABLE_REPS, SESSION_RPE, NOTES, SET_RPE }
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

/** A date number *format* on an otherwise empty set-RPE result cell is
 * not a date value. Only a verified SET_RPE result route may use it, as
 * literal text. Never accept a numeric date, formula, or derived value. */
object DateFormattedRpeWrite {
    fun permitsGrid(grid:Grid,row:Int,column:Int,field:AthleteField?,before:String):Boolean {
        val pos=row to column
        return pos !in grid.dateCells || field==AthleteField.SET_RPE &&
            (before.isEmpty() || pos in grid.confirmedNonDateCells)
    }

    /** Applied to BOTH raw preflights and exact readback. The normal
     * field identity, ownership, protection and rich-cell guards still apply. */
    fun permitsRaw(field:AthleteField,rawType:String,rawValue:String?,formatted:String,
                   effectivePresent:Boolean,effectiveString:String?):Boolean =
        field==AthleteField.SET_RPE && when(rawType) {
            "blank" -> rawValue==null && formatted.isEmpty() && !effectivePresent
            "string" -> !rawValue.isNullOrEmpty() && rawValue==formatted && rawValue==effectiveString
            else -> false
        }
}
