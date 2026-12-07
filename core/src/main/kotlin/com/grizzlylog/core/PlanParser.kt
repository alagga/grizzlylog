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
    val identityAmbiguousReps:Boolean=ambiguousReps
) {
    val target:Prescription get() = Prescription(
        reps.takeUnless { ambiguousReps }?.let(PlanParser::positiveInt),
        kg.takeUnless { ambiguousKg }?.let(PlanParser::decimal)?.takeIf { it.signum()>=0 },
        rpe.takeUnless { ambiguousRpe }?.let(PlanParser::decimal)?.takeIf { it>=BigDecimal.ONE && it<=BigDecimal.TEN })
}
data class PlanExercise(
    val name:String,val row:Int,val count:Int,val layout:Layout,val sets:List<PlanSet>,
    val raw:String="",val countMismatch:Boolean=false,val notes:String="",val warmup:Boolean=false
)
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
        if(e.layout!=Layout.GROUPED || e.countMismatch || s.ambiguousReps || s.actual!=null || s.kg.isNotBlank()) return null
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
    private val full=Regex("^([0-9]+)\\s*[x×]\\s*($n)\\s*@\\s*($n|\\?)$")
    private val abbreviated=Regex("^([0-9]+)\\s*@\\s*($n|\\?)$")
    private val individual=Regex("^($n)\\s*@\\s*($n|\\?)$")
    private val groupToken=Regex("(?:[0-9]+\\s*[x×]\\s*)?$n\\s*@\\s*(?:$n|\\?)")
    private fun rpe(s:String)=s.takeUnless { it=="?" }?.let(::decimal)
    private fun actual(reps:Int?,kg:BigDecimal?,rpe:BigDecimal?):Actual? {
        if(reps==null || kg==null) return null
        return runCatching { Actual(reps,kg,rpe) }.getOrNull()
    }
    fun individualActual(raw:String,reps:Int?):Actual? {
        EntryCodec.decode(raw,reps,Layout.INDIVIDUAL)?.let { return it }
        // A bounded RPE range or question mark suffix preserves reps/weight, not an invented RPE.
        val uncertain=Regex("^(?:([0-9]+)\\s*[x×]\\s*)?($n)\\s*@\\s*(?:$n\\s*[-–/]\\s*$n|$n\\?)$").matchEntire(raw.trim())
        if(uncertain!=null) return actual(uncertain.groupValues[1].toIntOrNull() ?: reps,decimal(uncertain.groupValues[2]),null)
        return actual(reps,decimal(raw),null)
    }
    /** Entire input must be understood. Explicit kg establishes context only inside this cell. */
    fun groupedActual(raw:String,repField:String,count:Int):List<Actual>? {
        if(raw.isBlank()) return emptyList()
        val scalar=decimal(raw)
        if(scalar!=null) {
            val tokens=repField.trim().split(Regex("[;\\s]+")).filter { it.isNotBlank() }
            if(tokens.isNotEmpty() && tokens.all { abbreviated.matches(it) }) {
                return tokens.map { token ->
                    val m=abbreviated.matchEntire(token)!!
                    actual(m.groupValues[1].toIntOrNull(),scalar,rpe(m.groupValues[2])) ?: return null
                }.takeIf { it.size<=count }
            }
            // One common weight without explicit performed reps is not a recorded set.
            return null
        }
        val matches=groupToken.findAll(raw).toList()
        if(matches.isEmpty()) return null
        var end=0
        var lastKg:BigDecimal?=null
        val result=mutableListOf<Actual>()
        for(m in matches) {
            val separator=raw.substring(end,m.range.first)
            if(separator.any { !it.isWhitespace() && it!=';' }) return null
            val explicit=full.matchEntire(m.value)
            val a=if(explicit!=null) {
                lastKg=decimal(explicit.groupValues[2])
                actual(explicit.groupValues[1].toIntOrNull(),lastKg,rpe(explicit.groupValues[3]))
            } else {
                val ab=abbreviated.matchEntire(m.value) ?: return null
                actual(ab.groupValues[1].toIntOrNull(),lastKg,rpe(ab.groupValues[2]))
            } ?: return null
            result.add(a)
            end=m.range.last+1
        }
        if(raw.substring(end).any { !it.isWhitespace() && it!=';' }) return null
        return result.takeIf { it.size<=count }
    }

    /** Positional, partial decode only when semicolons/newlines explicitly delimit sets.
     * Preserve raw text and never shift a later valid set over an ambiguous earlier set. */
    fun groupedSlots(raw:String,repField:String,count:Int):List<Actual?>? {
        groupedActual(raw,repField,count)?.let { return it }
        val scalar=decimal(raw)
        val source=if(scalar!=null) repField.trim() else raw.trim()
        val rpeToken="(?:$n\\s*[-–/]\\s*$n|$n\\?|\\?|$n)"
        val token=Regex("(?:(?:(?:$n|\\?)\\s*)?[x×]\\s*)?$n\\s*@\\s*$rpeToken|\\?")
        // A trailing parenthesized extra-rep annotation is not a new set or a change
        // to the known performed reps. Keep the original raw cell for review.
        val extra=Regex("\\s*\\(\\s*\\+\\s*$n\\s*\\)$")
        val input=source.replace(extra,"").trim()
        val chunks=if(input.contains(';') || input.contains('\n')) input.split(Regex("[;\\n]")).map { it.trim() }
        else {
            val found=token.findAll(input).toList()
            var end=0
            for(m in found) {
                val gap=input.substring(end,m.range.first)
                if(gap.any { !it.isWhitespace() } || (end>0 && gap.isEmpty())) return null
                end=m.range.last+1
            }
            if(input.substring(end).any { !it.isWhitespace() }) return null
            found.map { it.value }
        }
        if(chunks.size !in 1..count) return null
        val explicit=Regex("^($n|\\?)?\\s*[x×]\\s*($n)\\s*@\\s*($rpeToken)$")
        val short=Regex("^($n)\\s*@\\s*($rpeToken)$")
        var kg=scalar
        fun knownRpe(s:String)=rpe(s)?.takeIf { it>=BigDecimal.ONE && it<=BigDecimal.TEN }
        return chunks.map { piece->
            val m=explicit.matchEntire(piece)
            if(m!=null && scalar==null) {
                // Fractional repetitions are not rounded. The explicit weight still establishes
                // context for a following abbreviated, otherwise fully understood set.
                kg=decimal(m.groupValues[2])
                actual(positiveInt(m.groupValues[1]),kg,knownRpe(m.groupValues[3]))
            } else {
                val ab=short.matchEntire(piece)
                if(ab!=null) actual(positiveInt(ab.groupValues[1]),kg,knownRpe(ab.groupValues[2]))
                else { kg=null;null }
            }
        }.takeIf { it.any { a->a!=null } }
    }

    /** Scalar shared weight is retained as raw source, not a completed set or parse failure. */
    fun sharedWeightOnly(e:PlanExercise):Boolean =
        e.layout==Layout.GROUPED && e.raw.isNotBlank() &&
            decimal(e.raw)?.signum()?.let { it>=0 }==true && e.sets.all { it.actual==null }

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
                    return@mapNotNull PlanExercise(name,row,0,Layout.GROUPED,emptyList(),notes=g.cell(row,c+5),warmup=true)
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
                    PlanSet(i+1,r,reps,g.cell(r,c+3),g.cell(r,c+4),raw,
                        if(g.ambiguousDate(r,c+2)) null else individualActual(raw,if(date) null else positiveInt(reps)),
                        film(r),g.cell(r,c+5),date,ambiguousKg=g.ambiguousDate(r,c+3),ambiguousRpe=g.ambiguousDate(r,c+4),
                        identityAmbiguousReps=(r to c+1) in g.dateCells)
                }
                PlanExercise(name,row,count,Layout.INDIVIDUAL,sets,countMismatch=mergeMismatch || sets.size!=count)
            } else {
                val reps=g.cell(row,c+1);val raw=g.cell(row,c+2)
                val date=g.ambiguousDate(row,c+1)
                val parsed=if(g.ambiguousDate(row,c+2)) null else groupedSlots(raw,reps,count)
                val strict=if(g.ambiguousDate(row,c+2)) null else groupedActual(raw,reps,count)
                val legacyReps=decimal(raw)!=null && abbreviated.containsMatchIn(reps.substringBefore(' '))
                val sets=(1..count).map { i ->
                    PlanSet(i,row,if(legacyReps) "" else reps,g.cell(row,c+3),g.cell(row,c+4),"",
                        parsed?.getOrNull(i-1),film(row), "",date || legacyReps,ambiguousKg=g.ambiguousDate(row,c+3),ambiguousRpe=g.ambiguousDate(row,c+4),
                        identityAmbiguousReps=(row to c+1) in g.dateCells || legacyReps)
                }
                PlanExercise(name,row,count,Layout.GROUPED,sets,
                    raw=if(raw.isNotBlank() && strict==null) raw else "",
                    notes=g.cell(row,c+5))
            }
        }
    }
}
