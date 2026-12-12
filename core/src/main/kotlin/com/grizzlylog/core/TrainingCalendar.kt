package com.grizzlylog.core

import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class MeetLift { SQUAT, BENCH, DEADLIFT }
enum class AttemptResult { PENDING, GOOD, NO_LIFT }

data class MeetAttempt(val kg:BigDecimal?=null,val result:AttemptResult=AttemptResult.PENDING) {
    init {
        require(kg==null || (kg.signum()>0 && kg<=BigDecimal("2000") && kg.stripTrailingZeros().scale()<=3))
        require(result==AttemptResult.PENDING || kg!=null)
    }
}
data class Competition(val id:String,val name:String,val date:LocalDate,
                       val attempts:List<MeetAttempt> = List(9) { MeetAttempt() }) {
    init {
        require(id.isNotBlank() && id.length<=80)
        require(name.isNotBlank() && name.length<=120)
        require(date.year in 1900..2200)
        require(attempts.size==9)
    }
    fun best(lift:MeetLift):BigDecimal? = attempts.subList(lift.ordinal*3,lift.ordinal*3+3)
        .filter { it.result==AttemptResult.GOOD }.mapNotNull { it.kg }.maxOrNull()
    // A total exists only when every lift has a successful attempt.
    fun total():BigDecimal? {
        val bests=MeetLift.entries.map { best(it) ?: return null }
        return bests.reduce(BigDecimal::add)
    }
}

object TrainingCalendar {
    fun completedDate(finished:Boolean,endedAt:Long?,zone:ZoneId):LocalDate? =
        if(finished && endedAt!=null && endedAt>0) Instant.ofEpochMilli(endedAt).atZone(zone).toLocalDate() else null
    fun daysOut(today:LocalDate,meet:LocalDate):Long? =
        ChronoUnit.DAYS.between(today,meet).takeIf { it>=0 }
    fun nextMeet(today:LocalDate,meets:List<Competition>):Competition? =
        meets.filter { !it.date.isBefore(today) }.minWithOrNull(compareBy<Competition>{it.date}.thenBy{it.id})
    // Monday-first; null cells are padding, not dates in the adjacent month.
    fun monthCells(month:YearMonth):List<LocalDate?> {
        val leading=month.atDay(1).dayOfWeek.value-1
        val size=((leading+month.lengthOfMonth()+6)/7)*7
        return List(size) { i->(i-leading+1).takeIf { it in 1..month.lengthOfMonth() }?.let(month::atDay) }
    }
}
