package com.grizzlylog.core

enum class LiftFamily { SQUAT, BENCH, DEADLIFT }

/** A broad relevance tag only. Never use as a comparison key or a write identity. */
object ImportPolicy {
    private val machines=Regex("\\b(?:hack[ -]?squat|belt[ -]?squat|pendulum|smith|multipresse|maschine|machine|beinpresse|leg press|good mornings?|wallsit)\\b")
    private val squat=Regex("\\b(?:squat|low bar|high bar|safety[ -]?bar|ssb|frontkniebeuge)\\b")
    private val bench=Regex("\\b(?:bench(?:[ -]?press)?|spoto(?: press)?|larsen(?: press)?|close[ -]?grip(?: bench(?:[ -]?press)?| press)|board press|floor press|pin press|schrägbankdrücken)\\b")
    private val deadlift=Regex("\\b(?:deadlift|sumo|rdls?|rumänisches kreuzheben|rumänisch(?:es)? deadlift|block pull|rack pull)\\b")
    fun family(raw:String):LiftFamily? {
        val key=ExerciseNames.key(ExerciseNames.historicalDisplay(raw))
        if(machines.containsMatchIn(key)) return null
        return when {
            deadlift.containsMatchIn(key)->LiftFamily.DEADLIFT
            squat.containsMatchIn(key)->LiftFamily.SQUAT
            (bench.containsMatchIn(key) || key=="close grip")->LiftFamily.BENCH
            else->null
        }
    }
}
