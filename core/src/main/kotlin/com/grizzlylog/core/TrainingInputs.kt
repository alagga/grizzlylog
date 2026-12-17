package com.grizzlylog.core

import java.math.BigDecimal

/** Suggestions are editable initial values, not recorded performance. */
object TrainingInputs {
    private val number=Regex("[0-9]{1,6}(?:[.,][0-9]{1,4})?")
    private fun numeric(s:String)=s.trim().takeIf { number.matches(it) }?.let(PlanParser::decimal)
    fun defaultRpe(actual:Actual?,target:Prescription):BigDecimal? =
        if(actual!=null) actual.rpe else target.rpe
    fun stepRpe(raw:String,direction:Int,target:BigDecimal?):String {
        require(direction==1 || direction==-1)
        val current=numeric(raw)?.takeIf { it>=BigDecimal.ZERO && it<=BigDecimal.TEN }
        val value=if(current==null) target ?: BigDecimal("8")
            else current.add(BigDecimal("0.5").multiply(BigDecimal(direction)))
        return value.coerceIn(BigDecimal.ZERO,BigDecimal.TEN).stripTrailingZeros().toPlainString().replace('.',',')
    }
    fun actual(reps:String,kg:String,rpe:String):Actual? {
        val n=RepNotation.parse(reps) ?: return null
        if(n.half && n.rough) return null // legacy evidence is readable, not a new input state
        val weight=if(kg.equals("BW",true)) BigDecimal.ZERO else numeric(kg)?.takeIf { it>=BigDecimal.ZERO && it<=BigDecimal("2000") } ?: return null
        val intensity=if(rpe.isBlank()) null else (numeric(rpe) ?: return null)
        return runCatching { Actual(n.whole,weight,intensity,n.half,n.rough) }.getOrNull()
    }
    val rpeChoices:List<String> = (0..20).map { if(it%2==0) (it/2).toString() else (it/2).toString()+",5" }
    fun repsChoices(current:String):List<String> = (0..maxOf(50,RepNotation.parse(current)?.whole ?: 0)).map(Int::toString)
    /** Scroll to a numeric prescription, or the midpoint of an explicit range.
     * Text/unknown prescriptions fall back to the current editor value. Never change selection. */
    fun pickerStartIndex(choices:List<String>,target:String,current:String,previous:String="",reps:Boolean=false):Int {
        val range=NumericInterval.parse(target,BigDecimal.ZERO,BigDecimal("1000"))
        val middle=range?.let { it.low.add(it.high).divide(BigDecimal("2")) }
        val anchor=(if(reps) middle else null) ?: numeric(previous) ?: numeric(target) ?: middle ?: numeric(current) ?: return 0
        return choices.indices.mapNotNull { i->numeric(choices[i])?.let { n->i to n.subtract(anchor).abs() } }
            .minByOrNull { it.second }?.first ?: 0
    }
    fun notes(current:List<String>,previous:List<String>,sameExercise:Boolean):Pair<List<String>,List<String>> {
        fun key(v:String)=v.trim().replace(Regex("\\s+")," ")
        val now=current.filter { it.isNotBlank() }.distinctBy(::key)
        val before=if(sameExercise) previous.filter { it.isNotBlank() }.distinctBy(::key).filter { v->now.none { key(it)==key(v) } } else emptyList()
        return now to before
    }
}
