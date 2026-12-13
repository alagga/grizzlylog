package com.grizzlylog.core

import java.math.BigDecimal
import java.time.LocalDate

enum class StatsCategory { MAIN, VARIANT, ACCESSORY }
enum class StatsMetric { LOAD, VOLUME, RPE, E1RM }
data class StatsMoment(val id:String,val block:String,val week:String,val day:String,
    val weekNumber:Int?,val dayNumber:Int?,val weekColumn:Int?=null,val date:LocalDate?=null,val estimatedDate:Boolean=false) {
    val blockNumber:Int?=PlanSelection.number(block)
    val label:String get()=block+" · "+week+" · "+day
    val weekLabel:String get()=block+" · "+week
    fun axisLabel(weekly:Boolean):String? {
        val b=blockNumber ?: return null
        val w=weekNumber ?: return null
        return if(weekly) "$b/$w" else dayNumber?.let { "$b/$w/$it" }
    }
}
data class StatsSet(val id:String,val name:String,val moment:StatsMoment,
    val reps:Double?,val kg:Double?,val rpe:Double?,val clean:Boolean,
    val timed:Boolean=false,val comparable:Boolean=true)
data class StatsSession(val moment:StatsMoment,val rpe:Double)
data class StatsDataset(val sets:List<StatsSet> = emptyList(),val sessions:List<StatsSession> = emptyList(),
    val blocks:Set<String> = emptySet(),val excluded:Int=0,val blockDates:Map<String,StatsBlockDate> = emptyMap()) {
    fun plus(other:StatsDataset)=StatsDataset(sets+other.sets,sessions+other.sessions,blocks+other.blocks,excluded+other.excluded,blockDates+other.blockDates)
    fun onlyBlocks(keep:Set<String>)=copy(sets=sets.filter { it.moment.block in keep },
        sessions=sessions.filter { it.moment.block in keep },blocks=blocks.intersect(keep),blockDates=blockDates.filterKeys { it in keep })
    fun withPlanDates():StatsDataset {
        val starts=StatsBlockTimeline.resolve(blockDates)
        fun dated(m:StatsMoment):StatsMoment {
            if(m.date!=null) return m
            val start=starts[m.block] ?: return m
            val week=m.weekNumber?.takeIf { it in 1..520 } ?: return m
            val date=start.plusWeeks((week-1).toLong())
            return if(date.year in 1900..2200) m.copy(date=date,estimatedDate=true) else m
        }
        return copy(sets=sets.map { it.copy(moment=dated(it.moment)) },sessions=sessions.map { it.copy(moment=dated(it.moment)) })
    }
}
data class StatsPoint(val label:String,val value:Double?,val known:Int,val recorded:Int,val breakBefore:Boolean=false,val axisLabel:String?=null,
    val block:String?=null,val weekNumber:Int?=null,val date:LocalDate?=null,val estimatedDate:Boolean=false)
data class ExerciseStats(val key:String,val name:String,val family:LiftFamily?,val category:StatsCategory,
    val sets:List<StatsSet>)
