package com.grizzlylog.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

data class StatsBlockDate(val start:LocalDate?,val weeks:Int?)

/** Plan metadata is read from existing cached grids, never written back.
 * Estimated weeks are for statistics only, not workout dates or calendar entries. */
object StatsBlockTimeline {
    private val format=DateTimeFormatter.ofPattern("d.M.uuuu",Locale.GERMANY).withResolverStyle(ResolverStyle.STRICT)
    private val labels=setOf("datum","startdatum","blockbeginn","blockstart","start date","start")
    fun headerStart(grid:Grid):LocalDate? {
        val candidates=mutableSetOf<LocalDate>()
        for(r in 0 until minOf(grid.rows.size,12)) for(c in 0 until minOf(grid.width,8)) {
            val label=grid.cell(r,c).trim().trimEnd(':').trim().lowercase(Locale.ROOT)
            if(label !in labels) continue
            val raw=grid.cell(r,c+1)
            val date=runCatching { LocalDate.parse(raw,format) }.getOrNull()
                ?: runCatching { LocalDate.parse(raw,DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
            if(date!=null && date.year in 1900..2200) candidates.add(date)
        }
        return candidates.singleOrNull()
    }

    /** Reject duplicate numbered anchors and reversed dates. Unnumbered tabs
     * are never used to bridge numeric gaps. Forward/backward inference assumes
     * continuous observed weeks, only when bounded by compatible anchors. */
    fun resolve(blocks:Map<String,StatsBlockDate>):Map<String,LocalDate> {
        val result=linkedMapOf<String,LocalDate>()
        val numbered=blocks.entries.mapNotNull { e->PlanSelection.number(e.key)?.let { Triple(it,e.key,e.value) } }
            .groupBy { it.first }.values.filter { it.size==1 }.map { it.single() }.sortedBy { it.first }
        val invalid=mutableSetOf<String>()
        val anchored=numbered.filter { it.third.start!=null }
        for(i in anchored.indices) for(j in i+1 until anchored.size) {
            if(anchored[i].third.start!!>=anchored[j].third.start!!) {
                invalid.add(anchored[i].second);invalid.add(anchored[j].second)
            }
        }
        for(e in anchored) if(e.second !in invalid) result[e.second]=e.third.start!!
        val dates=numbered.mapNotNull { it.third.start }.toSet()
        for((name,meta) in blocks) if(PlanSelection.number(name)==null && meta.start!=null && meta.start !in dates) {
            result[name]=meta.start
        }
        // Split into consecutive numbered runs. Missing blocks, unknown duration,
        // duplicate block numbers, or contradictory bounds never imply continuity.
        val anchors=result.toMap()
        fun forward(i:Int):Pair<LocalDate,Int>? {
            var weeks=0L
            for(j in i-1 downTo 0) {
                if(numbered[j+1].first-numbered[j].first!=1) return null
                weeks+=(numbered[j].third.weeks?.takeIf { it in 1..520 } ?: return null).toLong()
                anchors[numbered[j].second]?.let { return it.plusWeeks(weeks) to (i-j) }
            }
            return null
        }
        fun backward(i:Int):Pair<LocalDate,Int>? {
            var weeks=0L
            for(j in i until numbered.lastIndex) {
                if(numbered[j+1].first-numbered[j].first!=1) return null
                weeks+=(numbered[j].third.weeks?.takeIf { it in 1..520 } ?: return null).toLong()
                anchors[numbered[j+1].second]?.let { return it.minusWeeks(weeks) to (j+1-i) }
            }
            return null
        }
        for(i in numbered.indices) {
            val name=numbered[i].second
            if(name in result) continue
            val left=forward(i);val right=backward(i)
            val estimate=when {
                left!=null && right!=null -> if(left.first>right.first) null else if(left.second<=right.second) left.first else right.first
                left!=null -> left.first
                else -> right?.first
            }
            if(estimate!=null && estimate.year in 1900..2200) result[name]=estimate
        }
        return result
    }

    fun blockRange(points:List<StatsPoint>,count:Int):List<StatsPoint> {
        if(count<=0) return points
        val names=points.map { it.block }.distinct().takeLast(count).toSet()
        return points.filter { it.block in names }
    }

    fun yearRange(points:List<StatsPoint>,year:Int):List<StatsPoint> =
        if(year==0) points else points.filter { it.date?.year==year }
}
