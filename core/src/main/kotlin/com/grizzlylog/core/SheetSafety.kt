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
