package com.grizzlylog.core

import java.math.BigDecimal
import java.security.MessageDigest
import java.util.Locale

/** Immutable projection of a published day. Source cells are never rewritten by this parser. */
data class PlanSet(
    val index:Int, val row:Int, val reps:String, val kg:String, val rpe:String,
    val rawActual:String, val actual:Actual?, val film:Boolean, val notes:String,
    val ambiguousReps:Boolean=false,
    val importDetail:String="",val ambiguousKg:Boolean=false,val ambiguousRpe:Boolean=false,
    val identityAmbiguousReps:Boolean=ambiguousReps,
    val measurement:ImportedMeasurement?=null,
    /** Literal initial load in modern Ist-Kg, not a performed measurement. */
    val coachWeight:String="",
    /** Modern per-set/group result destination relative to week start; 0 = no safe slot. */
    val resultOffset:Int=2
) {
    val completed:Boolean get()=actual!=null || measurement?.completionMarker==true
    val durationSeconds:BigDecimal? get()=reps.takeUnless { ambiguousReps }?.let(ImportMeasurements::durationSeconds)
    val repsRange:NumericInterval? get()=reps.takeUnless { ambiguousReps }?.let { NumericInterval.parse(it,BigDecimal.ONE,BigDecimal("1000")) }
    val targetKg:String get()=kg.ifBlank { coachWeight }
    private val targetKgAmbiguous:Boolean get()=kg.isNotBlank() && ambiguousKg
    val kgRange:NumericInterval? get()=targetKg.takeUnless { targetKgAmbiguous }?.let { NumericInterval.parse(it,BigDecimal.ZERO,BigDecimal("10000")) }
    val rpeRange:NumericInterval? get()=rpe.takeUnless { ambiguousRpe }?.let { NumericInterval.parse(it,BigDecimal.ONE,BigDecimal.TEN) }
    val target:Prescription get() = Prescription(
        reps.takeUnless { ambiguousReps }?.let(PlanParser::positiveInt),
        targetKg.takeUnless { targetKgAmbiguous }?.let(PlanParser::decimal)?.takeIf { it.signum()>=0 },
        rpe.takeUnless { ambiguousRpe }?.let(PlanParser::decimal)?.takeIf { it>=BigDecimal.ZERO && it<=BigDecimal.TEN })
}
data class PlanExercise(
    val name:String,val row:Int,val count:Int,val layout:Layout,val sets:List<PlanSet>,
    val raw:String="",val countMismatch:Boolean=false,val notes:String="",val warmup:Boolean=false,
    val prescriptionText:String="",val techniqueSuffix:String=""
) {
    fun noteText():String {
        val cells=linkedMapOf<Int,String>()
        if(notes.isNotEmpty()) cells[row]=notes
        for(s in sets) if(s.notes.isNotEmpty()) cells[s.row]=s.notes
        return NoteDistribution.join(cells.toSortedMap().values.toList())
    }
    val label:ExerciseLabel by lazy(LazyThreadSafetyMode.PUBLICATION) { ExerciseNames.presentation(name,techniqueSuffix) }
    val sharedWeight:BigDecimal? get()=if(layout==Layout.GROUPED && sets.isNotEmpty() && sets.all { it.coachWeight.isNotBlank() && it.measurement==null && it.actual==null }) PlanParser.decimal(raw) else null
    val completionMarker:Boolean get()=(warmup && CompletionMarkers.isMarker(raw)) || sets.any { it.measurement?.completionMarker==true }
}
data class PlannedDay(
    val day:DayPreview,val week:WeekPreview,val exercises:List<PlanExercise>,
    val previous:List<PlanExercise> = emptyList()
) {
    val fingerprint:String by lazy(LazyThreadSafetyMode.PUBLICATION) { PlanParser.digest(buildString {
        fun add(s:String) { append(s.length); append(':'); append(s) }
        add(day.title); add(day.headerRow.toString()); add(week.label); add(week.startColumn.toString())
        exercises.forEach { e ->
            add(ExerciseNames.key(e.name));add(e.row.toString());add(e.count.toString());add(e.layout.name)
            e.sets.forEach { s ->
                add(s.index.toString());add(s.row.toString());add(s.reps);add(s.kg);add(s.rpe);add(s.identityAmbiguousReps.toString())
            }
        }
    }) }
    fun prior(e:PlanExercise):PlanExercise? = previous.singleOrNull { it.row==e.row && !it.warmup }
    /** Previous values may be shown across a replacement but never used for weight suggestions. */
    fun suggestedWeight(e:PlanExercise,s:PlanSet):BigDecimal? {
        if(e.layout!=Layout.GROUPED || e.countMismatch || s.ambiguousReps || s.completed || s.targetKg.isNotBlank()) return null
        val old=prior(e) ?: return null
        if(old.layout!=Layout.GROUPED || old.countMismatch || !ExerciseNames.sameExercise(e.name,old.name)) return null
        if(exercises.count { ExerciseNames.sameExercise(it.name,e.name) }!=1 ||
            previous.count { ExerciseNames.sameExercise(it.name,e.name) }!=1) return null
        val p=old.sets.getOrNull(s.index-1) ?: return null
        if(p.ambiguousReps || p.actual==null || s.reps.isBlank() || p.reps!=s.reps) return null
        val r=s.target.rpe ?: return null
        if(p.target.rpe?.compareTo(r)!=0) return null
        return p.actual.kg
    }
}
object PlanParser {
    fun digest(raw:String):String {
        val bytes=MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val hex="0123456789abcdef"
        return buildString(bytes.size*2) { for(b in bytes) { val n=b.toInt() and 255;append(hex[n ushr 4]);append(hex[n and 15]) } }
    }
    fun decimal(s:String):BigDecimal? = s.trim().replace(',','.').toBigDecimalOrNull()
    fun positiveInt(s:String):Int? = decimal(s)?.let { runCatching { it.intValueExact() }.getOrNull() }?.takeIf { it in 1..1000 }
    private val rangePattern=Regex("^\\d+(?:[.,]\\d+)?\\s*[-–/]\\s*\\d+(?:[.,]\\d+)?$")
    fun isRange(s:String)=rangePattern.matches(s.trim())
    private fun meaningful(s:String)=s.trim().lowercase(Locale.ROOT) !in setOf("","/","-","–","x","off","entfällt")
    private val n="[0-9]+(?:[.,][0-9]+)?"
    private val literalLoad=Regex("^$n$")
    private fun coachWeight(raw:String,date:Boolean):String = raw.trim().takeIf { !date && literalLoad.matches(it) && decimal(it)?.signum()?.let { n->n>=0 }==true }.orEmpty()
    // Keep old split results readable. A prescribed-rep set uses Ist-Kg, not the RPE column, for new results.
    private data class Routed(val reps:String,val rpe:String,val offset:Int,val measured:List<ImportedMeasurement?>?)
    private fun route(coach:String,reps:String,rpe:String,count:Int,repDate:Boolean,rpeDate:Boolean,freeTarget:Boolean,literalRpe:Boolean=false):Routed {
        if(coach.isBlank()) return Routed(reps,rpe,2,null)
        val inReps=if(repDate) null else ImportMeasurements.fixedWeightResults(reps,coach,count,true)
        val inRpe=if(rpeDate) null else ImportMeasurements.fixedWeightResults(rpe,coach,count,false,
            prescribedReps=reps.takeUnless { repDate }?.let(::positiveInt),literalScalar=literalRpe)
        return when {
            inReps!=null && inRpe!=null -> Routed(reps,rpe,0,null)
            inReps!=null -> Routed("",rpe,1,inReps)
            inRpe!=null -> Routed(reps,"",4,inRpe)
            // Preserve uncertain historical split records as read-only evidence, never guess a writable slot.
            !repDate && reps.contains('@') -> Routed("",rpe,0,ImportMeasurements.grouped(coach,reps,count))
            reps.isBlank() && !repDate -> Routed(reps,rpe,1,null)
            !repDate && (positiveInt(reps)!=null || isRange(reps)) ->
                Routed(reps,rpe,if(freeTarget && rpe.isEmpty()) 4 else 2,null)
            else -> Routed(reps,rpe,0,null)
        }
    }
    fun individualActual(raw:String,reps:Int?):Actual?=ImportMeasurements.individual(raw,reps)?.actual
    fun groupedActual(raw:String,repField:String,count:Int):List<Actual>? {
        val parsed=ImportMeasurements.grouped(raw,repField,count) ?: return null
        return parsed.map { m->m?.takeIf { it.isStrict }?.actual ?: return null }
    }
    fun groupedSlots(raw:String,repField:String,count:Int):List<Actual?>? =
        ImportMeasurements.grouped(raw,repField,count)?.map { it?.actual }?.takeIf { raw.isBlank() || it.any { a->a!=null } }

