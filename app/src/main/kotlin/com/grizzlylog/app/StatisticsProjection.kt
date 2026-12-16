package com.grizzlylog.app

import com.grizzlylog.core.*

/** Scope source identities before aggregating. No remote request, no source changes. */
object StatisticsProjection {
    fun build(sessions:List<LocalSession>,sheet:String?,blocks:List<ArchivedBlock>):StatsDataset {
        val observations=mutableListOf<StatsSet>()
        val rpes=mutableListOf<StatsSession>()
        val scope=sheet?.let(PlanParser::digest)
        val eligible=sessions.filter { scope!=null && (it.sheetScope==scope ||
            (it.sheetScope.isBlank() && blocks.any { b->b.projection.days.any { (_,p)->LocalSession.context(requireNotNull(sheet),b.tab.id,p)==it.context && p.fingerprint==it.planFingerprint } })) }
        val byContext=eligible.groupBy { it.context }
        val zone=java.time.ZoneId.systemDefault()
        val seen=mutableSetOf<String>()
        val blockNames=blocks.map { it.tab.name }.toMutableSet()
        var excluded=0
        if(sheet!=null) for(b in blocks) for((day,p) in b.projection.days) {
            val context=LocalSession.context(sheet,b.tab.id,p)
            seen.add(context)
            val matching=byContext[context].orEmpty()
            // Multiple/mismatched snapshots of a day cannot be confidently combined.
            val local=matching.singleOrNull { it.planFingerprint==p.fingerprint }?.takeIf { matching.size==1 }
            if(matching.isNotEmpty() && local==null) { excluded+=matching.sumOf { it.sets.size };continue }
            if(p.day.weeks.count { it.number==p.week.number }!=1) { excluded+=p.exercises.sumOf { it.sets.size };continue }
            val date=local?.let { TrainingCalendar.completedDate(it.finished,it.timing.endedAt,zone) }?.takeIf { it.year in 1900..2200 }
            val moment=StatsMoment(context,b.tab.name,p.week.label,p.day.title,p.week.number,day,p.week.startColumn,date)
            val before=observations.size
            for(e in p.exercises) {
                if(e.warmup) continue
                if(e.countMismatch || e.sets.size!=e.count) { excluded+=e.sets.count { it.measurement!=null || it.actual!=null };continue }
                for(s in e.sets) {
                    val key=WorkoutChecklist.key(e,s)
                    if(key in local?.reopenedKeys.orEmpty()) continue
                    val v=local?.sets?.get(key)
                    if(v!=null) {
                        if(v.name==e.name && v.number==s.index && v.total==e.sets.size) observations.add(TrainingStatistics.local(context+":"+key,e.name,moment,v.actual))
                        else excluded++
                    } else TrainingStatistics.imported(context+":"+key,e.name,moment,s.actual,s.measurement)?.let(observations::add)
                }
            }
            val rpe=if(local?.finished==true) TrainingStatistics.scalar(local.rpe) else if(local==null && observations.size>before) TrainingStatistics.scalar(p.week.sessionRpeText) else null
            rpe?.let { rpes.add(StatsSession(moment,it)) }
        }
        // Detached historical local sessions can still be counted if no imported
        // source context is present and their context is unique.
        for((context,group) in byContext) {
            if(context in seen) continue
            val w=group.singleOrNull()
            if(w==null) { excluded+=group.sumOf { it.sets.size };continue }
            blockNames.add(w.block)
            val date=TrainingCalendar.completedDate(w.finished,w.timing.endedAt,zone)?.takeIf { it.year in 1900..2200 }
            val moment=StatsMoment(w.id,w.block,w.week,w.day,ExerciseHistoryScope.weekNumber(w.week),w.dayNumber,date=date)
            w.sets.values.filter { it.key !in w.reopenedKeys }.forEach { s-> observations.add(TrainingStatistics.local(w.id+":"+s.key,s.name,moment,s.actual)) }
            if(w.finished) TrainingStatistics.scalar(w.rpe)?.let { rpes.add(StatsSession(moment,it)) }
        }
        return StatsDataset(observations.distinctBy { it.id },rpes.distinctBy { it.moment.id },blockNames,excluded,
            blocks.mapNotNull { b->b.projection.blockDate?.let { b.tab.name to it } }.toMap())
    }
}
