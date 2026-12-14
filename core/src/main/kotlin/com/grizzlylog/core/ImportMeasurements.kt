package com.grizzlylog.core

import java.math.BigDecimal

/** Exact read-only source evidence, separate from editable integer Actual. */
data class ImportedMeasurement(
    val raw:String,val repsText:String="",val weightText:String="",val rpeText:String="",
    val reps:BigDecimal?=null,val kg:BigDecimal?=null,val rpe:BigDecimal?=null,
    val rpeRange:NumericInterval?=null,val annotation:String="",val repsFromPrescription:Boolean=false,
    val repsDate:Boolean=false,val weightDate:Boolean=false,val rpeDate:Boolean=false,
    val durationLoad:Boolean=false,val rpeSides:NumericInterval?=null
) {
    val actual:Actual? get() {
        val n=reps?.let { runCatching { it.intValueExact() }.getOrNull() }
        val w=kg
        return if(n!=null && n in 0..1000 && w!=null && w.signum()>=0) Actual(n,w,rpe,rough=repsText.trim().endsWith("~")) else null
    }
    /** Modern explicit half-rep entries are editable, historical partial evidence
     * remains separate from the conservative integer-only actual projection. */
    val editableActual:Actual? get() {
        actual?.let { return it }
        val n=RepNotation.parse(repsText) ?: return null
        val w=kg ?: return null
        if(!n.half || repsDate || weightDate || reps==null || w.signum()<0 || durationLoad) return null
        return Actual(n.whole,w,rpe,n.half,n.rough)
    }
    val hasKnownValues:Boolean get()=reps!=null || kg!=null || rpe!=null || rpeRange!=null || rpeSides!=null
    val recordEligible:Boolean get()=actual?.recordEligible==true && annotation.isBlank()
    val completionMarker:Boolean get()=(!repsDate && CompletionMarkers.isMarker(repsText)) || (!weightDate && CompletionMarkers.isMarker(weightText)) || (!rpeDate && CompletionMarkers.isMarker(rpeText)) || (!repsDate && !weightDate && !rpeDate && CompletionMarkers.isMarker(raw))
    val fractional:Boolean get()=reps?.stripTrailingZeros()?.scale()?.let { it>0 }==true
    val recognizedNotation:Boolean get()=completionMarker || hasKnownValues || listOf(repsText,weightText,rpeText).any { it.contains('?') } || raw.trim()=="?"
    private val explicitWithoutRpe:Boolean get()=rpeText.isBlank() && !repsFromPrescription &&
        (raw.contains('x') || raw.contains('×')) && repsText.isNotBlank() && weightText.isNotBlank()
    val isStrict:Boolean get()=actual!=null && annotation.isBlank() && rpeSides==null && (rpe!=null || rpeText=="?" || explicitWithoutRpe)
    val isEditableStrict:Boolean get()=editableActual!=null && annotation.isBlank() && rpeSides==null && (rpe!=null || rpeText=="?" || explicitWithoutRpe)
    fun display():String {
        if(completionMarker && !hasKnownValues) return "✓"
        if(durationLoad) return weightText.ifBlank { "?" }+" kg"+(if(rpeText.isNotBlank()) " @ "+rpeText else "")
        if(repsText.isBlank() && weightText.isBlank() && rpeText.isBlank()) return raw
        val values=repsText.takeUnless(CompletionMarkers::isMarker).orEmpty().ifBlank { "?" }+" × "+weightText.takeUnless(CompletionMarkers::isMarker).orEmpty().ifBlank { "?" }+" @ "+rpeText.takeUnless(CompletionMarkers::isMarker).orEmpty().ifBlank { "?" }
        if(completionMarker) return values+" · ✓"

        return if(annotation.isBlank()) values else values+" "+annotation
    }
}

data class NumericInterval(val first:BigDecimal,val last:BigDecimal) {
    val low:BigDecimal get()=minOf(first,last)
    val high:BigDecimal get()=maxOf(first,last)
    companion object {
        private val pattern=Regex("^([0-9]+(?:[.,][0-9]+)?)\\s*[-–/]\\s*([0-9]+(?:[.,][0-9]+)?)$")
        fun parse(text:String,min:BigDecimal,max:BigDecimal):NumericInterval? {
            val m=pattern.matchEntire(text.trim()) ?: return null
            val a=PlanParser.decimal(m.groupValues[1]) ?: return null
            val b=PlanParser.decimal(m.groupValues[2]) ?: return null
            return if(a in min..max && b in min..max) NumericInterval(a,b) else null
        }
    }
}

