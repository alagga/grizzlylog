package com.grizzlylog.core

import java.math.BigDecimal
import java.time.*
import kotlin.test.*

class TrainingCalendarTest {
    @Test fun monthStartsMondayAndHandlesLeapDay() {
        val cells=TrainingCalendar.monthCells(YearMonth.of(2024,2))
        assertEquals(35,cells.size)
        assertEquals(listOf(null,null,null,LocalDate.of(2024,2,1)),cells.take(4))
        assertEquals(29,cells.filterNotNull().size)
        assertTrue(LocalDate.of(2024,2,29) in cells)
        assertEquals(28,TrainingCalendar.monthCells(YearMonth.of(2025,2)).filterNotNull().size)
    }
    @Test fun actualCompletionOnlyAndTimeZone() {
        val end=Instant.parse("2026-12-11T23:30:00Z").toEpochMilli()
        assertEquals(LocalDate.of(2026,12,12),TrainingCalendar.completedDate(true,end,ZoneId.of("Europe/Berlin")))
        assertEquals(LocalDate.of(2026,12,11),TrainingCalendar.completedDate(true,end,ZoneOffset.UTC))
        assertNull(TrainingCalendar.completedDate(false,end,ZoneOffset.UTC))
        assertNull(TrainingCalendar.completedDate(true,null,ZoneOffset.UTC))
    }
    @Test fun countdownAndMeetTotal() {
        val today=LocalDate.of(2026,12,12)
        val a=Competition("a","Test",today.plusDays(20))
        val b=Competition("b","Test",today.plusDays(5))
        assertEquals(b,TrainingCalendar.nextMeet(today,listOf(a,b,a.copy(date=today.minusDays(1)))))
        assertEquals(5L,TrainingCalendar.daysOut(today,b.date))
        assertEquals(0L,TrainingCalendar.daysOut(today,today))
        assertNull(TrainingCalendar.daysOut(today,today.minusDays(1)))
        fun attempt(kg:String,result:AttemptResult)=MeetAttempt(BigDecimal(kg),result)
        val pending=MeetAttempt()
        val squat=attempt("200",AttemptResult.GOOD)
        val bench=attempt("120",AttemptResult.GOOD)
        val deadlift=attempt("250",AttemptResult.GOOD)
        val recorded=a.copy(attempts=listOf(squat,attempt("210",AttemptResult.NO_LIFT),pending,bench,pending,pending,deadlift,pending,pending))
        assertEquals(BigDecimal("200"),recorded.best(MeetLift.SQUAT))
        assertEquals(BigDecimal("570"),recorded.total())
        assertNull(recorded.copy(attempts=recorded.attempts.take(6)+List(3){pending}).total())
        assertFailsWith<IllegalArgumentException>{MeetAttempt(null,AttemptResult.GOOD)}
        assertFailsWith<IllegalArgumentException>{MeetAttempt(BigDecimal("-1"))}
    }
}
