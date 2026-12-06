package com.grizzlylog.app

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*
import kotlinx.coroutines.delay
import java.util.Locale

private fun Actual.display():String=EntryCodec.encode(this,Prescription(null,null,null),Layout.GROUPED)
private fun decimalText(value:java.math.BigDecimal?)=value?.stripTrailingZeros()?.toPlainString()?.replace('.',',').orEmpty()
private fun setKey(e:PlanExercise,s:PlanSet)=e.row.toString()+":"+s.index
private fun PlanExercise.sheetNotes()=listOf(notes)+sets.map { it.notes }

@Composable
private fun NumericCell(value:String,onChange:(String)->Unit,label:String,target:String,integer:Boolean,enabled:Boolean,modifier:Modifier=Modifier) {
    val colors=MaterialTheme.colorScheme
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Text(label,style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
        BasicTextField(value=value,onValueChange={ v ->
            if(v.length<=12 && v.all { it.isDigit() || (!integer && (it==',' || it=='.')) }) onChange(v)
        },enabled=enabled,singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(integer) KeyboardType.Number else KeyboardType.Decimal),
            textStyle=MaterialTheme.typography.titleMedium.copy(color=colors.onSurface,textAlign=TextAlign.Center),
            cursorBrush=SolidColor(colors.primary),modifier=Modifier.fillMaxWidth().semantics { contentDescription=label },
            decorationBox={ inner ->
                Box(Modifier.fillMaxWidth().heightIn(min=46.dp).background(colors.surfaceVariant,RoundedCornerShape(9.dp))
                    .border(1.dp,colors.outlineVariant,RoundedCornerShape(9.dp)).padding(horizontal=3.dp,vertical=10.dp),
                    contentAlignment=Alignment.Center) {
                    if(value.isBlank()) Text("—",color=colors.onSurfaceVariant,style=MaterialTheme.typography.titleMedium)
                    inner()
                }
            })
        Text(target.ifBlank{"—"},style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant,textAlign=TextAlign.Center)
    }
}