object TrainingStatistics {
    private val order=compareBy<StatsMoment>({it.blockNumber ?: Int.MIN_VALUE},{it.block},{it.weekNumber ?: Int.MIN_VALUE},
        {it.weekColumn ?: Int.MIN_VALUE},{it.dayNumber ?: Int.MIN_VALUE},{it.day},{it.id})
    // Exact history identities only. Explicit technique variants remain separate,
    // even when a family is useful for categorizing the list.
    fun category(name:String):StatsCategory {
        val key=ExerciseNames.historyKey(name)
        return if(key in setOf("squat","bench press","deadlift")) StatsCategory.MAIN
        else if(ImportPolicy.family(name)!=null) StatsCategory.VARIANT else StatsCategory.ACCESSORY
    }
    fun exercises(data:StatsDataset):List<ExerciseStats> = data.sets.groupBy { ExerciseNames.historyKey(it.name) }
        .map { (key,sets)->
            val name=sets.map { ExerciseNames.presentation(it.name).title }.minBy { it.length }
            ExerciseStats(key,name,ImportPolicy.family(sets.first().name),category(sets.first().name),sets)
        }.sortedWith(compareBy<ExerciseStats>({it.category.ordinal},{it.family?.ordinal ?: 99},{it.name.lowercase()}))
    fun scalar(raw:String):Double?=PlanParser.decimal(raw)?.toDouble()?.takeIf { it.isFinite() && it in 0.0..10.0 }
    fun local(id:String,name:String,moment:StatsMoment,a:Actual)=StatsSet(id,name,moment,
        a.reps+(if(a.half) .5 else 0.0),a.kg.toDouble(),a.rpe?.toDouble(),a.recordEligible)
    fun imported(id:String,name:String,moment:StatsMoment,a:Actual?,m:ImportedMeasurement?):StatsSet? {
        if(m==null) return a?.let { local(id,name,moment,it) }
        if(!m.hasKnownValues || (m.completionMarker && !m.hasKnownValues)) return null
        fun num(n:BigDecimal?)=n?.toDouble()?.takeIf { it.isFinite() }
        return StatsSet(id,name,moment,num(m.reps).takeUnless { m.repsDate },
            num(m.kg).takeUnless { m.weightDate },num(m.rpe).takeUnless { m.rpeDate || m.rpeRange!=null },
            m.recordEligible,m.durationLoad,m.annotation.isBlank())
    }
    // RPE-adjusted Epley, limited to clean, positive, <=10 effective reps
    // and recorded RPE 6–10. No fallback mixing another formula or target reps.
    fun e1rm(s:StatsSet):Double? {
        val k=s.kg ?: return null;val r=s.reps ?: return null;val p=s.rpe ?: return null
        if(!s.clean || !s.comparable || s.timed || k<=0 || r<1 || p !in 6.0..10.0 || r%1.0!=0.0 ||
            ExerciseNames.bodyweightExercise(s.name)) return null
        val effective=r+(10-p)
        if(effective>10) return null
        return if(effective==1.0) k else k*(1+effective/30)
    }
    private fun contribution(s:StatsSet,metric:StatsMetric):Double? {
        if(!s.comparable) return null
        val k=s.kg?.takeIf { it.isFinite() && it>=0 }
        val r=s.reps?.takeIf { it.isFinite() && it>=0 }
        return when(metric) {
            StatsMetric.LOAD -> k?.takeIf { (r!=null && r>0) || (r==null && s.rpe!=null && !s.timed) }
            StatsMetric.VOLUME -> if(r!=null && k!=null && !s.timed) r*k else null
            StatsMetric.RPE -> s.rpe?.takeIf { it.isFinite() && it in 0.0..10.0 }
            StatsMetric.E1RM -> e1rm(s)
        }
    }
    private fun discontinuity(previous:StatsMoment?,current:StatsMoment):Boolean {
        if(previous==null) return true
        if(previous.block!=current.block) return previous.blockNumber==null || current.blockNumber==null ||
            current.blockNumber!! - previous.blockNumber!! != 1
        val a=previous.weekNumber;val b=current.weekNumber
        return a==null || b==null || b-a>1 || b<a
    }
    fun points(sets:List<StatsSet>,metric:StatsMetric,weekly:Boolean=false):List<StatsPoint> {
        val grouped=sets.groupBy { if(weekly) listOf(it.moment.block,it.moment.weekNumber?.toString() ?: it.moment.week).joinToString("|") else it.moment.id }
            .values.sortedWith { a,b->order.compare(a.first().moment,b.first().moment) }
        var previous:StatsMoment?=null
        return grouped.map { group->
            val moment=group.first().moment
            val values=group.mapNotNull { contribution(it,metric) }
            val value=if(values.isEmpty()) null else when(metric) {
                StatsMetric.LOAD,StatsMetric.E1RM -> values.maxOrNull()
                StatsMetric.VOLUME -> values.sum()
                StatsMetric.RPE -> values.average()
            }
            // A weekly aggregate gets a real representative date only when
            // all contributing sessions are dated; never place undated work in a calendar month.
            val dates=group.map { it.moment.date }
            val date=if(dates.all { it!=null }) dates.filterNotNull().minOrNull() else null
            StatsPoint(if(weekly) moment.weekLabel else moment.label,value,values.size,group.size,discontinuity(previous,moment),moment.axisLabel(weekly),
                moment.block,moment.weekNumber,date,date!=null && group.any { it.moment.estimatedDate }).also { previous=moment }
        }
    }
    fun sessionPoints(sessions:List<StatsSession>):List<StatsPoint> {
        var previous:StatsMoment?=null
        return sessions.distinctBy { it.moment.id }.sortedWith { a,b->order.compare(a.moment,b.moment) }.map {
            StatsPoint(it.moment.label,it.rpe,1,1,discontinuity(previous,it.moment),it.moment.axisLabel(false),
                it.moment.block,it.moment.weekNumber,it.moment.date,it.moment.estimatedDate).also { _->previous=it.moment }
        }
    }
    /** Current source wins for overlapping block numbers. Other overlapping or
     * unnumbered blocks are only available in their individual source view. */
    fun combined(current:StatsDataset,archives:List<StatsDataset>):Pair<StatsDataset,Int> {
        val currentNumbers=current.blocks.mapNotNull(PlanSelection::number).toSet()
        val counts=archives.flatMap { it.blocks }.mapNotNull(PlanSelection::number).groupingBy { it }.eachCount()
        var data=current;var skipped=0
        for(a in archives) {
            val keep=a.blocks.filter { b->PlanSelection.number(b)?.let { it !in currentNumbers && counts[it]==1 }==true }.toSet()
            skipped+=a.blocks.size-keep.size
            data=data.plus(a.onlyBlocks(keep))
        }
        return data to skipped
    }
}
