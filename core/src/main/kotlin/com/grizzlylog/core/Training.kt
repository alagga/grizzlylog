package com.grizzlylog.core

import java.math.BigDecimal

data class Prescription(val reps: Int?, val kg: BigDecimal?, val rpe: BigDecimal?)
data class Actual(val reps: Int, val kg: BigDecimal, val rpe: BigDecimal?) {
    init {
        require(reps > 0 && kg.signum() >= 0)
        require(rpe == null || rpe >= BigDecimal.ONE && rpe <= BigDecimal.TEN)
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
    fun canFinish(): Boolean = sessionRpe?.let { it >= BigDecimal.ONE && it <= BigDecimal.TEN } ?: false
    fun heading(): String = "Tag $day Training:" + if (generalFeedback.isBlank()) "" else "\n$generalFeedback"
}
private fun BigDecimal.de(): String = stripTrailingZeros().toPlainString().replace('.', ',')
object EntryCodec {
    private val number = "[0-9]+(?:[.,][0-9]+)?"
    private val full = Regex("^(?:([0-9]+)\\s*[x×]\\s*)?($number)\\s*@\\s*($number|\\?)$")
    private fun decimal(s: String): BigDecimal = s.replace(',', '.').toBigDecimal()
    // Only canonical complete entries. Unknown/legacy shorthand remains raw for review.
    fun decode(raw: String, prescribedReps: Int?, layout: Layout): Actual? {
        val m = full.matchEntire(raw.trim()) ?: return null
        val explicit = m.groupValues[1].toIntOrNull()
        if (layout == Layout.GROUPED && explicit == null) return null
        val reps = explicit ?: prescribedReps ?: return null
        return runCatching { Actual(reps, decimal(m.groupValues[2]), m.groupValues[3].takeUnless { it == "?" }?.let(::decimal)) }.getOrNull()
    }
    fun encode(actual: Actual, target: Prescription, layout: Layout): String {
        val prefix = if (layout == Layout.GROUPED || actual.reps != target.reps) "${actual.reps}x" else ""
        return prefix + actual.kg.de() + "@" + (actual.rpe?.de() ?: "?")
    }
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
        return logged.kg.takeIf { logged.reps == current.reps }
    }
}
fun SetSnapshot.caption(): String? = actual?.let {
    "$exercise Satz $index/$total ${it.reps}x${it.kg.de()}@${it.rpe?.de() ?: "?"}: $feedback"
}