@Composable
private fun SetEditor(plan:PlannedDay,e:PlanExercise,s:PlanSet,session:LocalSession,saving:Boolean,
                      onSave:(LocalSession,(Boolean)->Unit)->Unit,onRest:()->Unit,
                      onVideo:(LocalSession,LocalSet)->Unit,onShare:(LocalSet)->Unit,onCopy:(String)->Unit,
                      onEvent:(String)->Unit) {
    val k=setKey(e,s)
    val local=session.sets[k]
    val initial=local?.actual ?: s.actual
    val suggested=plan.suggestedWeight(e,s)
    val initialReps=initial?.reps?.toString() ?: s.target.reps?.toString().orEmpty()
    val initialKg=decimalText(initial?.kg ?: s.target.kg ?: suggested)
    val initialRpe=decimalText(TrainingInputs.defaultRpe(initial,s.target))
    var reps by rememberSaveable(session.id,k,initialReps) { mutableStateOf(initialReps) }
    var kg by rememberSaveable(session.id,k,initialKg) { mutableStateOf(initialKg) }
    var rpe by rememberSaveable(session.id,k,initialRpe) { mutableStateOf(initialRpe) }
    var detail by rememberSaveable(session.id,k) { mutableStateOf(false) }
    var remove by rememberSaveable(session.id,k) { mutableStateOf(false) }
    val candidate=TrainingInputs.actual(reps,kg,rpe)
    val recorded=local!=null || s.actual!=null
    val unchanged=initial!=null && candidate!=null && initial.reps==candidate.reps &&
        initial.kg.compareTo(candidate.kg)==0 && (initial.rpe?.let { r->candidate.rpe?.compareTo(r)==0 } ?: (candidate.rpe==null))
    val checked=recorded && unchanged
    val green=if(MaterialTheme.colorScheme.background.luminanceCompat()>0.5f) Color(0xFF24753B) else Color(0xFF83D49A)
    val old=plan.prior(e)?.takeIf { ExerciseNames.sameExercise(it.name,e.name) }
    val prev=old?.sets?.getOrNull(s.index-1)
    val before=prev?.actual?.display() ?: prev?.rawActual.orEmpty()
    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.set_number,s.index),style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(1f))
        if(s.film) Text(stringResource(if(e.layout==Layout.GROUPED) R.string.film_group else R.string.film),color=Color(0xFFE5484D),style=MaterialTheme.typography.labelSmall)
        if(checked) Text(stringResource(if(local!=null) R.string.saved_set else R.string.from_sheet),color=green,style=MaterialTheme.typography.labelSmall)
    }
    if(before.isNotBlank()) Text(stringResource(R.string.previous_value,before),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    if(s.ambiguousReps) Text(stringResource(R.string.ambiguous_reps),color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall)
    if(s.rawActual.isNotBlank() && s.actual==null) Text(stringResource(R.string.raw_entry,s.rawActual),style=MaterialTheme.typography.bodySmall)
    if(suggested!=null && local==null && s.actual==null) Text(stringResource(R.string.suggested_kg,decimalText(suggested)),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        NumericCell(kg,{kg=it},"kg",s.kg,false,!saving,Modifier.weight(1f))
        NumericCell(reps,{reps=it},stringResource(R.string.reps_short),s.reps,true,!saving,Modifier.weight(1f))
        NumericCell(rpe,{rpe=it},"RPE",s.rpe,false,!saving,Modifier.weight(1f))
        FilledIconButton(onClick={
            val actual=candidate ?: return@FilledIconButton
            val v=LocalSet(k,e.name,s.index,e.sets.size,actual,local?.note.orEmpty(),local?.video,false)
            onSave(session.copy(sets=session.sets+(k to v))) { ok ->
                if(ok) { onEvent("set_saved");if(!recorded && !session.finished) onRest() }
            }
        },enabled=candidate!=null&&!saving&&(!checked||local==null),
            colors=IconButtonDefaults.filledIconButtonColors(containerColor=MaterialTheme.colorScheme.primary,contentColor=MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor=if(checked) green.copy(alpha=.20f) else MaterialTheme.colorScheme.surfaceVariant,
                disabledContentColor=if(checked) green else MaterialTheme.colorScheme.onSurfaceVariant)) {
            Icon(painterResource(R.drawable.ic_done),stringResource(R.string.save_set))
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(stringResource(R.string.coach_under_fields),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.weight(1f))
        TextButton(onClick={rpe=TrainingInputs.stepRpe(rpe,-1,s.target.rpe)},enabled=!saving,contentPadding=PaddingValues(horizontal=8.dp)) {
            Text("− 0,5",style=MaterialTheme.typography.labelLarge)
        }
        TextButton(onClick={rpe=TrainingInputs.stepRpe(rpe,1,s.target.rpe)},enabled=!saving,contentPadding=PaddingValues(horizontal=8.dp)) {
            Text("+ 0,5",style=MaterialTheme.typography.labelLarge)
        }
    }
    if(local!=null) {
        if(local.note.isNotBlank()) Text(local.note,style=MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={detail=true},enabled=!saving) { Text(stringResource(R.string.set_feedback)) }
            TextButton(onClick={onVideo(session,local)},enabled=!saving) { Text(stringResource(if(local.video==null) R.string.pick_video else R.string.replace_video)) }
            if(local.video!=null) TextButton(onClick={onShare(local)},enabled=!saving) { Text(stringResource(R.string.share_video)) }
            TextButton(onClick={onCopy(local.caption())}) { Text(stringResource(R.string.copy_caption)) }
        }
        if(local.video!=null || local.sent) Row(verticalAlignment=Alignment.CenterVertically) {
            Checkbox(checked=local.sent,onCheckedChange={ sent->onSave(session.copy(sets=session.sets+(k to local.copy(sent=sent)))) { if(it) onEvent("video_sent_status_saved") } },enabled=!saving)
            Text(stringResource(R.string.manually_sent),style=MaterialTheme.typography.bodySmall)
        }
    }
    if(detail && local!=null) {
        var note by rememberSaveable(local.key,local.note) { mutableStateOf(local.note) }
        AlertDialog(onDismissRequest={detail=false},title={Text(stringResource(R.string.set_feedback))},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(note,{note=it.take(10000)},modifier=Modifier.fillMaxWidth(),minLines=3)
                TextButton(onClick={detail=false;remove=true},enabled=!saving) { Text(stringResource(R.string.clear_local_set),color=MaterialTheme.colorScheme.error) }
            }},
            confirmButton={TextButton(enabled=!saving,onClick={
                onSave(session.copy(sets=session.sets+(k to local.copy(note=note,sent=false)))) { if(it){detail=false;onEvent("set_feedback_saved")} }
            }) { Text(stringResource(R.string.save_local)) }},
            dismissButton={TextButton(onClick={detail=false}) { Text(stringResource(android.R.string.cancel)) }})
    }
    if(remove && local!=null) AlertDialog(onDismissRequest={remove=false},title={Text(stringResource(R.string.clear_local_set))},
        text={Text(stringResource(R.string.clear_local_confirm))},
        confirmButton={TextButton(onClick={onSave(session.copy(sets=session.sets-k)) { if(it){remove=false;onEvent("set_removed")} }},enabled=!saving) { Text(stringResource(R.string.clear_local_set)) }},
        dismissButton={TextButton(onClick={remove=false}) { Text(stringResource(android.R.string.cancel)) }})
}

