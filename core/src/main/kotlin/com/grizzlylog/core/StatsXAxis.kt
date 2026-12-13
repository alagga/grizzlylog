package com.grizzlylog.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.*

enum class StatsAxisMode { BLOCKS, TIME }
data class StatsAxisTick(val fraction:Double,val label:String)

/** Normalized plot coordinates shared by drawing, ticks and point selection.
 * Block spacing is relative to observed plan weeks, NOT assumed calendar weeks. */
data class StatsXAxis(val positions:List<Double>,val labels:List<StatsAxisTick>,val minorGrid:List<Double>,val majorGrid:List<Double>) {
    fun nearest(fraction:Double):Int = positions.indices.minByOrNull { abs(positions[it]-fraction.coerceIn(0.0,1.0)) } ?: -1
    companion object {
        private val empty=StatsXAxis(emptyList(),emptyList(),emptyList(),emptyList())
        /** Time mode uses only actual dated observations, with no interpolation of dates. */
        fun datedPoints(points:List<StatsPoint>):List<StatsPoint> {
            var previous=-2
            return points.withIndex().filter { it.value.date!=null }
                .sortedWith(compareBy<IndexedValue<StatsPoint>> { it.value.date }.thenBy { it.index })
                .map { (index,point)->
                    point.copy(breakBefore=point.breakBefore || index!=previous+1).also { previous=index }
                }
        }
        fun blocks(points:List<StatsPoint>):StatsXAxis {
            if(points.isEmpty()) return empty
            val groups=mutableListOf<MutableList<IndexedValue<StatsPoint>>>()
            for(item in points.withIndex()) {
                if(groups.isEmpty() || groups.last().first().value.block!=item.value.block) groups.add(mutableListOf())
                groups.last().add(item)
            }
            val positions=MutableList(points.size) { 0.0 }
            val labels=mutableListOf<StatsAxisTick>()
            val minor=mutableListOf<Double>()
            val major=mutableListOf(0.0)
            var cursor=0.0
            for(group in groups) {
                val block=group.first().value.block
                val known=group.all { it.value.weekNumber!=null && it.value.weekNumber!!>0 }
                val start=if(known) group.minOf { it.value.weekNumber!! }.toDouble() else 0.0
                val end=if(known) group.maxOf { it.value.weekNumber!! }.toDouble()+1.0 else group.size.toDouble()
                val width=(end-start).coerceAtLeast(1.0)
                if(known) {
                    for((week,rows) in group.groupBy { it.value.weekNumber!! }) {
                        rows.forEachIndexed { index,item->positions[item.index]=cursor+(week-start)+(index+.5)/rows.size }
                    }
                    // Bound grid work even if a malformed sheet contains a huge week number.
                    val step=ceil(width/100.0).coerceAtLeast(1.0)
                    var w=step
                    while(w<width) { minor.add(cursor+w);w+=step }
                } else group.forEachIndexed { i,item->positions[item.index]=cursor+i+.5 }
                val label=block?.let { PlanSelection.number(it)?.let { n->"B$n" } ?: it } ?: "#"
                labels.add(StatsAxisTick(cursor+width/2,label))
                cursor+=width
                major.add(cursor)
            }
            return StatsXAxis(positions.map { it/cursor },labels.map { it.copy(fraction=it.fraction/cursor) },
                minor.map { it/cursor },major.map { it/cursor })
        }
        fun calendar(points:List<StatsPoint>,locale:Locale=Locale.getDefault()):StatsXAxis {
            if(points.isEmpty() || points.any { it.date==null }) return empty
            val dates=points.map { requireNotNull(it.date) }
            val first=dates.minOrNull()!!;val last=dates.maxOrNull()!!
            val start=YearMonth.from(first).atDay(1)
            val end=YearMonth.from(last).plusMonths(1).atDay(1)
            val days=ChronoUnit.DAYS.between(start,end).toDouble().coerceAtLeast(1.0)
            fun fraction(date:LocalDate)=ChronoUnit.DAYS.between(start,date)/days
            val months=ChronoUnit.MONTHS.between(YearMonth.from(start),YearMonth.from(end)).toInt()
            val yearly=months>18
            val formatter=DateTimeFormatter.ofPattern(if(yearly) "yyyy" else "MMM yy",locale)
            val labels=mutableListOf<StatsAxisTick>()
            val major=mutableListOf(0.0)
            val minor=mutableListOf<Double>()
            // Month or year segments, centered labels, real elapsed days.
            var period=if(yearly) start.withDayOfYear(1) else start
            val yearStep=if(yearly) ceil((months/12.0)/24.0).toLong().coerceAtLeast(1L) else 1L
            while(period<end) {
                val next=if(yearly) period.plusYears(yearStep) else period.plusMonths(1)
                val left=maxOf(period,start);val right=minOf(next,end)
                if(left<right) {
                    labels.add(StatsAxisTick((fraction(left)+fraction(right))/2,period.format(formatter)))
                    if(right<end) major.add(fraction(right))
                }
                period=next
            }
            major.add(1.0)
            if(months<=6) {
                var week=start.plusDays((8-start.dayOfWeek.value).toLong()%7)
                if(week==start) week=week.plusWeeks(1)
                while(week<end) { minor.add(fraction(week));week=week.plusWeeks(1) }
            } else if(yearly) {
                var month=start.plusMonths(1)
                val step=ceil(months/100.0).toLong().coerceAtLeast(1L)
                while(month<end) { minor.add(fraction(month));month=month.plusMonths(step) }
            }
            return StatsXAxis(dates.map(::fraction),labels,minor,major)
        }
    }
}
