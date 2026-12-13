package com.grizzlylog.app

import com.grizzlylog.core.*

/** Construct on the existing IO executor, publish atomically with the imported grid. */
data class PlanProjection(val discovery:Discovery,val days:List<Pair<Int,PlannedDay>>,val review:List<ImportFinding> = emptyList(),val blockDate:StatsBlockDate?=null) {
    data class Audit(val countMismatch:Int,val rawEntries:Int,val layoutWarnings:Int,val missingWeights:Int,
        val fractional:Int,val partial:Int,val rpeRanges:Int,val textPrescriptions:Int,val missingAnchors:Int,val measured:Int,
        val timedLoads:Int,val sourceDateValues:Int,val unresolved:Int)
    val audit:Audit by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val plans=days.map { it.second }
        val exercises=plans.flatMap { it.exercises }
        val evidence=exercises.flatMap { e->e.sets.mapNotNull { it.measurement } }
        Audit(exercises.count { it.countMismatch },unparsedCount(),
            discovery.warnings.size+discovery.days.sumOf { d->d.weeks.count { it.publication==Publication.NEEDS_REVIEW } },
            evidence.count { !it.completionMarker && it.weightText.isBlank() && (it.reps!=null || it.rpe!=null || it.rpeRange!=null) },
            evidence.count { it.fractional },evidence.count { it.actual==null && (!it.completionMarker || it.hasKnownValues) },evidence.count { it.rpeRange!=null || it.rpeSides!=null },
            exercises.count { it.prescriptionText.isNotBlank() },
            plans.sumOf { p->p.week.visibleExerciseRows.count { row->p.exercises.none { it.row==row } } },
            evidence.count { it.actual!=null },evidence.count { it.durationLoad },
            evidence.count { it.repsDate || it.weightDate || it.rpeDate },
            exercises.count { e->e.raw.isNotBlank() && e.sharedWeight==null && !e.completionMarker && e.sets.none { it.measurement!=null } }+
                evidence.count { !it.recognizedNotation && !it.completionMarker })

    }
    companion object {
        fun build(data:ImportedGrid,names:Map<Pair<Int,Int>,String>):PlanProjection {
            val discovery=GridDiscovery.discover(data.grid)
            val days=discovery.days.flatMapIndexed { i,d->
                d.weeks.filter { it.publication==Publication.AVAILABLE }.map { w->
                    val plan=PlanParser.day(data.grid,d,w,data.redCells,names)
                    plan.fingerprint // warm the immutable fingerprint off the UI thread
                    i+1 to plan
                }
            }
            val weeks=discovery.days.flatMap { it.weeks }.filter { it.publication==Publication.AVAILABLE }.maxOfOrNull { it.number }
            val date=StatsBlockDate(StatsBlockTimeline.headerStart(data.grid),weeks?.takeIf { it in 1..520 })
            return PlanProjection(discovery,days,ImportReview.collect(data.grid,discovery,days.map { it.second }),date).also { it.audit }
        }
    }
    fun unparsedCount():Int = days.sumOf { (_,p)->p.exercises.sumOf { e->
        (if(e.raw.isNotBlank() && !PlanParser.sharedWeightOnly(e) && !e.completionMarker) 1 else 0)+e.sets.count { it.rawActual.isNotBlank() && it.coachWeight.isBlank() && it.actual==null && it.measurement?.completionMarker!=true }
    } }
    fun log(diagnostics:Diagnostics,ordinal:Int?=null) {
        fun count(code:String,n:Int) { if(ordinal==null) diagnostics.event(code,n) else diagnostics.event("archive_"+code,n,ordinal) }
        val plans=days.map { it.second }
        count("review_errors",review.count { it.kind.severity==ReviewSeverity.ERROR })
        count("review_plan_structure",review.count { it.priority(false)==ReviewPriority.PLAN })
        count("review_main_lift_findings",review.count { it.priority(false)==ReviewPriority.MAIN_LIFTS })
        count("review_other_findings",review.count { it.priority(false)==ReviewPriority.OTHER })
        count("review_historical_warnings",review.count { it.priority(false)==ReviewPriority.WARNING })
        count("review_warnings",review.count { it.kind.severity==ReviewSeverity.WARNING })
        count("review_pattern",review.count { it.kind.category==ReviewCategory.PATTERN })
        count("review_structure",review.count { it.kind.category==ReviewCategory.STRUCTURE })
        count("review_source",review.count { it.kind.category==ReviewCategory.SOURCE })
        count("parsed_exercises",plans.sumOf { it.exercises.size })
        count("parsed_set_rows",plans.sumOf { p->p.exercises.sumOf { it.sets.size } })
        count("count_mismatch_exercises",plans.sumOf { p->p.exercises.count { it.countMismatch } })
        count("unparsed_entries",audit.rawEntries)
        count("missing_actual_weights",audit.missingWeights)
        count("fractional_rep_sets",audit.fractional)
        count("partial_measurements",audit.partial)
        count("actual_rpe_ranges",audit.rpeRanges)
        count("text_prescriptions",audit.textPrescriptions)
        count("missing_exercise_anchors",audit.missingAnchors)
        count("qualifier_labels",plans.filter { it.week.legacy }.sumOf { p->p.exercises.count { LegacyPlanReader.isTechniqueQualifier(it.name) } })
        count("measured_integer_sets",audit.measured)
        count("timed_load_observations",audit.timedLoads)
        count("ambiguous_source_dates",audit.sourceDateValues)
        count("unresolved_source_entries",audit.unresolved)
        count("released_day_weeks",days.size)
        count("hidden_day_weeks",discovery.days.sumOf { d->d.weeks.count { it.publication==Publication.HIDDEN } })
        count("unreleased_day_weeks",discovery.days.sumOf { d->d.weeks.count { it.publication==Publication.NOT_RELEASED } })
        count("session_rpe_values",plans.count { it.week.sessionRpeText.isNotBlank() })
        count("shared_weight_only",plans.sumOf { p->p.exercises.count(PlanParser::sharedWeightOnly) })
        count("partial_group_entries",plans.sumOf { p->p.exercises.count { it.raw.isNotBlank() && it.sets.any { s->s.actual!=null } } })
        count("parsed_days",discovery.days.size)
        count("discovery_warnings",discovery.warnings.size)
        count("unrecognized_week_groups",discovery.days.sumOf { day->day.weeks.count { it.publication==Publication.NEEDS_REVIEW } })
        // 1-based numeric row/column coordinates only, no cell contents, names or spreadsheet IDs.
        var budget=100
        val emitted=mutableSetOf<Triple<String,Int,Int>>()
        fun issue(code:String,row:Int,col:Int) {
            if(budget>0 && emitted.add(Triple(code,row,col))) { diagnostics.event(code,row+1,col+1,ordinal);budget-- }
        }
        for(p in plans) for(row in p.week.visibleExerciseRows) if(p.exercises.none { it.row==row }) issue("import_missing_exercise_cell",row,p.week.startColumn)
        for(p in plans) for(e in p.exercises) {
            val c=p.week.startColumn
            if(e.countMismatch) issue("import_count_mismatch_cell",e.row,c+(if(p.week.legacy) 1 else 0))
            if(e.raw.isNotBlank() && !PlanParser.sharedWeightOnly(e)) issue("import_unparsed_cell",e.row,c+(if(p.week.legacy) 1 else 2))
            for(s in e.sets) {
                if(s.rawActual.isNotBlank() && s.coachWeight.isBlank() && s.actual==null) issue("import_unparsed_cell",s.row,c+2)
                if(s.ambiguousReps && s.reps.isNotBlank() && !PlanParser.isRange(s.reps)) issue("import_ambiguous_reps_cell",if(p.week.legacy) e.row else s.row,c+1)
                if(p.week.legacy && s.measurement?.repsDate==true) issue("import_ambiguous_actual_reps_cell",s.row,c+4)
                if(s.ambiguousKg) issue("import_ambiguous_kg_cell",s.row,c+3)
                if(s.ambiguousRpe && s.rpe.isNotBlank() && !PlanParser.isRange(s.rpe)) issue("import_ambiguous_rpe_cell",s.row,c+(if(p.week.legacy) 6 else 4))
                if(p.week.legacy && s.measurement?.weightDate==true) issue("import_ambiguous_actual_weight_cell",s.row,c+2)
                if(p.week.legacy && s.measurement?.rpeDate==true) issue("import_ambiguous_actual_rpe_cell",s.row,c+5)
            }
        }
    }
}
