package com.grizzlylog.core

import java.util.Locale

data class ExerciseLabel(val title:String,val detail:String="")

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
    // Presentation only; never use the title alone for identity or writes.
    private val suffix=Regex("\\s+(?:WK-Stil|Wettkampfstil|\\d+(?:[.,]\\d+)?\\s*(?:Sek\\.?|Sekunden)\\s+.*pausiert|pausiert\\s+am\\s+Knie|Tempo\\s+TnG|Unilateral(?:,?\\s+wenn\\s+möglich)?|einarmig|einbeinig|breit\\s+zur\\s+Brust|eng|sitzend|vorgebeugt|isometrisch|Iso|nach\\s+Wahl|Medium\\s+Grip|(?:im|am|mit|ohne|auf|an|in)\\s+(?:Untergriff|Obergriff|Neutralgriff|enger Griff|breiter Griff)|\\d+-\\d+-\\d+(?:-\\d+)?|\\(\\d+\\s*cm\\s+Höhe\\)|\\(Neu\\))(?=\\s|$)",RegexOption.IGNORE_CASE)
    fun presentation(raw:String,explicitSuffix:String=""):ExerciseLabel {
        val full=historicalDisplay(raw)
        val explicit=historicalDisplay(explicitSuffix)
        val start=if(explicit.isNotBlank() && full.endsWith(" "+explicit,true)) full.length-explicit.length else full.length
        val cut=minOf(start,suffix.find(full)?.range?.first ?: full.length)
        val title=full.substring(0,cut).trim()
        return if(title.isBlank() || cut==full.length) ExerciseLabel(full) else ExerciseLabel(title,full.substring(cut).trim())
    }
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
