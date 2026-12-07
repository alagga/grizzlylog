package com.grizzlylog.core

import java.util.Locale

/** Exercise identity, not a movement-family history. Only known spelling aliases merge. */
object ExerciseNames {
    fun key(raw: String): String = raw.lowercase(Locale.ROOT).trim()
        .replace(Regex("\\blow[ -]?bar\\b"), "low bar")
        .replace(Regex("\\bhigh[ -]?bar\\b"), "high bar")
        .replace(Regex("\\bkniebeugen?\\b"), "squat")
        .replace(Regex("\\bbankdrücken\\b"), "bench press")
        .replace(Regex("\\bkreuzheben\\b"), "deadlift")
        .replace(Regex("\\s+"), " ").trim()
    // Order labels are not exercise variants. Keep the existing identity key for saved drafts.
    private val orderPrefix=Regex("^[A-Za-z]\\d+\\)\\s*")
    private val wkStyle=Regex("\\bwk[\\s-]*stil\\b",RegexOption.IGNORE_CASE)
    private val typoChoice=Regex("\\bnsch Wahl\\b",RegexOption.IGNORE_CASE)
    /** Only structural order prefixes, whitespace and unambiguous spelling corrections.
     * Preserve tempo, equipment, unilateral/optional qualifiers and replacement labels. */
    fun historicalDisplay(raw:String):String=raw.trim().replace(orderPrefix,"")
        .replace(Regex("\\s+")," ").replace(wkStyle,"WK-Stil").replace(typoChoice,"nach Wahl").trim()
    fun historyKey(raw:String):String=key(historicalDisplay(raw))
    fun sameExercise(a: String,b: String): Boolean = key(a).isNotBlank() && key(a)==key(b)
}

/** A completed cell's previously observed name is immutable. No inference on first import. */
data class ExerciseObservation(val originalName: String,val rawActual: String)
object HistoricalNames {
    fun resolve(previous: ExerciseObservation?, name: String, actual: String): ExerciseObservation? {
        if (actual.isBlank() || name.isBlank()) return null
        return previous?.takeIf { it.rawActual == actual } ?: ExerciseObservation(name,actual)
    }
}
