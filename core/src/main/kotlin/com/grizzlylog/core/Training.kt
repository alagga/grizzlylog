package com.grizzlylog.core

import java.math.BigDecimal

data class Prescription(val reps: Int?, val kg: BigDecimal?, val rpe: BigDecimal?)
data class Actual(val reps: Int, val kg: BigDecimal, val rpe: BigDecimal?, val half:Boolean=false,val rough:Boolean=false) {
    val repsText:String get()=reps.toString()+(if(half) ",5" else "")+(if(rough) "~" else "")
    val recordEligible:Boolean get()=reps>0 && !half && !rough
    init {
        require(reps in 0..1000 && (!half || reps<1000) && kg.signum() >= 0)
        require(rpe == null || rpe >= BigDecimal.ZERO && rpe <= BigDecimal.TEN)
    }
}
enum class Layout { INDIVIDUAL, GROUPED }
data class SetSnapshot(
    val localId: String,
    val exercise: String,
    val index: Int,
    val total: Int,
    val target: Prescription,
    val actual: Actual?,
    val filmRequested: Boolean,
    val feedback: String = ""
) {
    init { require(localId.isNotBlank() && exercise.isNotBlank() && index in 1..total) }
}
data class SessionDraft(val localId: String, val day: Int, val generalFeedback: String = "",
    val sessionRpe: BigDecimal? = null) {
    init { require(day > 0 && localId.isNotBlank()) }
    fun canFinish(): Boolean = sessionRpe?.let { it >= BigDecimal.ZERO && it <= BigDecimal.TEN } ?: false
    fun heading(): String = "Tag $day Training:" + if (generalFeedback.isBlank()) "" else "\n$generalFeedback"
}
private fun BigDecimal.de(): String = stripTrailingZeros().toPlainString().replace('.', ',')
object EntryCodec {
    private val number = "[0-9]+(?:[.,][0-9]+)?"
    private val full = Regex("^(?:([0-9]+(?:[.,]5)?~?)\\s*[x×]\\s*)?($number)\\s*@\\s*($number|\\?)$")
    private fun decimal(s: String): BigDecimal = s.replace(',', '.').toBigDecimal()
    // Only canonical complete entries. Unknown/legacy shorthand remains raw for review.
    fun decode(raw: String, prescribedReps: Int?, layout: Layout): Actual? {
        val m = full.matchEntire(raw.trim()) ?: return null
        val explicit=m.groupValues[1]
        if(layout==Layout.GROUPED && explicit.isEmpty()) return null
        val parsed=if(explicit.isEmpty()) prescribedReps?.takeIf { it in 0..1000 }?.let { RepNotation(it) } else RepNotation.parse(explicit)
        val reps=parsed ?: return null
        return runCatching { Actual(reps.whole,decimal(m.groupValues[2]),m.groupValues[3].takeUnless { it=="?" }?.let(::decimal),reps.half,reps.rough) }.getOrNull()
    }
    fun encode(actual: Actual, target: Prescription, layout: Layout): String {
        val prefix = if (layout == Layout.GROUPED || actual.reps != target.reps || actual.half || actual.rough) "${actual.repsText}x" else ""
        return prefix + actual.kg.de() + "@" + (actual.rpe?.de() ?: "?")
    }
    /** Sheet-only notation: no RPE is not a question mark or zero.
     * Always retain explicit reps and load when no @RPE disambiguates a result.
     * Keep the internal codec unchanged for old local backups and receipts. */
    fun encodeSheet(actual:Actual,target:Prescription,layout:Layout):String =
        if(actual.rpe==null) actual.repsText+"x"+actual.kg.de() else encode(actual,target,layout)
    fun encodeSheetGroup(actuals:List<Actual>,target:Prescription):String =
        actuals.joinToString("; ") { encodeSheet(it,target,Layout.GROUPED) }
    fun encodeGroup(actuals: List<Actual>, target: Prescription): String =
        actuals.joinToString("; ") { encode(it, target, Layout.GROUPED) }
    fun decodeGroup(raw: String): List<Actual>? {
        if (raw.isBlank()) return emptyList()
        return raw.split(';').map { decode(it, null, Layout.GROUPED) ?: return null }
    }
}
object Suggestions {
    // Caller must establish unique same exercise variant/day/role in the preceding week.
    fun accessoryWeight(isAccessory: Boolean, sameExerciseContext: Boolean,
        current: Prescription, previous: Prescription, logged: Actual?): BigDecimal? {
        if (!isAccessory || !sameExerciseContext || logged == null || current.kg != null) return null
        if (current.reps == null || current.reps != previous.reps || current.rpe == null ||
            previous.rpe == null || current.rpe.compareTo(previous.rpe) != 0) return null
        return logged.kg
    }
}
fun SetSnapshot.caption(): String? = actual?.let {
    "${ExerciseNames.feedbackName(exercise)} Satz $index/$total ${it.repsText}x${it.kg.de()}@${it.rpe?.de() ?: "?"}: $feedback"
}
