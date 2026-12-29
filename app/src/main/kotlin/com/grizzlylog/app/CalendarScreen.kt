package com.grizzlylog.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

private fun LocalDate.localized()=format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
private fun java.math.BigDecimal.displayKg()=stripTrailingZeros().toPlainString()
private fun liftLabel(lift:MeetLift)=when(lift) {
    MeetLift.SQUAT->R.string.stats_squat
    MeetLift.BENCH->R.string.stats_bench
    MeetLift.DEADLIFT->R.string.stats_deadlift
}
private fun attemptLabel(result:AttemptResult)=when(result) {
    AttemptResult.PENDING->R.string.meet_pending
    AttemptResult.GOOD->R.string.meet_good
    AttemptResult.NO_LIFT->R.string.meet_failed
}
@Composable private fun workoutGreen()=if(isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF2E7D32)

@Composable
fun CalendarScreen(sessions:List<LocalSession>,meets:List<Competition>?,busy:Boolean,loadFailed:Boolean,
                   onRetry:()->Unit,onWorkout:(String)->Unit,
                   onSave:(Competition,(Boolean)->Unit)->Unit,onDelete:(String,(Boolean)->Unit)->Unit,
                   modifier:Modifier=Modifier) {
    val today=LocalDate.now()
    var monthKey by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var dayKey by rememberSaveable { mutableStateOf(today.toString()) }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    val month=YearMonth.parse(monthKey)
    val selected=LocalDate.parse(dayKey)
    fun select(date:LocalDate) { monthKey=YearMonth.from(date).toString();dayKey=date.toString() }
    fun shift(delta:Long) {
        val target=month.plusMonths(delta)
        if(target.year in 1900..2200) select(if(target==YearMonth.from(today)) today else target.atDay(1))
    }
    val zone=ZoneId.systemDefault()
    val dated=remember(sessions,zone) {
        sessions.mapNotNull { s->TrainingCalendar.completedDate(s.finished,s.timing.endedAt,zone)?.let { it to s } }
            .groupBy({it.first},{it.second})
    }
    val meetsByDate=remember(meets) { meets.orEmpty().groupBy { it.date } }
    val upcoming=remember(today,meets) { TrainingCalendar.nextMeet(today,meets.orEmpty()) }
    val green=workoutGreen()
    val gold=MaterialTheme.colorScheme.primary
    val currentMeets=meetsByDate[selected].orEmpty()
    val currentWorkouts=remember(dated,selected) { dated[selected].orEmpty().sortedBy { it.timing.endedAt } }
    val undated=remember(sessions,dated) { sessions.count { it.finished }-dated.values.sumOf { it.size } }
    editor?.let { id->
        val existing=meets?.firstOrNull { it.id==id }
        if(id=="new" || existing!=null) CompetitionEditor(existing,selected,busy,
            onClose={editor=null},onSave={ meet->onSave(meet) { ok->if(ok){editor=null;select(meet.date)} } },
            onDelete={ meetId->onDelete(meetId) { ok->if(ok) editor=null } })
    }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),
        contentPadding=PaddingValues(bottom=20.dp)) {
        upcoming?.let { meet->
            item(key="next_meet") {
                Card(onClick={select(meet.date)},modifier=Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        val days=TrainingCalendar.daysOut(today,meet.date) ?: 0L
                        Text(if(days==0L) stringResource(R.string.meet_today) else stringResource(R.string.meet_days_out,days),
                            style=MaterialTheme.typography.headlineSmall,color=gold)
                        Text(meet.name,style=MaterialTheme.typography.titleMedium)
                        Text(meet.date.localized(),style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item(key="month") {
            Card(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                Column(Modifier.padding(vertical=8.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
                        IconButton(onClick={shift(-1)},enabled=month.year>1900 || month.monthValue>1) {
                            Icon(painterResource(R.drawable.ic_back),stringResource(R.string.calendar_previous))
                        }
                        Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy",Locale.getDefault())),
                            Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                        TextButton(onClick={select(today)}) { Text(stringResource(R.string.calendar_today)) }
                        IconButton(onClick={shift(1)},enabled=month.year<2200 || month.monthValue<12) {
                            Icon(painterResource(R.drawable.ic_chevron_right),stringResource(R.string.calendar_next))
                        }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        for(day in DayOfWeek.values()) Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                            Text(day.getDisplayName(TextStyle.SHORT,Locale.getDefault()),style=MaterialTheme.typography.labelSmall,
                                maxLines=1,overflow=TextOverflow.Clip)
                        }
                    }
                    val cells=remember(month) { TrainingCalendar.monthCells(month) }
                    cells.chunked(7).forEach { week->
                        Row(Modifier.fillMaxWidth()) {
                            week.forEach { date->
                                if(date==null) Spacer(Modifier.weight(1f).height(48.dp))
                                else {
                                    val workoutCount=dated[date].orEmpty().size
                                    val meetCount=meetsByDate[date].orEmpty().size
                                    val desc=stringResource(R.string.calendar_day_access,date.localized(),workoutCount,meetCount)
                                    Surface(onClick={
                                        select(date)
                                        if(workoutCount==1 && meetCount==0) onWorkout(dated.getValue(date).single().id)
                                    },modifier=Modifier.weight(1f).heightIn(min=48.dp)
                                        .semantics { contentDescription=desc },
                                        shape=MaterialTheme.shapes.small,
                                        color=if(date==selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent) {
                                        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                                            Text(date.dayOfMonth.toString(),style=MaterialTheme.typography.bodyMedium,
                                                color=if(date==today) gold else MaterialTheme.colorScheme.onSurface)
                                            Row(horizontalArrangement=Arrangement.spacedBy(3.dp),modifier=Modifier.heightIn(min=15.dp)) {
                                                if(workoutCount>0) Text("●",color=green,style=MaterialTheme.typography.labelSmall)
                                                if(meetCount>0) Text("◆",color=gold,style=MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.padding(horizontal=12.dp,vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Text("● "+stringResource(R.string.calendar_workouts),color=green,style=MaterialTheme.typography.labelSmall)
                        Text("◆ "+stringResource(R.string.calendar_meets),color=gold,style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        item(key="day_header") {
            Row(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset),verticalAlignment=Alignment.CenterVertically) {
                Text(selected.localized(),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                TextButton(onClick={editor="new"},enabled=meets!=null&&!busy) { Text("+ "+stringResource(R.string.meet_add)) }
            }
        }
        if(meets==null && busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if(loadFailed) item {
            Column(Modifier.padding(horizontal=GrizzlyLayout.pageInset)) {
                Text(stringResource(R.string.calendar_load_error),color=MaterialTheme.colorScheme.error)
                TextButton(onClick=onRetry,enabled=!busy) { Text(stringResource(R.string.calendar_retry)) }
            }
        }
        if(currentWorkouts.isEmpty() && currentMeets.isEmpty()) item {
            Text(stringResource(R.string.calendar_empty_day),modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset),
                color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(currentWorkouts,key={"workout:"+it.id}) { workout->
            Card(onClick={onWorkout(workout.id)},modifier=Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(workout.day,style=MaterialTheme.typography.titleMedium)
                        Text(workout.block+" · "+workout.week,style=MaterialTheme.typography.bodySmall)
                        if(workout.rpe.isNotBlank()) Text(stringResource(R.string.stats_session_value,workout.rpe))
                    }
                    Icon(painterResource(R.drawable.ic_done),stringResource(R.string.workout_completed),tint=green)
                    Icon(painterResource(R.drawable.ic_chevron_right),null)
                }
            }
        }
        items(currentMeets,key={"meet:"+it.id}) { meet->
            Card(onClick={editor=meet.id},enabled=!busy,modifier=Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(meet.name,style=MaterialTheme.typography.titleMedium,color=gold)
                    Text(stringResource(if(meet.date.isAfter(today)) R.string.meet_planned else R.string.meet_results))
                    MeetLift.entries.forEach { lift->
                        val summary=meet.attempts.subList(lift.ordinal*3,lift.ordinal*3+3).joinToString("  /  ") { a->
                            val kg=a.kg?.displayKg() ?: "—"
                            when(a.result) {AttemptResult.GOOD->"✓ "+kg;AttemptResult.NO_LIFT->"✕ "+kg;else->kg}
                        }
                        Text(stringResource(liftLabel(lift))+": "+summary,style=MaterialTheme.typography.bodyMedium)
                    }
                    Text(stringResource(R.string.meet_total,meet.total()?.displayKg() ?: "—"),style=MaterialTheme.typography.titleMedium)
                }
            }
        }
        if(undated>0) item {
            Text(stringResource(R.string.calendar_undated,undated),modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset),
                style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun CompetitionEditor(existing:Competition?,initialDate:LocalDate,busy:Boolean,onClose:()->Unit,
                                            onSave:(Competition)->Unit,onDelete:(String)->Unit) {
    val id=rememberSaveable(existing?.id) { existing?.id ?: UUID.randomUUID().toString() }
    var name by rememberSaveable(id) { mutableStateOf(existing?.name.orEmpty()) }
    var date by rememberSaveable(id) { mutableStateOf((existing?.date ?: initialDate).toString()) }
    var weights by rememberSaveable(id) { mutableStateOf(ArrayList((existing?.attempts ?: List(9){MeetAttempt()}).map { it.kg?.displayKg().orEmpty() })) }
    var results by rememberSaveable(id) { mutableStateOf(ArrayList((existing?.attempts ?: List(9){MeetAttempt()}).map { it.result.name })) }
    var pickDate by rememberSaveable(id) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(id) { mutableStateOf(false) }
    var showHelp by rememberSaveable(id) { mutableStateOf(false) }
    val parsedDate=runCatching { LocalDate.parse(date) }.getOrNull()
    val parsed=remember(name,date,weights,results) { runCatching {
        Competition(id,name.trim(),LocalDate.parse(date),weights.indices.map { i->
            val value=weights[i].trim()
            MeetAttempt(if(value.isBlank()) null else value.replace(',','.').toBigDecimal(),AttemptResult.valueOf(results[i]))
        })
    }.getOrNull() }
    AlertDialog(onDismissRequest={if(!busy) onClose()},
        title={FeatureTitle(stringResource(if(existing==null) R.string.meet_add else R.string.meet_edit),R.string.help_calendar)},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.meet_editor_info),modifier=Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                    IconButton(onClick={showHelp=true}) { Icon(painterResource(R.drawable.ic_help),stringResource(R.string.help_title)) }
                }
                OutlinedTextField(name,{name=it.take(120)},enabled=!busy,label={Text(stringResource(R.string.meet_name))},singleLine=true,modifier=Modifier.fillMaxWidth())
                OutlinedButton(onClick={pickDate=true},enabled=!busy,modifier=Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.meet_date,parsedDate?.localized() ?: date))
                }
                MeetLift.entries.forEach { lift->
                    HorizontalDivider()
                    Text(stringResource(liftLabel(lift)),style=MaterialTheme.typography.titleMedium)
                    (0..2).forEach { slot->
                        val index=lift.ordinal*3+slot
                        var menu by remember(index) { mutableStateOf(false) }
                        val result=AttemptResult.valueOf(results[index])
                        val raw=weights[index]
                        val weightValid=raw.isBlank() || runCatching { MeetAttempt(raw.trim().replace(',','.').toBigDecimal());true }.getOrDefault(false)
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(raw,{v->weights=ArrayList(weights).also { it[index]=v.take(9) }},
                                enabled=!busy,label={Text(stringResource(R.string.meet_attempt,slot+1))},singleLine=true,
                                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),
                                isError=!weightValid || (result!=AttemptResult.PENDING && raw.isBlank()),modifier=Modifier.weight(1f))
                            Box {
                                OutlinedButton(onClick={menu=true},enabled=!busy,contentPadding=PaddingValues(horizontal=10.dp,vertical=8.dp)) {
                                    Text(stringResource(attemptLabel(result)),color=when(result) {
                                        AttemptResult.GOOD->workoutGreen()
                                        AttemptResult.NO_LIFT->MaterialTheme.colorScheme.error
                                        else->MaterialTheme.colorScheme.onSurface
                                    },maxLines=1)
                                }
                                DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                                    AttemptResult.entries.forEach { choice->
                                        DropdownMenuItem(text={Text(stringResource(attemptLabel(choice)))},onClick={
                                            results=ArrayList(results).also { it[index]=choice.name };menu=false
                                        })
                                    }
                                }
                            }
                        }
                    }
                }
                Text(stringResource(R.string.meet_total,parsed?.total()?.displayKg() ?: "—"),style=MaterialTheme.typography.titleMedium)
                if(existing!=null) TextButton(onClick={confirmDelete=true},enabled=!busy) {
                    Text(stringResource(R.string.meet_delete),color=MaterialTheme.colorScheme.error)
                }
                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },confirmButton={TextButton(onClick={parsed?.let(onSave)},enabled=parsed!=null&&!busy) { Text(stringResource(R.string.save_device_only)) }},
        dismissButton={TextButton(onClick=onClose,enabled=!busy) { Text(stringResource(android.R.string.cancel)) }})
    if(pickDate) {
        val state=rememberDatePickerState(initialSelectedDateMillis=(parsedDate ?: initialDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),yearRange=1900..2200)
        DatePickerDialog(onDismissRequest={pickDate=false},confirmButton={TextButton(onClick={
            state.selectedDateMillis?.let { date=Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
            pickDate=false
        },enabled=state.selectedDateMillis!=null) { Text(stringResource(android.R.string.ok)) }},
            dismissButton={TextButton(onClick={pickDate=false}) { Text(stringResource(android.R.string.cancel)) }}) { DatePicker(state) }
    }
    if(confirmDelete && existing!=null) AlertDialog(onDismissRequest={confirmDelete=false},title={Text(stringResource(R.string.meet_delete))},
        text={Text(stringResource(R.string.meet_delete_info))},confirmButton={TextButton(onClick={confirmDelete=false;onDelete(existing.id)},enabled=!busy) {
            Text(stringResource(R.string.meet_delete),color=MaterialTheme.colorScheme.error)
        }},dismissButton={TextButton(onClick={confirmDelete=false}) { Text(stringResource(android.R.string.cancel)) }})
    if(showHelp) GrizzlyHelpDialog(overview=R.string.help_calendar,onClose={showHelp=false})
}

@Composable
fun CalendarWorkoutDetail(workout:LocalSession,modifier:Modifier=Modifier) {
    val rows=remember(workout) { workout.sets.values.filter { it.key !in workout.reopenedKeys }
        .sortedWith(compareBy<LocalSet>{it.key.substringBefore(':').toIntOrNull() ?: Int.MAX_VALUE}.thenBy{it.number}) }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp),
        contentPadding=PaddingValues(horizontal=GrizzlyLayout.pageInset,vertical=12.dp)) {
        item {
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text(workout.block+" · "+workout.week+" · "+workout.day,style=MaterialTheme.typography.titleLarge)
                TrainingCalendar.completedDate(workout.finished,workout.timing.endedAt,ZoneId.systemDefault())?.let { Text(it.localized()) }
                if(workout.rpe.isNotBlank()) Text(stringResource(R.string.stats_session_value,workout.rpe))
                Text(stringResource(R.string.workout_duration,formatWorkoutTime(workout.timing.elapsed(workout.timing.endedAt ?: 0L))))
                Text(stringResource(R.string.calendar_snapshot),style=MaterialTheme.typography.bodySmall)
                if(workout.notes.isNotBlank()) Text(workout.notes)
            }
        }
        items(rows,key={it.key}) { set->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(set.name,style=MaterialTheme.typography.titleMedium)
                    Text(set.number.toString()+"/"+set.total+" · "+EntryCodec.encode(set.actual,Prescription(null,null,null),Layout.GROUPED))
                    if(set.note.isNotBlank()) Text(set.note,style=MaterialTheme.typography.bodySmall)
                }
            }
        }
        if(rows.isEmpty()) item { Text(stringResource(R.string.calendar_no_sets)) }
    }
}
