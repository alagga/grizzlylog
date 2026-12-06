package com.grizzlylog.app

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*
import kotlinx.coroutines.delay
import java.util.Locale

private fun Actual.display():String=EntryCodec.encode(this,Prescription(null,null,null),Layout.GROUPED)
private fun decimalText(value:java.math.BigDecimal?)=value?.stripTrailingZeros()?.toPlainString()?.replace('.',',').orEmpty()
private data class EditSet(val exercise:PlanExercise,val plan:PlanSet,val local:LocalSet?)
private fun setKey(e:PlanExercise,s:PlanSet)=e.row.toString()+":"+s.index

@Composable
fun WorkoutScreen(plan:PlannedDay,session:LocalSession,links:Map<Pair<Int,Int>,List<String>>,
                  changed:Boolean,saving:Boolean,onSave:(LocalSession)->Unit,onLink:(String)->Unit,
                  onVideo:(LocalSession,LocalSet)->Unit,onShare:(LocalSet)->Unit,onCopy:(String)->Unit,
                  modifier:Modifier=Modifier) {
    var edit by remember(session.id) { mutableStateOf<EditSet?>(null) }
    var feedback by remember(session.id) { mutableStateOf<String?>(null) }
    var finish by remember(session.id) { mutableStateOf(false) }
    var deadline by remember(session.id) { mutableLongStateOf(0L) }
    var seconds by remember { mutableIntStateOf(0) }
    var duration by remember { mutableIntStateOf(120) }
    LaunchedEffect(deadline) {
        while(deadline>0) {
            seconds=((deadline-SystemClock.elapsedRealtime()+999)/1000).toInt().coerceAtLeast(0)
            if(seconds==0) break
            delay(250)
        }
        if(deadline==0L) seconds=0
    }
    val total=plan.exercises.sumOf { it.sets.size }
    val completed=plan.exercises.sumOf { e->e.sets.count { s-> session.sets.containsKey(setKey(e,s)) || s.actual!=null } }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=20.dp)) {
        item {
            Text(plan.day.title,style=MaterialTheme.typography.headlineSmall)
            Text(stringResource(if(session.finished) R.string.finished_local else R.string.local_only),style=MaterialTheme.typography.bodySmall)
            if(changed) Text(stringResource(R.string.changed_plan),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.progress_sets,completed,total),style=MaterialTheme.typography.labelLarge)
            LinearProgressIndicator(progress={if(total==0) 0f else completed.toFloat()/total},modifier=Modifier.fillMaxWidth())
        }
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(stringResource(R.string.rest_timer),Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                        Text(String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60),style=MaterialTheme.typography.titleLarge)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        for(s in listOf(60,120,180,300)) FilterChip(selected=duration==s,onClick={duration=s},label={Text((s/60).toString()+" min")})
                        TextButton(onClick={deadline=SystemClock.elapsedRealtime()+duration*1000L}) { Text(stringResource(R.string.timer_start)) }
                        if(seconds>0) TextButton(onClick={deadline=0L}) { Text(stringResource(R.string.timer_stop)) }
                    }
                }
            }
        }
        items(plan.exercises,key={it.row}) { e ->
            val old=plan.prior(e)
            val different=old!=null && !ExerciseNames.sameExercise(e.name,old.name)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(e.name,style=MaterialTheme.typography.titleMedium)
                    Text(if(e.warmup) stringResource(R.string.warmup) else stringResource(R.string.set_count,e.count),style=MaterialTheme.typography.labelMedium)
                    if(e.countMismatch) Text(stringResource(R.string.count_mismatch,e.count,e.sets.size),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                    if(e.notes.isNotBlank()) Text(e.notes,style=MaterialTheme.typography.bodySmall)
                    if(e.raw.isNotBlank()) Text(stringResource(R.string.raw_entry,e.raw),color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall)
                    if(old!=null && different && (old.raw.isNotBlank() || old.sets.any { it.actual!=null || it.rawActual.isNotBlank() })) {
                        Surface(color=MaterialTheme.colorScheme.surfaceVariant,shape=MaterialTheme.shapes.small) {
                            Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                Text(stringResource(R.string.previous_replacement),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelMedium)
                                Text(old.name,style=MaterialTheme.typography.titleSmall)
                                old.sets.forEach { s->(s.actual?.display() ?: s.rawActual).takeIf { it.isNotBlank() }?.let { Text(s.index.toString()+": "+it,style=MaterialTheme.typography.bodySmall) } }
                                if(old.raw.isNotBlank()) Text(old.raw,style=MaterialTheme.typography.bodySmall)
                                Text(stringResource(R.string.replacement_explanation),style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    links.filterKeys { (r,c)-> r==e.row && (c<3 || c==plan.week.startColumn+5) }.values.flatten().distinct().forEach { url ->
                        TextButton(onClick={onLink(url)}) { Text(stringResource(R.string.open_link)) }
                    }
                    for(s in e.sets) {
                        val key=setKey(e,s)
                        val local=session.sets[key]
                        HorizontalDivider()
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                Text(stringResource(R.string.set_number,s.index),style=MaterialTheme.typography.titleSmall)
                                Text(stringResource(R.string.targets,s.reps.ifBlank{"—"},s.kg.ifBlank{"—"},s.rpe.ifBlank{"—"}),style=MaterialTheme.typography.bodySmall)
                                if(s.ambiguousReps) Text(stringResource(R.string.ambiguous_reps),color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall)
                                if(s.film) Text(stringResource(if(e.layout==Layout.GROUPED) R.string.film_group else R.string.film),color=Color(0xFFE5484D),style=MaterialTheme.typography.labelMedium)
                                if(old!=null && !different) {
                                    val prev=old.sets.getOrNull(s.index-1)
                                    val v=prev?.actual?.display() ?: prev?.rawActual.orEmpty()
                                    if(v.isNotBlank()) Text(stringResource(R.string.previous_value,v),style=MaterialTheme.typography.bodySmall)
                                }
                                val suggested=plan.suggestedWeight(e,s)
                                if(suggested!=null && local==null) Text(stringResource(R.string.suggested_kg,decimalText(suggested)),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodySmall)
                                val remote=s.actual?.display() ?: s.rawActual
                                if(remote.isNotBlank()) Text(stringResource(R.string.sheet_actual,remote),style=MaterialTheme.typography.bodySmall)
                                if(local!=null) {
                                    Text(stringResource(R.string.local_actual,local.actual.display()),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.titleMedium)
                                    if(local.note.isNotBlank()) Text(local.note,style=MaterialTheme.typography.bodySmall)
                                }
                                if(s.notes.isNotBlank()) Text(s.notes,style=MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(onClick={edit=EditSet(e,s,local)},enabled=!saving,contentPadding=PaddingValues(horizontal=10.dp)) {
                                Text(stringResource(if(local!=null) R.string.edit_set else R.string.log_set))
                            }
                        }
                        if(local!=null) {
                            Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically) {
                                TextButton(onClick={onVideo(session,local)},enabled=!saving) { Text(stringResource(if(local.video==null) R.string.pick_video else R.string.replace_video)) }
                                if(local.video!=null) TextButton(onClick={onShare(local)},enabled=!saving) { Text(stringResource(R.string.share_video)) }
                                TextButton(onClick={onCopy(local.caption())}) { Text(stringResource(R.string.copy_caption)) }
                            }
                            if(local.video!=null) Row(verticalAlignment=Alignment.CenterVertically) {
                                Checkbox(checked=local.sent,onCheckedChange={onSave(session.copy(sets=session.sets+(key to local.copy(sent=it))))},enabled=!saving)
                                Text(stringResource(R.string.manually_sent),style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if(!e.warmup) TextButton(onClick={feedback=e.name},enabled=!saving) { Text(stringResource(R.string.exercise_feedback)) }
                }
            }
        }
        item {
            OutlinedButton(onClick={feedback=""},enabled=!saving,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.day_feedback)) }
            Button(onClick={finish=true},enabled=!saving,modifier=Modifier.fillMaxWidth()) { Text(stringResource(if(session.finished) R.string.edit_session else R.string.finish_session)) }
        }
    }
    edit?.let { selected ->
        val s=selected.plan;val e=selected.exercise;val local=selected.local
        val initial=local?.actual ?: s.actual
        var reps by remember(selected) { mutableStateOf(initial?.reps?.toString() ?: s.target.reps?.toString().orEmpty()) }
        var kg by remember(selected) { mutableStateOf(decimalText(initial?.kg ?: s.target.kg ?: plan.suggestedWeight(e,s))) }
        var rpe by remember(selected) { mutableStateOf(decimalText(initial?.rpe)) }
        var note by remember(selected) { mutableStateOf(local?.note.orEmpty()) }
        val value=runCatching { Actual(reps.toInt(),requireNotNull(PlanParser.decimal(kg)),if(rpe.isBlank()) null else requireNotNull(PlanParser.decimal(rpe))) }.getOrNull()
        AlertDialog(onDismissRequest={edit=null},title={Text(e.name+" · "+s.index)},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.local_only),style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(reps,{reps=it.take(5)},label={Text(stringResource(R.string.reps))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
                OutlinedTextField(kg,{kg=it.take(16)},label={Text(stringResource(R.string.weight))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                OutlinedTextField(rpe,{rpe=it.take(6)},label={Text(stringResource(R.string.actual_rpe))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                OutlinedTextField(note,{note=it.take(10000)},label={Text(stringResource(R.string.set_feedback))},maxLines=3)
                if(local!=null) TextButton(onClick={onSave(session.copy(sets=session.sets-local.key,finished=false));edit=null}) { Text(stringResource(R.string.clear_local_set)) }
            }},
            confirmButton={TextButton(enabled=value!=null&&!saving,onClick={
                val actual=requireNotNull(value);val key=setKey(e,s)
                onSave(session.copy(sets=session.sets+(key to LocalSet(key,e.name,s.index,e.sets.size,actual,note,local?.video,false)),finished=false))
                edit=null;deadline=SystemClock.elapsedRealtime()+duration*1000L
            }){Text(stringResource(R.string.save_local))}},
            dismissButton={TextButton(onClick={edit=null}) { Text(stringResource(android.R.string.cancel)) }})
    }
    feedback?.let { name ->
        var content by remember(name) { mutableStateOf(if(name.isBlank()) session.notes else session.exerciseNotes[name].orEmpty()) }
        AlertDialog(onDismissRequest={feedback=null},title={Text(if(name.isBlank()) stringResource(R.string.day_feedback) else name)},
            text={OutlinedTextField(content,{content=it.take(10000)},modifier=Modifier.fillMaxWidth(),minLines=4)},
            confirmButton={TextButton(onClick={onSave(if(name.isBlank()) session.copy(notes=content) else session.copy(exerciseNotes=session.exerciseNotes+(name to content)));feedback=null},enabled=!saving){Text(stringResource(R.string.save_local))}},
            dismissButton={TextButton(onClick={feedback=null}){Text(stringResource(android.R.string.cancel))}})
    }
    if(finish) {
        var rpe by remember(session.id) { mutableStateOf(session.rpe) }
        val valid=SessionDraft(session.id,session.dayNumber,sessionRpe=PlanParser.decimal(rpe)).canFinish()
        AlertDialog(onDismissRequest={finish=false},title={Text(stringResource(R.string.finish_session))},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.finish_info),style=MaterialTheme.typography.bodySmall)
                if(completed<total) Text(stringResource(R.string.incomplete_session),color=MaterialTheme.colorScheme.error)
                OutlinedTextField(rpe,{rpe=it.take(6)},label={Text("Session RPE")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
            }
        },confirmButton={TextButton(enabled=valid&&!saving,onClick={onSave(session.copy(rpe=rpe,finished=true));finish=false}){Text(stringResource(R.string.save_local))}},
            dismissButton={TextButton(onClick={finish=false}){Text(stringResource(android.R.string.cancel))}})
    }
}

@Composable
fun ArchiveScreen(sessions:List<LocalSession>,feedbackMode:Boolean,onCopy:(String)->Unit,onShare:(LocalSet)->Unit,
                  onSave:(LocalSession)->Unit,saving:Boolean,modifier:Modifier=Modifier) {
    var expanded by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val filtered=sessions.filter { w -> query.isBlank() || w.sets.values.any { it.name.contains(query,true) } || w.block.contains(query,true) }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=16.dp)) {
        item {
            Text(stringResource(if(feedbackMode) R.string.feedback else R.string.history),style=MaterialTheme.typography.headlineSmall)
            OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.search_history))},singleLine=true,modifier=Modifier.fillMaxWidth())
            Text(stringResource(R.string.archive_info),style=MaterialTheme.typography.bodySmall)
            if(filtered.isEmpty()) Text(stringResource(R.string.no_local_workouts))
        }
        items(filtered,key={it.id}) { w ->
            Card {
                Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(w.block+" · "+w.week,style=MaterialTheme.typography.titleMedium)
                    Text(w.day+" · "+java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(java.util.Date(w.changed)),style=MaterialTheme.typography.bodySmall)
                    Text(stringResource(if(w.finished) R.string.finished_local else R.string.draft_local),style=MaterialTheme.typography.labelMedium)
                    if(w.rpe.isNotBlank()) Text("Session RPE: "+w.rpe)
                    Row {
                        TextButton(onClick={expanded=if(expanded==w.id) null else w.id}) { Text(stringResource(R.string.details)) }
                        TextButton(onClick={onCopy(w.packet())}) { Text(stringResource(R.string.copy_packet)) }
                    }
                    if(expanded==w.id) {
                        if(feedbackMode || w.notes.isNotBlank()) Text(w.packet())
                        for(s in w.sets.values) {
                            Text(s.name+" · "+s.number+"/"+s.total,style=MaterialTheme.typography.labelLarge)
                            Text(s.actual.display())
                            if(s.note.isNotBlank()) Text(s.note,style=MaterialTheme.typography.bodySmall)
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton(onClick={onCopy(s.caption())}){Text(stringResource(R.string.copy_caption))}
                                if(s.video!=null) TextButton(onClick={onShare(s)}){Text(stringResource(R.string.share_video))}
                            }
                            if(s.video!=null) Row(verticalAlignment=Alignment.CenterVertically) {
                                Checkbox(s.sent,{onSave(w.copy(sets=w.sets+(s.key to s.copy(sent=it))))},enabled=!saving)
                                Text(stringResource(R.string.manually_sent),style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
