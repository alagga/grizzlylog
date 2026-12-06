package com.grizzlylog.core

import java.util.Locale

enum class ExerciseFamily { SQUAT, BENCH, DEADLIFT, OTHER }
data class ExerciseIdentity(val family: ExerciseFamily, val variantKey: String)
enum class ExerciseRelation { SAME_VARIANT, VARIANT_CHANGE, DIFFERENT_OR_UNKNOWN }

object ExerciseNames {
    private fun normal(raw: String): String = raw.lowercase(Locale.ROOT)
        .trim().replace(Regex("^([a-z]?[0-9]+[.)]?)\\s+"), "")
        .replace(Regex("\\blow[ -]?bar\\b"), "low bar")
        .replace(Regex("\\bhigh[ -]?bar\\b"), "high bar")
        .replace(Regex("\\bkniebeugen?\\b"), "squat")
        .replace(Regex("\\bbankdrücken\\b"), "bench press")
        .replace(Regex("\\bkreuzheben\\b"), "deadlift")
        .replace(Regex("\\s+"), " ").trim()
    fun identify(raw: String): ExerciseIdentity {
        val n=normal(raw)
        val family=when {
            Regex("\\bsquat\\b").containsMatchIn(n) -> ExerciseFamily.SQUAT
            Regex("\\bbench press\\b|\\blarsen press\\b|\\bspoto press\\b").containsMatchIn(n) -> ExerciseFamily.BENCH
            Regex("\\bdeadlift\\b|\\brdl\\b").containsMatchIn(n) -> ExerciseFamily.DEADLIFT
            else -> ExerciseFamily.OTHER
        }
        // Keep all qualifiers; never conflate pause, tempo, equipment, stance or unnamed variants.
        return ExerciseIdentity(family,n)
    }
    fun relation(old: String, current: String): ExerciseRelation {
        val a=identify(old); val b=identify(current)
        return when {
            a.variantKey.isNotBlank() && a.variantKey==b.variantKey -> ExerciseRelation.SAME_VARIANT
            a.family!=ExerciseFamily.OTHER && a.family==b.family -> ExerciseRelation.VARIANT_CHANGE
            else -> ExerciseRelation.DIFFERENT_OR_UNKNOWN
        }
    }
}
