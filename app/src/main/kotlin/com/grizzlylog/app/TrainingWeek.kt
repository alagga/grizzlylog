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

@Immutable
data class TrainingDayItem(val plan:PlannedDay,val context:String,val dayNumber:Int,val session:LocalSession?) {
    val total:Int=WorkoutChecklist.total(plan)
    val recorded:Int=WorkoutChecklist.done(plan,session?.sets?.keys.orEmpty(),session?.checkedItems.orEmpty(),session?.reopenedKeys.orEmpty())
    val complete:Boolean=session?.finished==true
    val importedFull:Boolean=session==null && total>0 && plan.exercises.any { it.sets.isNotEmpty() } && recorded==total && plan.exercises.none { it.countMismatch || (!it.warmup && it.sets.isEmpty()) }
    val importedProgress:Boolean=WorkoutChecklist.importedKeys(plan).isNotEmpty() || plan.exercises.any { e->e.raw.isNotBlank() || e.sets.any { s->s.actual!=null || s.measurement!=null || s.rawActual.isNotBlank() } }
    val sessionRpe:String?=(if(complete) session?.rpe else if(importedFull) plan.week.sessionRpeText else null)
        ?.takeIf { TrainingStatistics.scalar(it)!=null }
    val evidence:DayEvidence=DayEvidence(Publication.AVAILABLE,complete,session?.let { it.timing.startedAt!=null || it.sets.isNotEmpty() || it.checkedItems.isNotEmpty() }==true,importedProgress,importedFull)
}

@Composable
fun TrainingWeekScreen(block:String,weeks:List<WeekPreview>,selected:Int?,days:List<TrainingDayItem>,running:List<LocalSession>,
                       saving:Boolean,onWeek:(Int)->Unit,onOpen:(TrainingDayItem)->Unit,onPlan:()->Unit,
                       onFinishDetached:(LocalSession,String)->Unit,onAbort:(LocalSession)->Unit,modifier:Modifier=Modifier,weekStatuses:Map<Int,WeekStatus> = emptyMap()) {
    var detached by remember { mutableStateOf<LocalSession?>(null) }
    val elsewhere=remember(running,days) { running.filter { r->days.none { it.session?.id==r.id } } }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=16.dp)) {
        item {
            Column(Modifier.padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                if(block.isNotBlank()) Text(block,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(weeks.isEmpty()) {
                    Text(stringResource(R.string.select_day_first));TextButton(onClick=onPlan){Text(stringResource(R.string.nav_plan))}
                }
            }
        }
        if(weeks.isNotEmpty()) item { WeekStrip(weeks,selected,weekStatuses,onWeek) }
        items(elsewhere,key={"running:"+it.id},contentType={"running"}) { r->
            Card(modifier=Modifier.padding(horizontal=12.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(if(r.timing.paused) R.string.workout_paused else R.string.workout_running_title),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                    Text(r.block+" · "+r.week+" · "+r.day,style=MaterialTheme.typography.titleMedium)
                    DetachedWorkoutDuration(r)
                    Text(stringResource(R.string.detached_workout),style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick={detached=r},enabled=!saving){Text(stringResource(R.string.finish_session))}
                    TextButton(onClick={onAbort(r)},enabled=!saving){Text(stringResource(R.string.abort_workout),color=MaterialTheme.colorScheme.error)}
                }
            }
        }
        if(days.isNotEmpty()) item {
            Column(Modifier.padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.week_progress,days.count { it.complete },days.size),style=MaterialTheme.typography.titleSmall)
                LinearProgressIndicator(progress={days.count { it.complete }.toFloat()/days.size},modifier=Modifier.fillMaxWidth())
            }
        }
        items(days,key={it.context},contentType={"day"}) { d->
            Box(Modifier.padding(horizontal=12.dp)) { DayCard(d){ onOpen(d) } }
        }
        if(weeks.isNotEmpty() && days.isEmpty()) item { Text(stringResource(R.string.not_released),modifier=Modifier.padding(horizontal=12.dp)) }
    }
    detached?.let { s->
        var rpe by remember(s.id) { mutableStateOf(s.rpe) }
        val valid=SessionDraft(s.id,s.dayNumber,sessionRpe=PlanParser.decimal(rpe)).canFinish()
        AlertDialog(onDismissRequest={detached=null},title={Text(stringResource(R.string.finish_session))},
            text={Column { Text(stringResource(R.string.detached_finish_info));PickerCell(rpe,{rpe=it},"Session RPE","",TrainingInputs.rpeChoices,!saving,Modifier.fillMaxWidth()) }},
            confirmButton={TextButton(enabled=valid&&!saving,onClick={onFinishDetached(s,rpe);detached=null}) { Text(stringResource(R.string.save_local)) }},
            dismissButton={TextButton(onClick={detached=null}){Text(stringResource(android.R.string.cancel))}})
    }
}

@Composable
private fun DetachedWorkoutDuration(session:LocalSession) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.id,session.timing) {
        now=System.currentTimeMillis()
        while(session.timing.running && !session.timing.paused) { delay(1000);now=System.currentTimeMillis() }
    }
    Text(stringResource(R.string.workout_duration,formatWorkoutTime(session.timing.elapsed(now))))
}