private fun Color.luminanceCompat():Float=red*.2126f+green*.7152f+blue*.0722f

@Composable
fun WorkoutScreen(plan:PlannedDay,session:LocalSession,links:Map<Pair<Int,Int>,List<String>>,
                  persistentNotes:Map<String,PersonalNote>,changed:Boolean,saving:Boolean,
                  onSave:(LocalSession)->Unit,onSaveResult:(LocalSession,(Boolean)->Unit)->Unit,onLink:(String)->Unit,
                  onVideo:(LocalSession,LocalSet)->Unit,onShare:(LocalSet)->Unit,onCopy:(String)->Unit,
                  onEvent:(String)->Unit,onBack:()->Unit,onFinished:()->Unit,modifier:Modifier=Modifier) {
    var feedback by rememberSaveable(session.id) { mutableStateOf<String?>(null) }
    var personal by rememberSaveable(session.id) { mutableStateOf<String?>(null) }
    var finish by rememberSaveable(session.id) { mutableStateOf(false) }
    var deadline by rememberSaveable(session.id) { mutableLongStateOf(0L) }
    var seconds by remember { mutableIntStateOf(0) }
    var duration by rememberSaveable { mutableIntStateOf(120) }
    var timerMenu by remember { mutableStateOf(false) }
    LaunchedEffect(deadline) {
        while(deadline>0) {
            seconds=((deadline-SystemClock.elapsedRealtime()+999)/1000).toInt().coerceIn(0,300)
            if(seconds==0) break
            delay(250)
        }
        if(deadline==0L) seconds=0
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.id,session.timing) {
        now=System.currentTimeMillis()
        while(session.timing.running) { delay(1000);now=System.currentTimeMillis() }
    }
    val total=plan.exercises.sumOf { it.sets.size }
    val completed=plan.exercises.sumOf { e->e.sets.count { s-> session.sets.containsKey(setKey(e,s)) || s.actual!=null } }
    Column(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack,enabled=!saving) { Text(stringResource(R.string.week_overview)) }
            Text(session.block+" · "+session.week,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(plan.day.title,style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
            TextButton(onClick={finish=true},enabled=!saving) { Text(stringResource(if(session.finished) R.string.edit_session else R.string.finish_session_short)) }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.progress_sets,completed,total),style=MaterialTheme.typography.labelMedium,modifier=Modifier.weight(1f))
            Text(stringResource(R.string.workout_duration,formatWorkoutTime(session.timing.elapsed(now))),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
        }
        LinearProgressIndicator(progress={if(total==0) 0f else completed.toFloat()/total},modifier=Modifier.fillMaxWidth())
        if(changed) Text(stringResource(R.string.changed_plan),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
        Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surfaceVariant) {
            Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.rest_timer),style=MaterialTheme.typography.labelSmall)
                    Text(String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60),style=MaterialTheme.typography.titleLarge)
                }
                Box {
                    TextButton(onClick={timerMenu=true}) { Text((duration/60).toString()+" min") }
                    DropdownMenu(expanded=timerMenu,onDismissRequest={timerMenu=false}) {
                        for(s in listOf(60,120,180,300)) DropdownMenuItem(text={Text((s/60).toString()+" min")},onClick={duration=s;timerMenu=false})
                    }
                }
                TextButton(onClick={if(seconds>0){deadline=0L;onEvent("timer_stopped")} else {deadline=SystemClock.elapsedRealtime()+duration*1000L;onEvent("timer_started")}}) {
                    Text(stringResource(if(seconds>0) R.string.timer_stop else R.string.timer_start))
                }
            }
        }
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=12.dp)) {
            items(plan.exercises,key={it.row}) { e ->
                val old=plan.prior(e)
                val different=old!=null && !ExerciseNames.sameExercise(e.name,old.name)
                val exerciseKey=ExerciseNames.key(e.name)
                val note=persistentNotes[exerciseKey]?.text.orEmpty()
                val (nowNotes,oldNotes)=TrainingInputs.notes(e.sheetNotes(),old?.sheetNotes().orEmpty(),old!=null&&!different)
                Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(e.name,style=MaterialTheme.typography.titleLarge)
                        Text(if(e.warmup) stringResource(R.string.warmup) else stringResource(R.string.set_count,e.count),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        if(e.countMismatch) Text(stringResource(R.string.count_mismatch,e.count,e.sets.size),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                        if(nowNotes.isNotEmpty() || oldNotes.isNotEmpty() || note.isNotBlank()) Surface(shape=RoundedCornerShape(10.dp),color=MaterialTheme.colorScheme.surfaceVariant) {
                            Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                if(nowNotes.isNotEmpty()) { Text(stringResource(R.string.sheet_notes),style=MaterialTheme.typography.labelMedium);nowNotes.forEach { Text(it,style=MaterialTheme.typography.bodyMedium) } }
                                if(oldNotes.isNotEmpty()) { Text(stringResource(R.string.previous_notes),style=MaterialTheme.typography.labelMedium);oldNotes.forEach { Text(it,style=MaterialTheme.typography.bodySmall) } }
                                if(note.isNotBlank()) { Text(stringResource(R.string.personal_notes),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelMedium);Text(note,style=MaterialTheme.typography.bodyMedium) }
                            }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            TextButton(onClick={personal=e.name},enabled=!saving) { Text(stringResource(if(note.isBlank()) R.string.add_note else R.string.edit_note)) }
                            if(!e.warmup) TextButton(onClick={feedback=e.name},enabled=!saving) { Text(stringResource(R.string.exercise_feedback)) }
                        }
                        session.exerciseNotes[e.name]?.takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.current_feedback,it),style=MaterialTheme.typography.bodySmall) }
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
                        links.filterKeys { (r,c)-> (r==e.row || e.sets.any { it.row==r }) && (c<3 || c==plan.week.startColumn+5) }.values.flatten().distinct().forEach { url ->
                            TextButton(onClick={onLink(url)}) { Text(stringResource(R.string.open_link)) }
                        }
                        for(s in e.sets) key(session.id,e.row,s.index) {
                            SetEditor(plan,e,s,session,saving,onSaveResult,
                                {deadline=SystemClock.elapsedRealtime()+duration*1000L;onEvent("timer_started")},onVideo,onShare,onCopy,onEvent)
                        }
                    }
                }
            }
            item {
                if(session.notes.isNotBlank()) Text(session.notes,style=MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick={feedback=""},enabled=!saving,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.day_feedback)) }
                Button(onClick={finish=true},enabled=!saving,modifier=Modifier.fillMaxWidth()) { Text(stringResource(if(session.finished) R.string.edit_session else R.string.finish_session)) }
            }
        }
    }
    personal?.let { name ->
        val k=ExerciseNames.key(name)
        var content by rememberSaveable(name) { mutableStateOf(persistentNotes[k]?.text.orEmpty()) }
        AlertDialog(onDismissRequest={personal=null},title={Text(stringResource(R.string.personal_notes)+" · "+name)},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.personal_note_info),style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(content,{content=it.take(10000)},modifier=Modifier.fillMaxWidth(),minLines=4)
            }},confirmButton={TextButton(enabled=!saving,onClick={
                onSaveResult(session.copy(personalNotes=session.personalNotes+(k to PersonalNote(content,System.currentTimeMillis())))) { if(it){personal=null;onEvent("personal_note_saved")} }
            }) { Text(stringResource(R.string.save_local)) }},
            dismissButton={TextButton(onClick={personal=null}) { Text(stringResource(android.R.string.cancel)) }})
    }
    feedback?.let { name ->
        var content by rememberSaveable(name) { mutableStateOf(if(name.isBlank()) session.notes else session.exerciseNotes[name].orEmpty()) }
        AlertDialog(onDismissRequest={feedback=null},title={Text(if(name.isBlank()) stringResource(R.string.day_feedback) else name)},
            text={OutlinedTextField(content,{content=it.take(10000)},modifier=Modifier.fillMaxWidth(),minLines=4)},
            confirmButton={TextButton(onClick={
                val updated=if(name.isBlank()) session.copy(notes=content) else session.copy(exerciseNotes=session.exerciseNotes+(name to content))
                onSaveResult(updated) { if(it){feedback=null;onEvent("feedback_saved")} }
            },enabled=!saving){Text(stringResource(R.string.save_local))}},
            dismissButton={TextButton(onClick={feedback=null}){Text(stringResource(android.R.string.cancel))}})
    }
    if(finish) {
        var rpe by rememberSaveable(session.id) { mutableStateOf(session.rpe) }
        val valid=SessionDraft(session.id,session.dayNumber,sessionRpe=PlanParser.decimal(rpe)).canFinish()
        AlertDialog(onDismissRequest={finish=false},title={Text(stringResource(R.string.finish_session))},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.finish_info),style=MaterialTheme.typography.bodySmall)
                if(completed<total) Text(stringResource(R.string.incomplete_session),color=MaterialTheme.colorScheme.error)
                OutlinedTextField(rpe,{rpe=it.take(6)},label={Text("Session RPE")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                Row { TextButton(onClick={rpe=TrainingInputs.stepRpe(rpe,-1,null)}){Text("− 0,5")};TextButton(onClick={rpe=TrainingInputs.stepRpe(rpe,1,null)}){Text("+ 0,5")} }
            }
        },confirmButton={TextButton(enabled=valid&&!saving,onClick={
            onSaveResult(session.copy(rpe=rpe,finished=true,timing=session.timing.finish(System.currentTimeMillis()))) { if(it){finish=false;onEvent("session_finished");onFinished()} }
        }){Text(stringResource(R.string.save_local))}},dismissButton={TextButton(onClick={finish=false}){Text(stringResource(android.R.string.cancel))}})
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
                    Text(stringResource(if(w.finished) R.string.finished_local else if(w.timing.running) R.string.workout_running else R.string.draft_local),style=MaterialTheme.typography.labelMedium)
                    if(w.timing.startedAt!=null) Text(stringResource(R.string.workout_duration,formatWorkoutTime(w.timing.elapsed(System.currentTimeMillis()))),style=MaterialTheme.typography.bodyMedium)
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
                            if(s.video!=null || s.sent) Row(verticalAlignment=Alignment.CenterVertically) {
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
