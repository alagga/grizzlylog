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
    // Only explicitly approved, provably redundant qualifiers may disappear from
    // the comparison key. The stored source identity and write/fingerprint key stay exact.
    private val competition=Regex("\\s+(?:im\\s+)?(?:WK-Stil|Wettkampf[\\s-]*stil)$",RegexOption.IGNORE_CASE)
    private val competitionBases=setOf("bench press","squat","deadlift")
    private val spotoExplanation=Regex("(?:\\s*,\\s*|\\s+)(\\d+(?:[.,]\\d+)?)\\s*(?:Sek\\.?|Sekunden)\\s+knapp\\s+über\\s+der\\s+Brust\\s+pausiert[.!]?$",RegexOption.IGNORE_CASE)
    private val spotoTempo=Regex("^Spoto Press\\s+(?:Tempo\\s+)?(\\d+)-(\\d+)-(\\d+)$",RegexOption.IGNORE_CASE)
    private val benchExplanation=Regex("(?:\\s*,\\s*|\\s+)(\\d+(?:[.,]\\d+)?)\\s*(?:Sek\\.?|Sekunden)\\s+pausiert[.!]?$",RegexOption.IGNORE_CASE)
    private val benchTempo=Regex("^(?:Bankdrücken|Bench Press)\\s+(?:Tempo\\s+)?(\\d+)-(\\d+)-(\\d+)$",RegexOption.IGNORE_CASE)
    private val tempo=Regex("(?<![\\d-])\\d+(?:\\s*[-–]\\s*\\d+){2,3}(?![\\d-])")
    private val optionalInfo=Regex("\\s+(?:Unilateral,?\\s+wenn\\s+möglich|nach\\s+Wahl|\\(Neu\\))$",RegexOption.IGNORE_CASE)
    private val variantQualifier=Regex("^(?:.*\\b(?:Untergriff|Obergriff|Neutralgriff|Griff|Griffbreite|pausiert|einarmig|einbeinig|isometrisch|Iso|sitzend|vorgebeugt|bilateral)\\b.*|\\d+\\s*(?:Sek\\.?|Sekunden).*)$",RegexOption.IGNORE_CASE)
    private fun before(full:String,m:MatchResult)=full.substring(0,m.range.first).trimEnd(' ', ',')
    private fun redundantCompetition(full:String):MatchResult? =
        competition.find(full)?.takeIf { key(before(full,it)) in competitionBases }
    private fun matchingPause(full:String,explanation:Regex,tempoCode:Regex):MatchResult? {
        val detail=explanation.find(full) ?: return null
        val code=tempoCode.matchEntire(before(full,detail)) ?: return null
        val seconds=detail.groupValues[1].replace(',','.').toBigDecimalOrNull() ?: return null
        return detail.takeIf { seconds.compareTo(code.groupValues[2].toBigDecimal())==0 }
    }
    private fun redundantPause(full:String):MatchResult? =
        matchingPause(full,spotoExplanation,spotoTempo) ?: matchingPause(full,benchExplanation,benchTempo)
    fun presentation(raw:String,explicitSuffix:String=""):ExerciseLabel {
        val full=historicalDisplay(raw)
        // The entire name retains the tempo and meaningful variations (e.g. grip,
        // equipment, pause location or unilateral execution). A separate explanation
        // may be displayed below it without changing any source identity.
        val known=competition.find(full) ?: redundantPause(full) ?: spotoExplanation.find(full) ?: optionalInfo.find(full)
        if(known!=null) {
            val title=before(full,known)
            val detail=known.value.trimStart(' ', ',')
            if(title.isNotBlank() && !tempo.containsMatchIn(detail)) return ExerciseLabel(title,detail)
        }
        val explicit=historicalDisplay(explicitSuffix)
        if(explicit.isNotBlank() && full.endsWith(" "+explicit,true) &&
            !tempo.containsMatchIn(explicit) && !variantQualifier.matches(explicit)) {
            val title=full.dropLast(explicit.length).trimEnd(' ', ',')
            if(title.isNotBlank()) return ExerciseLabel(title,explicit)
        }
        return ExerciseLabel(full)
    }
    /** Used by history/PR grouping only. Do not substitute for key() or sameExercise()
     * in drafts, exact source matching or write preflight. Unknown variants stay separate. */
    fun historyKey(raw:String):String {
        val full=historicalDisplay(raw)
        val redundant=redundantCompetition(full) ?: redundantPause(full)
        return key(if(redundant!=null) before(full,redundant) else full)
    }
    /** Display-only feedback caption. Keep the entire raw name for matching and storage. */
    fun feedbackName(raw:String):String= presentation(raw.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()).title.ifBlank { presentation(raw).title }
    fun bodyweightExercise(raw:String):Boolean=Regex("\\b(?:klimmz[uü]ge?|pull[ -]?ups?|chin[ -]?ups?|dips?|liegest[uü]tze?|push[ -]?ups?)\\b",RegexOption.IGNORE_CASE).containsMatchIn(raw)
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