object ImportMeasurements {
    private val n="[0-9]+(?:[.,][0-9]+)?"
    private val repToken="(?:[0-9]+(?:,5){2}|$n(?:\\s*[-–/]\\s*$n|\\([.,]5\\)|[~?])?|\\?)"
    private val weightToken="(?:[-+]?(?:[0-9]+[.,](?![0-9])|$n)\\?*|\\?)"
    private val rpeToken="(?:$n(?:\\s*[-–/]\\s*$n)?\\?*|\\?)"
    private val explicit=Regex("^($repToken)?\\s*[x×]\\s*($weightToken)(?:\\s*@\\s*($rpeToken))?$")
    private val short=Regex("^($repToken)\\s*@\\s*($rpeToken)$")
    private val individual=Regex("^($weightToken)?\\s*@\\s*($rpeToken)$")
    private val token=Regex("(?:(?:$repToken\\s*)?[x×]\\s*$weightToken(?:\\s*@\\s*$rpeToken)?|$repToken\\s*@\\s*$rpeToken|@\\s*$rpeToken|\\?)(?=\\s|$|\\()")
    private val bareRpe=Regex("^$n$")
    private val bareRpeToken=Regex("$n(?=\\s|$|\\()")
    /** Strict literal score only, never a range, question, formula or exponent. */
    fun rpeScalar(raw:String):BigDecimal?=raw.takeIf { bareRpe.matches(it) }?.let(PlanParser::decimal)
        ?.takeIf { it in BigDecimal.ZERO..BigDecimal.TEN }
    private val annotation=Regex("\\s*\\([^()]*\\)")
    private val unknownToken=Regex("\\S+")
    private val repeatedHalf=Regex("^([0-9]+),5,5$")
    private val danglingDecimal=Regex("^([-+]?[0-9]+)[.,]$")
    private fun performedReps(raw:String):BigDecimal? {
        val text=raw.trim().removeSuffix("~").trim()
        return PlanParser.decimal(repeatedHalf.matchEntire(text)?.let { it.groupValues[1]+",5" } ?: text)
    }
    private fun performedWeight(raw:String):BigDecimal? {
        val text=raw.trim()
        return PlanParser.decimal(danglingDecimal.matchEntire(text)?.groupValues?.get(1) ?: text)
    }
    private val doubleAt=Regex("^([0-9]{1,3})\\s*@\\s*([0-9]+(?:[.,][0-9]+)?)\\s*@\\s*([0-9]+(?:[.,][0-9]+)?)$")
    /** A suggestion, never a silently accepted measurement. Only a complete, plausible triple. */
    fun correctionHint(raw:String):String? {
        val m=doubleAt.matchEntire(raw.trim()) ?: return null
        val reps=m.groupValues[1].toIntOrNull() ?: return null
        val weight=PlanParser.decimal(m.groupValues[2]) ?: return null
        val rpe=PlanParser.decimal(m.groupValues[3]) ?: return null
        if(reps !in 0..1000 || weight !in BigDecimal.ZERO..BigDecimal("2000") || rpe !in BigDecimal.ZERO..BigDecimal.TEN) return null
        return m.groupValues[1]+"x"+m.groupValues[2]+"@"+m.groupValues[3]
    }
    private val excluded=setOf("","/","-","–","x","off","entfällt")
    private val duration=Regex("^($n)\\s*(?:sek\\.?|sekunden|s|sec(?:onds?)?)$",RegexOption.IGNORE_CASE)
    fun durationSeconds(text:String):BigDecimal?=duration.matchEntire(text.trim())?.groupValues?.get(1)?.let(PlanParser::decimal)?.takeIf { it>BigDecimal.ZERO && it<=BigDecimal("3600") }
    fun meaningful(s:String)=s.trim().lowercase(java.util.Locale.ROOT) !in excluded
    private fun measured(raw:String,reps:String,weight:String,rpe:String,
                         repDate:Boolean=false,kgDate:Boolean=false,rpeDate:Boolean=false,
                         note:String="",inferred:Boolean=false):ImportedMeasurement =
        ImportedMeasurement(raw,reps,weight,rpe,
            reps.takeUnless { repDate }?.let(::performedReps)?.takeIf { it>=BigDecimal.ZERO && it<=BigDecimal("1000") },
            weight.takeUnless { kgDate }?.let(::performedWeight),
            rpe.takeUnless { rpeDate }?.let { text->
                PlanParser.decimal(text)?.takeIf { it in BigDecimal.ZERO..BigDecimal.TEN }
                    ?: text.takeIf { it.contains('/') }?.let { NumericInterval.parse(it,BigDecimal.ZERO,BigDecimal.TEN) }
                        ?.let { (it.first+it.last).divide(BigDecimal("2")) }
            },
            rpe.takeUnless { rpeDate || it.contains('/') }?.let { NumericInterval.parse(it,BigDecimal.ZERO,BigDecimal.TEN) },note,inferred,repDate,kgDate,rpeDate,
            rpeSides=rpe.takeUnless { rpeDate || !it.contains('/') }?.let { NumericInterval.parse(it,BigDecimal.ZERO,BigDecimal.TEN) })
    fun legacy(reps:String,kg:String,rpe:String,repDate:Boolean=false,kgDate:Boolean=false,rpeDate:Boolean=false):ImportedMeasurement? {
        if(listOf(reps,kg,rpe).none(::meaningful)) return null
        return measured(listOf(reps,kg,rpe).joinToString(" | "),reps,kg,rpe,repDate,kgDate,rpeDate)
    }
    fun individual(raw:String,prescribed:Int?):ImportedMeasurement? {
        val t=raw.trim().replace(Regex("(?<=\\d)\\s+\\?$"),"?")
        if(!meaningful(t)) return null
        if(CompletionMarkers.isMarker(t)) return measured(t,"",t,"")
        CompletionMarkers.compact(t)?.let { fields->return measured(t,fields.first,fields.second,fields.third) }
        explicit.matchEntire(t)?.takeIf { it.groupValues[1].isNotBlank() || it.groupValues[3].isNotBlank() }
            ?.let { m->return measured(raw.trim(),m.groupValues[1],m.groupValues[2],m.groupValues[3]) }
        individual.matchEntire(t)?.let { m->
            return measured(raw.trim(),prescribed?.toString().orEmpty(),m.groupValues[1],m.groupValues[2],inferred=prescribed!=null)
        }
        if(PlanParser.decimal(t)!=null) return measured(t,prescribed?.toString().orEmpty(),t,"",inferred=prescribed!=null)
        return ImportedMeasurement(raw.trim())
    }
    private data class Part(val raw:String,val body:String,val note:String="")
    /** Explicit empty slots keep positions; unknown slots reset shared load.
     * Each delimited segment may itself contain a whitespace-separated sequence. */
    private fun tokens(input:String,scalarRpe:Boolean=false):List<Part>? {
        if(input.contains(';') || input.contains('\n')) return input.split(';','\n').flatMap { raw->
            val t=raw.trim()
            if(t.isBlank()) listOf(Part("",""))
            else whitespaceTokens(t,scalarRpe) ?: listOf(Part(t,t))
        }
        return whitespaceTokens(input,scalarRpe)
    }
    private fun whitespaceTokens(input:String,scalarRpe:Boolean=false):List<Part>? {
        val out=mutableListOf<Part>()
        var i=0
        while(i<input.length) {
            while(i<input.length && input[i].isWhitespace()) i++
            if(i==input.length) break
            val start=i
            val marker=CompletionMarkers.token.matchAt(input,i)
            if(marker!=null) { out.add(Part(marker.value,marker.value));i=marker.range.last+1;continue }
            val m=token.matchAt(input,i) ?: if(scalarRpe) bareRpeToken.matchAt(input,i) else null
            if(m==null) {
                val u=unknownToken.matchAt(input,i) ?: return null
                if('@' !in u.value) return null
                out.add(Part(u.value,u.value));i=u.range.last+1
            } else {
                i=m.range.last+1
                val note=annotation.matchAt(input,i)
                if(note!=null) i=note.range.last+1
                if(i<input.length && !input[i].isWhitespace()) return null
                var comment=note?.value?.trim().orEmpty()
                val tail=input.substring(i).trim()
                // A clearly delimited terminal annotation is not an extra set.
                if(tail.startsWith("- ") && '@' !in tail && ';' !in tail && CompletionMarkers.CHECK !in tail && tail.split(Regex("\\s+")).none(CompletionMarkers::isMarker)) {
                    comment=listOf(comment,tail).filter { it.isNotBlank() }.joinToString(" ")
                    i=input.length
                }
                out.add(Part(input.substring(start,i),m.value,comment))
            }
        }
        return out
    }
    /** For an explicitly timed prescription, bare numbers in Ist-Kg are loads,
     * and kg@RPE is not reps@RPE. Never assume the prescribed time was performed. */
    private fun timedGroup(raw:String,count:Int):List<ImportedMeasurement?>? {
        if(PlanParser.decimal(raw)!=null) return null // one shared load, not a series
        val parts=raw.trim().split(';','\n').flatMap { segment->
            if(segment.isBlank()) listOf("") else segment.trim().split(Regex("\\s+"))
        }
        if(parts.size !in 1..count) return null
        return parts.map { part->
            if(part.isBlank() || CompletionMarkers.isGap(part)) return@map null
            if(CompletionMarkers.isMarker(part)) return@map measured(part,"",part,"").copy(durationLoad=true)
            CompletionMarkers.compact(part)?.let { fields->return@map measured(part,fields.first,fields.second,fields.third).copy(durationLoad=true) }
            val n=PlanParser.decimal(part)
            if(n!=null) measured(part,"",part,"").copy(durationLoad=true)
            else {
                val m=individual.matchEntire(part) ?: return null
                measured(part,"",m.groupValues[1],m.groupValues[2]).copy(durationLoad=true)
            }
        }
    }
    /** Result in a free Wdh/RPE cell alongside an immutable scalar coach load.
     * Each short reps@RPE token uses that load, never the preceding slot's deviation. */
    fun fixedWeightResults(raw:String,weight:String,count:Int,allowShort:Boolean,
                           prescribedReps:Int?=null,literalScalar:Boolean=false):List<ImportedMeasurement?>? {
        if(raw.isBlank() || PlanParser.decimal(weight)==null) return null
        val scalarAllowed=!allowShort && prescribedReps!=null
        val parts=tokens(raw.trim(),scalarAllowed) ?: return null
        if(parts.size !in 1..count) return null
        // A single numeric RPE may be a coach target. Only a verified literal
        // text score in an individual slot or a full positional series qualifies.
        val bare=parts.any { rpeScalar(it.body)!=null }
        if(bare && (!scalarAllowed || (count==1 && !literalScalar) || (count>1 && parts.size!=count))) return null
        val out=parts.map { p->
            val e=explicit.matchEntire(p.body)
            val s=short.matchEntire(p.body)
            when {
                CompletionMarkers.isGap(p.body) -> null
                CompletionMarkers.isMarker(p.body) -> measured(p.raw,"",p.body,"")
                e!=null && e.groupValues[1].isNotBlank() -> measured(p.raw,e.groupValues[1],e.groupValues[2],e.groupValues[3],note=p.note)
                allowShort && s!=null -> measured(p.raw,s.groupValues[1],weight,s.groupValues[2],note=p.note)
                scalarAllowed && rpeScalar(p.body)!=null -> measured(p.raw,prescribedReps.toString(),weight,p.body,note=p.note,inferred=true)
                else -> return null
            }
        }
        return out.takeIf { it.any { m->m!=null } }
    }
    fun grouped(raw:String,repField:String,count:Int):List<ImportedMeasurement?>? {
        if(raw.isBlank()) return emptyList()
        if(durationSeconds(repField)!=null) return timedGroup(raw,count)
        val scalar=PlanParser.decimal(raw)
        val input=if(scalar!=null) repField.trim() else raw.trim()
        if(scalar!=null && !input.contains('@')) return null
        val parts=tokens(input) ?: return null
        if(parts.size !in 1..count) return null
        var context=if(scalar!=null) raw.trim() else ""
        return parts.map { p->
            val e=explicit.matchEntire(p.body)
            val s=short.matchEntire(p.body)
            when {
                CompletionMarkers.isMarker(p.body) -> { context="";measured(p.raw,"",p.body,"") }
                CompletionMarkers.isGap(p.body) -> { context="";null }
                CompletionMarkers.compact(p.body)!=null -> { context="";val (r,k,rpe)=requireNotNull(CompletionMarkers.compact(p.body));measured(p.raw,r,k,rpe,note=p.note) }
                e!=null && scalar==null && (e.groupValues[1].isNotBlank() || e.groupValues[3].isNotBlank()) -> {
                    context=e.groupValues[2].takeIf { performedWeight(it)!=null }.orEmpty()
                    measured(p.raw,e.groupValues[1],e.groupValues[2],e.groupValues[3],note=p.note)
                }
                s!=null -> measured(p.raw,s.groupValues[1],context,s.groupValues[2],note=p.note)
                p.body.startsWith("@") && individual.matches(p.body) -> {
                    context="" // No known reps or load; do not borrow from preceding slots.
                    measured(p.raw,"","",individual.matchEntire(p.body)!!.groupValues[2],note=p.note)
                }
                else -> { context="";p.raw.takeIf(::meaningful)?.let { ImportedMeasurement(it) } }
            }
        }
    }
}