    /** Scalar shared weight is retained as raw source, not a completed set or parse failure. */
    fun sharedWeightOnly(e:PlanExercise):Boolean =
        e.sharedWeight!=null

    fun day(grid:Grid,day:DayPreview,week:WeekPreview,red:Set<Pair<Int,Int>> = emptySet(),
            historical:Map<Pair<Int,Int>,String> = emptyMap()):PlannedDay {
        if(week.legacy) return PlannedDay(day,week,LegacyPlanReader.exercises(grid,week,red))
        val current=exercises(grid,day,week,red,historical)
        val sorted=day.weeks.sortedBy { it.startColumn }
        val index=sorted.indexOfFirst { it.startColumn==week.startColumn }
        val prior=sorted.getOrNull(index-1)?.takeIf { it.number==week.number-1 &&
            sorted.count { w->w.number==week.number }==1 && sorted.count { w->w.number==it.number }==1 }
        return PlannedDay(day,week,current,prior?.let { exercises(grid,day,it,red,historical) }.orEmpty())
    }

    private fun exercises(g:Grid,day:DayPreview,w:WeekPreview,red:Set<Pair<Int,Int>>,
                          historical:Map<Pair<Int,Int>,String>):List<PlanExercise> {
        if(w.publication!=Publication.AVAILABLE) return emptyList()
        val anchor=(0 until g.width).firstOrNull { g.cell(day.headerRow,it).equals("Order",true) } ?: return emptyList()
        val end=(day.headerRow+2 until g.rows.size).firstOrNull { g.cell(it,anchor).equals("Order",true) } ?: g.rows.size
        val c=w.startColumn
        val nameRows=(day.headerRow+2 until end).filter { g.cell(it,anchor+1).isNotBlank() }
        return nameRows.mapNotNull { row ->
            if(row in g.hiddenRows) return@mapNotNull null
            val name=historical[row to c] ?: g.cell(row,anchor+1)
            val count=positiveInt(g.cell(row,c))?.takeIf { it<=50 }
            if(count==null) {
                // Warm-up-only rows are shown only when no week has a set prescription.
                val warm=day.weeks.none { positiveInt(g.cell(row,it.startColumn))!=null }
                if(warm && row in day.headerRow+2 until (w.visibleExerciseRows.firstOrNull() ?: row))
                    return@mapNotNull PlanExercise(name,row,0,Layout.GROUPED,emptyList(),raw=g.cell(row,c+2).takeIf { !g.ambiguousDate(row,c+2) && CompletionMarkers.isMarker(it) }.orEmpty(),notes=g.rows.getOrNull(row)?.getOrNull(c+5).orEmpty(),warmup=true)
                return@mapNotNull null
            }
            if(row !in w.visibleExerciseRows) return@mapNotNull null
            val nameMerge=g.merges.singleOrNull { it.firstRow==row && it.firstColumn==anchor+1 && it.lastColumn==anchor+2 && it.lastRow>row+1 }
            val countMerge=g.merges.singleOrNull { it.firstRow==row && it.firstColumn==c && it.lastColumn==c+1 && it.lastRow>row+1 }
            val nextName=nameRows.firstOrNull { it>row } ?: end
            val individual=nameMerge!=null || countMerge!=null
            val groupEnd=minOf(nameMerge?.lastRow ?: countMerge?.lastRow ?: row+1,nextName,end)
            val mergeMismatch=individual && (nameMerge==null || countMerge==null || nameMerge.lastRow!=countMerge.lastRow || groupEnd!=(nameMerge?.lastRow ?: groupEnd))
            fun film(r:Int)=(r to c+1) in red || (r to c+2) in red
            if(individual) {
                val rows=(row until groupEnd).filter { r -> r !in g.hiddenRows && (c+1..c+4).any { meaningful(g.cell(r,it)) } }
                val sets=rows.mapIndexed { i,r ->
                    val reps=g.cell(r,c+1); val raw=g.cell(r,c+2);val date=g.ambiguousDate(r,c+1)
                    val weightDate=g.ambiguousDate(r,c+2)
                    val coach=coachWeight(raw,weightDate)
                    val rpeDate=g.ambiguousDate(r,c+4)
                    val routed=route(coach,reps,g.cell(r,c+4),1,date,rpeDate,g.cell(r,c+3).isBlank(),
                        (r to c+4) in g.literalRpeTextCells && g.cell(r,c+3).isBlank())
                    val measurement=if(weightDate) raw.takeIf { it.isNotBlank() }?.let { ImportedMeasurement(it,weightDate=true) } else if(coach.isNotBlank()) routed.measured?.firstOrNull() else ImportMeasurements.individual(raw,if(date) null else positiveInt(reps))
                    PlanSet(i+1,r,routed.reps,g.cell(r,c+3),routed.rpe,raw,
                        measurement?.editableActual,
                        film(r),g.rows.getOrNull(r)?.getOrNull(c+5).orEmpty(),date,ambiguousKg=g.ambiguousDate(r,c+3),ambiguousRpe=g.ambiguousDate(r,c+4),
                        identityAmbiguousReps=(r to c+1) in g.dateCells,measurement=measurement,coachWeight=coach,resultOffset=routed.offset)
                }
                PlanExercise(name,row,count,Layout.INDIVIDUAL,sets,countMismatch=mergeMismatch || sets.size!=count)
            } else {
                val reps=g.cell(row,c+1);val raw=g.cell(row,c+2)
                val date=g.ambiguousDate(row,c+1)
                val weightDate=g.ambiguousDate(row,c+2)
                val coach=coachWeight(raw,weightDate)
                val routed=route(coach,reps,g.cell(row,c+4),count,date,g.ambiguousDate(row,c+4),g.cell(row,c+3).isBlank(),
                    (row to c+4) in g.literalRpeTextCells && g.cell(row,c+3).isBlank())
                val measured=if(weightDate) null else if(coach.isNotBlank()) routed.measured
                    else ImportMeasurements.grouped(raw,reps,count)
                val strict=measured!=null && measured.all { it?.isEditableStrict==true || it?.completionMarker==true }
                // Recorded Wdh slots are observations, not part of the immutable prescription identity.
                val sets=(1..count).map { i ->
                    PlanSet(i,row,routed.reps,g.cell(row,c+3),routed.rpe,"",
                        measured?.getOrNull(i-1)?.editableActual,film(row), "",date,ambiguousKg=g.ambiguousDate(row,c+3),ambiguousRpe=g.ambiguousDate(row,c+4),
                        identityAmbiguousReps=(row to c+1) in g.dateCells,measurement=measured?.getOrNull(i-1),coachWeight=coach,resultOffset=routed.offset)
                }
                PlanExercise(name,row,count,Layout.GROUPED,sets,
                    raw=if(raw.isNotBlank() && !strict) raw else "",
                    notes=g.rows.getOrNull(row)?.getOrNull(c+5).orEmpty())
            }
        }
    }
}
