package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*
import kotlinx.coroutines.delay
import java.util.Locale

fun formatWorkoutTime(ms:Long?):String {
    if(ms==null) return "—"
    val sec=ms/1000
    return String.format(Locale.ROOT,"%02d:%02d:%02d",sec/3600,(sec/60)%60,sec%60)
}

data class TrainingDayItem(val plan:PlannedDay,val context:String,val dayNumber:Int,val session:LocalSession?) {
    val total:Int get()=plan.exercises.sumOf { it.sets.size }
    val recorded:Int get()=plan.exercises.sumOf { e->e.sets.count { s->session?.sets?.containsKey(e.row.toString()+":"+s.index)==true || s.actual!=null } }
    val complete:Boolean get()=session?.finished==true || (session==null && total>0 && recorded==total)
}

@Composable
fun TrainingWeekScreen(block:String,weeks:List<WeekPreview>,selected:Int?,days:List<TrainingDayItem>,running:List<LocalSession>,
                       saving:Boolean,onWeek:(Int)->Unit,onOpen:(TrainingDayItem)->Unit,onPlan:()->Unit,
                       onFinishDetached:(LocalSession,String)->Unit,modifier:Modifier=Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var detached by remember { mutableStateOf<LocalSession?>(null) }
    LaunchedEffect(running.map { it.id }) {
        now=System.currentTimeMillis()
        while(running.isNotEmpty()) { delay(1000);now=System.currentTimeMillis() }
    }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=16.dp)) {
        item {
            Text(stringResource(R.string.week_overview),style=MaterialTheme.typography.headlineSmall)
            if(block.isNotBlank()) Text(block,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(weeks.isEmpty()) {
                Text(stringResource(R.string.select_day_first));TextButton(onClick=onPlan){Text(stringResource(R.string.nav_plan))}
            } else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                weeks.forEach { w->FilterChip(selected=w.startColumn==selected,onClick={onWeek(w.startColumn)},label={Text(w.label)}) }
            }
        }
        val elsewhere=running.filter { r->days.none { it.session?.id==r.id } }
        items(elsewhere,key={"running:"+it.id}) { r->
            Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.workout_running),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                    Text(r.block+" · "+r.week+" · "+r.day,style=MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.workout_duration,formatWorkoutTime(r.timing.elapsed(now))))
                    Text(stringResource(R.string.detached_workout),style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick={detached=r},enabled=!saving){Text(stringResource(R.string.finish_session))}
                }
            }
        }
        if(days.isNotEmpty()) item {
            Text(stringResource(R.string.week_progress,days.count { it.complete },days.size),style=MaterialTheme.typography.titleSmall)
            LinearProgressIndicator(progress={days.count { it.complete }.toFloat()/days.size},modifier=Modifier.fillMaxWidth())
        }
        items(days,key={it.context}) { d->
            val s=d.session
            val active=s?.timing?.running==true
            val label=when {
                active -> R.string.resume_workout
                d.complete -> R.string.view_workout
                s!=null -> R.string.resume_workout
                else -> R.string.start_workout
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(d.plan.day.title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                        Text(stringResource(when { active->R.string.workout_running;d.complete->R.string.finished_local;else->R.string.workout_upcoming }),style=MaterialTheme.typography.labelSmall,
                            color=if(active || d.complete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(stringResource(R.string.progress_sets,d.recorded,d.total),style=MaterialTheme.typography.bodyMedium)
                    Text(d.plan.exercises.filter { !it.warmup }.joinToString(" · ") { it.name },style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(s?.timing?.startedAt!=null) Text(stringResource(R.string.workout_duration,formatWorkoutTime(s.timing.elapsed(now))),style=MaterialTheme.typography.titleMedium)
                    Button(onClick={onOpen(d)},enabled=!saving && (running.isEmpty() || active || d.complete),modifier=Modifier.fillMaxWidth()) { Text(stringResource(label)) }
                    if(running.isNotEmpty()&&!active&&!d.complete) Text(stringResource(R.string.finish_active_first),style=MaterialTheme.typography.bodySmall)
                }
            }
        }
        if(weeks.isNotEmpty() && days.isEmpty()) item { Text(stringResource(R.string.not_released)) }
    }
    detached?.let { s->
        var rpe by remember(s.id) { mutableStateOf(s.rpe) }
        val valid=SessionDraft(s.id,s.dayNumber,sessionRpe=PlanParser.decimal(rpe)).canFinish()
        AlertDialog(onDismissRequest={detached=null},title={Text(stringResource(R.string.finish_session))},
            text={Column { Text(stringResource(R.string.detached_finish_info));OutlinedTextField(rpe,{rpe=it.take(6)},label={Text("Session RPE")},singleLine=true) }},
            confirmButton={TextButton(enabled=valid&&!saving,onClick={onFinishDetached(s,rpe);detached=null}) { Text(stringResource(R.string.save_local)) }},
            dismissButton={TextButton(onClick={detached=null}){Text(stringResource(android.R.string.cancel))}})
    }
}
