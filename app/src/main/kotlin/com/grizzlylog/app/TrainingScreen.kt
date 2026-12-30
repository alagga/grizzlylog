package com.grizzlylog.app

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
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
private fun PlanExercise.sheetNotes()=listOf(noteText()).filter { it.isNotBlank() }

@Composable
private fun NumericCell(value:String,onChange:(String)->Unit,label:String,target:String,integer:Boolean,enabled:Boolean,modifier:Modifier=Modifier,compact:Boolean=false,bodyweight:Boolean=false) {
    val colors=MaterialTheme.colorScheme
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)) {
        if(!compact) Text(label,style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
        if(value=="BW") OutlinedCard(onClick={onChange("")},enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
            Column(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(3.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Text("BW",style=MaterialTheme.typography.titleMedium)
                FieldTarget(target)
            }
        } else BasicTextField(value=value,onValueChange={ v ->
            if(v.length<=12 && v.all { it.isDigit() || (!integer && (it==',' || it=='.')) }) onChange(v)
        },enabled=enabled,singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(integer) KeyboardType.Number else KeyboardType.Decimal),
            textStyle=MaterialTheme.typography.titleMedium.copy(color=if(enabled) colors.onSurface else colors.onSurfaceVariant.copy(alpha=.65f),textAlign=TextAlign.Center),
            cursorBrush=SolidColor(colors.primary),modifier=Modifier.fillMaxWidth().semantics { contentDescription=label },
            decorationBox={ inner ->
                Column(Modifier.fillMaxWidth().heightIn(min=48.dp).background(if(enabled) colors.surface else colors.surfaceVariant,RoundedCornerShape(9.dp))
                    .border(1.dp,colors.outlineVariant,RoundedCornerShape(9.dp)).padding(horizontal=3.dp,vertical=3.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                        if(value.isBlank()) Text("—",color=colors.onSurfaceVariant,style=MaterialTheme.typography.titleMedium)
                        inner()
                    }
                    FieldTarget(target)
                    if(bodyweight && enabled && value.isBlank()) Text("BW",style=MaterialTheme.typography.labelSmall,color=colors.primary,
                        modifier=Modifier.clickable { onChange("BW") }.padding(horizontal=8.dp,vertical=4.dp).semantics { contentDescription=label+" BW" })
                }
            })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SetEditor(plan:PlannedDay,e:PlanExercise,s:PlanSet,session:LocalSession,saving:Boolean,
                      onSave:(LocalSession,(Boolean)->Unit)->Unit,onRest:()->Unit,onRequired:(String)->Unit,
                      onVideo:(LocalSession,String)->Unit,onShare:(LocalSet)->Unit,onCopy:(String)->Unit,
                      onEvent:(String)->Unit,priorActual:Actual?=null,priorSuppressed:Boolean=false,compact:Boolean=false) {
    val k=setKey(e,s)
    val local=session.sets[k]
    val initial=local?.actual ?: s.actual
    val suggested=plan.suggestedWeight(e,s)
    val sourceMarker=s.measurement?.takeIf { it.completionMarker }
    val initialReps=if(sourceMarker!=null && local==null) decimalText(sourceMarker.reps).ifBlank { s.target.reps?.toString().orEmpty() } else initial?.repsText ?: s.target.reps?.toString().orEmpty()
    val shared=WorkoutChecklist.suggestedSharedWeight(e,s)
    val bodyweight=ExerciseNames.bodyweightExercise(e.name)
    val weightText=if(sourceMarker!=null && local==null) decimalText(sourceMarker.kg) else decimalText(initial?.kg ?: s.target.kg ?: suggested).ifBlank { shared.orEmpty() }
    val initialKg=if(bodyweight && PlanParser.decimal(weightText)?.signum()==0) "BW" else weightText
    val initialRpe=if(sourceMarker!=null && local==null) decimalText(sourceMarker.rpe) else decimalText(TrainingInputs.defaultRpe(initial,s.target))
    var reps by rememberSaveable(session.id,k,initialReps) { mutableStateOf(initialReps) }
    var kg by rememberSaveable(session.id,k,initialKg) { mutableStateOf(initialKg) }
    var rpe by rememberSaveable(session.id,k,initialRpe) { mutableStateOf(initialRpe) }
    val candidate=TrainingInputs.actual(reps,kg,rpe)
    val checked=session.setComplete(k,s.completed)
    val canCheckEmpty=initial==null && ((kg.isBlank() && (reps.isBlank() || reps==initialReps) && (rpe.isBlank() || rpe==initialRpe)) || (sourceMarker!=null && kg==initialKg && reps==initialReps && rpe==initialRpe))
    val green=weekStatusColor(WeekStatus.COMPLETE)
    val old=plan.prior(e)?.takeIf { ExerciseNames.sameExercise(it.name,e.name) && it.layout==e.layout && !it.countMismatch && !e.countMismatch && plan.exercises.count { x->ExerciseNames.sameExercise(x.name,e.name) }==1 && plan.previous.count { x->ExerciseNames.sameExercise(x.name,e.name) }==1 }
    val prev=old?.sets?.getOrNull(s.index-1)
    val history=if(priorSuppressed) null else priorActual ?: prev?.actual
    val evidence=prev?.measurement?.takeIf { !priorSuppressed && history==null && !it.durationLoad }
    val lastReps=history?.reps ?: evidence?.reps?.toInt()
    val lastRpe=history?.rpe ?: evidence?.rpe
    val anchorReps=if(initial!=null || reps!=initialReps) RepNotation.parse(reps)?.whole else lastReps
    val anchorRpe=if(initial!=null || rpe!=initialRpe) rpe else decimalText(lastRpe)
    val before=if(priorSuppressed) "" else (priorActual ?: prev?.actual)?.let { "${it.repsText} × ${decimalText(it.kg)} kg @ ${decimalText(it.rpe).ifBlank { "—" }}" } ?: prev?.measurement?.takeIf { it.hasKnownValues }?.display().orEmpty()
    if(s.index>1 || !compact) HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
    val video=session.videoFor(k)
    val effective=session.effectiveFeedbackSlots.orEmpty().firstOrNull { it.key==k }
    val required=effective?.film ?: s.film
    val groupHasVideo=e.layout==Layout.GROUPED && e.sets.any { session.videoFor(setKey(e,it))!=null }
    val videoAction=(required && !groupHasVideo) || video!=null
    var setMenu by rememberSaveable(session.id,k) { mutableStateOf(false) }
    val group=e.row.toString()
    val originals=session.feedbackSlots.orEmpty().filter { it.group==group && it.film && !it.grouped }
    val moveSources=if(!required && e.layout==Layout.INDIVIDUAL && originals.none { it.key==k })
        originals.filter { it.key !in session.filmMoves && session.videoFor(it.key)==null } else emptyList()
    val movedFrom=session.filmMoves.entries.singleOrNull { it.value==k }?.key
    val setLabel=stringResource(R.string.set_number,s.index)
    val menuLabel=stringResource(R.string.set_options)
    @Composable fun SetOptions() {
        DropdownMenu(expanded=setMenu,onDismissRequest={setMenu=false}) {
            DropdownMenuItem(text={Text(stringResource(if(video==null) R.string.pick_video else R.string.replace_video))},
                enabled=!saving,onClick={setMenu=false;onVideo(session,k)})
            if(video!=null) DropdownMenuItem(text={Text(stringResource(R.string.remove_video))},enabled=!saving,
                onClick={setMenu=false;onSave(session.withVideo(k,null)) {}})
            for(from in moveSources) DropdownMenuItem(text={Text(stringResource(R.string.move_film_request,from.index))},enabled=!saving,
                onClick={setMenu=false;onSave(session.copy(filmMoves=session.filmMoves+(from.key to k))) { ok->if(ok) onVideo(session,k) }})
            if(movedFrom!=null) DropdownMenuItem(text={Text(stringResource(R.string.restore_film_request))},enabled=!saving,
                onClick={setMenu=false;onSave(session.copy(filmMoves=session.filmMoves-movedFrom)) {}})
            if(!checked && bodyweight) DropdownMenuItem(text={Text(stringResource(R.string.bodyweight))},enabled=!saving,
                onClick={setMenu=false;kg="BW"})
            if(!checked && RepNotation.parse(reps)!=null) {
                DropdownMenuItem(text={Text(stringResource(R.string.half_rep))},enabled=!saving && (RepNotation.parse(reps)?.whole ?: 1000)<1000,
                    onClick={setMenu=false;reps=RepNotation.parse(reps)!!.swipe(true).text})
                DropdownMenuItem(text={Text(stringResource(R.string.rough_rep))},enabled=!saving,
                    onClick={setMenu=false;reps=RepNotation.parse(reps)!!.swipe(false).text})
            }
        }
    }
    @Composable fun Camera() {
        if(videoAction) {
            val label=stringResource(if(video==null) R.string.pick_video else R.string.replace_video)
            val removeLabel=stringResource(R.string.remove_video)
            val remove:(()->Unit)?=if(video!=null) ({ onSave(session.withVideo(k,null)) {} }) else null
            Box(Modifier.size(48.dp).clip(CircleShape).combinedClickable(
                enabled=!saving,role=Role.Button,onClickLabel=label,
                onLongClickLabel=if(remove!=null) removeLabel else null,onLongClick=remove,
                onClick={onVideo(session,k)}),contentAlignment=Alignment.Center) {
                Icon(painterResource(R.drawable.ic_workout_camera),label,
                    modifier=Modifier.size(20.dp),tint=if(video!=null) green else MaterialTheme.colorScheme.error)
            }
        }
    }
    if(!compact) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        WeekChangeIcon(plan.weekChange(e,s))
        Box(Modifier.weight(1f)) {
            Text(setLabel,style=MaterialTheme.typography.titleSmall,modifier=Modifier.fillMaxWidth()
                .combinedClickable(onClickLabel=menuLabel,onLongClickLabel=menuLabel,onClick={setMenu=true},onLongClick={setMenu=true}).padding(vertical=10.dp))
            SetOptions()
        }
        Camera()
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(if(compact) 4.dp else 7.dp)) {
        if(compact) Box(Modifier.width(48.dp)) {
            Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().heightIn(min=if(videoAction) 24.dp else 48.dp)
                    .combinedClickable(onClickLabel=menuLabel,onLongClickLabel=menuLabel,onClick={setMenu=true},onLongClick={setMenu=true})
                    .semantics { contentDescription=setLabel },contentAlignment=Alignment.Center) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        WeekChangeIcon(plan.weekChange(e,s))
                        Text(s.index.toString(),style=MaterialTheme.typography.labelLarge)
                    }
                }
                Camera()
            }
            SetOptions()
        }
        val editable=!saving && !checked
        val emptyChecked=checked && initial==null && sourceMarker==null && session.checked(k)
        PickerCell(reps,{reps=it},stringResource(R.string.reps_short),s.reps,TrainingInputs.repsChoices(maxOf(RepNotation.parse(reps)?.whole ?: 0,anchorReps ?: 0,s.repsRange?.high?.toInt() ?: 0).toString()),editable,Modifier.weight(1f).alpha(if(checked) .68f else 1f),allowBlank=true,compact=compact,repGestures=true,previous=anchorReps?.toString().orEmpty())
        NumericCell(if(emptyChecked) "" else kg,{kg=it},"kg",s.targetKg,false,editable,Modifier.weight(1f).alpha(if(checked) .68f else 1f),compact,bodyweight=bodyweight)
        PickerCell(if(emptyChecked) "" else rpe,{rpe=it},"RPE",s.rpe,TrainingInputs.rpeChoices,editable,Modifier.weight(1f).alpha(if(checked) .68f else 1f),allowBlank=true,compact=compact,previous=anchorRpe,rpeWheel=true)
        FilledIconButton(onClick={
            if(checked) {
                onSave(session.reopenSet(k,e.name)) { ok->if(ok) onEvent("set_reopened") }
            } else {
                val actual=candidate
                if(actual==null && !canCheckEmpty) return@FilledIconButton
                val v=actual?.let { LocalSet(k,e.name,s.index,e.sets.size,it,local?.note.orEmpty(),session.videoFor(k),false) }
                val updated=session.confirmSet(k,v,e.name)
                onSave(updated) { ok ->
                    if(ok && required && session.timing.running && !session.finished &&
                        e.name !in updated.pendingExerciseFeedback() && updated.isRequiredFeedbackKey(k)) onRequired(k)
                    if(ok) { onEvent("set_saved");if(!session.finished) onRest() }
                }
            }
        },enabled=!saving && (checked || candidate!=null || canCheckEmpty),
            colors=IconButtonDefaults.filledIconButtonColors(containerColor=if(checked) green.copy(alpha=.20f) else MaterialTheme.colorScheme.primary,
                contentColor=if(checked) green else MaterialTheme.colorScheme.onPrimary)) {
            Icon(painterResource(R.drawable.ic_done),stringResource(if(checked) R.string.reopen_set else R.string.save_set))
        }
    }
    if(before.isNotBlank()) Text(stringResource(R.string.previous_value,before),
        modifier=Modifier.padding(start=if(compact) 52.dp else 0.dp),
        style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    if(local?.note?.isNotBlank()==true) Text(local.note,style=MaterialTheme.typography.bodySmall)
}

private fun Color.luminanceCompat():Float=red*.2126f+green*.7152f+blue*.0722f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(plan:PlannedDay,session:LocalSession,links:Map<Pair<Int,Int>,List<String>>,
                  persistentNotes:Map<String,PersonalNote>,changed:Boolean,saving:Boolean,
                  onSave:(LocalSession)->Unit,onSaveResult:(LocalSession,(Boolean)->Unit)->Unit,onFinishResult:(LocalSession,(Boolean)->Unit)->Unit,onLink:(String)->Unit,
                  onVideo:(LocalSession,String)->Unit,onShare:(LocalSet)->Unit,onCopy:(String)->Unit,
                  onEvent:(String)->Unit,onPauseToggle:()->Unit,onFinished:()->Unit,modifier:Modifier=Modifier,
                  restEnabled:Boolean=true,restAsked:Boolean=true,onRestPreference:(Boolean)->Unit={},history:List<HistoryEntry> = emptyList(),noteHistory:List<WorkoutNoteHistory> = emptyList(),priorActuals:Map<String,Actual?> = emptyMap(),tabId:Int?=null,noteGrid:Grid?=null,
                  blockOrder:HistoryBlockOrder=HistoryBlockOrder.EMPTY) {
    var feedback by rememberSaveable(session.id) { mutableStateOf<String?>(null) }
    var personal by rememberSaveable(session.id) { mutableStateOf<String?>(null) }
    var finish by rememberSaveable(session.id) { mutableStateOf(false) }
    var deadline by rememberSaveable(session.id) { mutableLongStateOf(0L) }
    var seconds by remember { mutableIntStateOf(0) }
    var duration by rememberSaveable { mutableIntStateOf(120) }
    var timerMenu by remember { mutableStateOf(false) }
    var hideMessage by rememberSaveable(session.id) { mutableStateOf(false) }
    var historyRow by rememberSaveable(session.id) { mutableStateOf<Int?>(null) }
    var entireHistory by rememberSaveable(session.id) { mutableStateOf(false) }
    var singleKey by rememberSaveable(session.id) { mutableStateOf<String?>(null) }
    var feedbackReview by rememberSaveable(session.id) { mutableStateOf(false) }
    var prompted by rememberSaveable(session.id) { mutableStateOf<String?>(null) }
    val restHidden=session.restHiddenFor!=null && session.restHiddenFor==session.timing.startedAt
    val restDisplay=RestTimerPolicy.display(restAsked,restEnabled,session.timing.running,session.finished,restHidden)
    val canStartRest by rememberUpdatedState(restDisplay==RestTimerDisplay.TIMER)
    fun hideRest() {
        if(saving || session.timing.startedAt==null) return
        onSaveResult(session.copy(restHiddenFor=session.timing.startedAt)) { ok->if(ok) { deadline=0;hideMessage=true } }
    }
    val currentHide by rememberUpdatedState(newValue={hideRest()})
    LaunchedEffect(hideMessage) { if(hideMessage) { delay(6000);hideMessage=false } }
    LaunchedEffect(restDisplay) { if(restDisplay!=RestTimerDisplay.TIMER) { deadline=0;seconds=0;timerMenu=false } }
    LaunchedEffect(session.id,session.sets,session.checkedItems,session.reopenedKeys,session.feedbackReviews,saving,feedback,personal) {
        if(!saving && session.timing.running && feedback==null && personal==null) {
            val pending=session.pendingExerciseFeedback()
            if(prompted !in pending) prompted=null
            val name=pending.firstOrNull { it!=prompted && session.feedbackReviews[it]!="later" }
            if(name!=null) { prompted=name;feedbackReview=true;feedback=name }
        }
    }
    LaunchedEffect(deadline) {
        while(deadline>0) {
            val remaining=deadline-SystemClock.elapsedRealtime()
            seconds=((remaining+999)/1000).toInt().coerceIn(0,300)
            if(seconds==0) break
            delay(((remaining-1)%1000+1).coerceIn(1L,1000L))
        }
        if(deadline==0L) seconds=0
    }
    val total=remember(plan) { WorkoutChecklist.total(plan) }
    val completed=remember(plan,session.sets,session.checkedItems,session.reopenedKeys) { WorkoutChecklist.done(plan,session.sets.keys,session.checkedItems,session.reopenedKeys) }
    Column(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(session.block+" · "+session.week,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.weight(1f))
            if(session.timing.running) TextButton(onClick=onPauseToggle,enabled=!saving) {
                Icon(painterResource(if(session.timing.paused) R.drawable.ic_workout_play else R.drawable.ic_workout_pause),null,Modifier.size(18.dp));Spacer(Modifier.width(4.dp))
                Text(stringResource(if(session.timing.paused) R.string.workout_resume else R.string.workout_pause))
            }
            TextButton(onClick={finish=true},enabled=!saving,colors=ButtonDefaults.textButtonColors(contentColor=if(session.finished) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)) {
                if(!session.finished) { Icon(painterResource(R.drawable.ic_workout_close),null,Modifier.size(18.dp));Spacer(Modifier.width(4.dp)) }
                Text(stringResource(if(session.finished) R.string.edit_session else R.string.finish_session_short))
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.progress_sets,completed,total),style=MaterialTheme.typography.labelMedium,modifier=Modifier.weight(1f))
            WorkoutElapsed(session)
        }
        LinearProgressIndicator(progress={if(total==0) 0f else completed.toFloat()/total},modifier=Modifier.fillMaxWidth())
        if(changed) Text(stringResource(R.string.changed_plan),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
        if(restDisplay==RestTimerDisplay.ASK) Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surfaceVariant) {
            Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(R.string.rest_ask),modifier=Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                TextButton(onClick={onRestPreference(false)}) { Text(stringResource(R.string.rest_disable)) }
                TextButton(onClick={onRestPreference(true)}) { Text(stringResource(R.string.rest_enable)) }
            }
        }
        val hideLabel=stringResource(R.string.rest_hide)
        if(restDisplay==RestTimerDisplay.TIMER) Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surfaceVariant,
            modifier=Modifier.pointerInput(session.id,session.timing.startedAt,saving) {
                var distance=0f
                detectHorizontalDragGestures(onDragStart={distance=0f},onDragEnd={if(kotlin.math.abs(distance)>72.dp.toPx()) currentHide()}) { change,amount->change.consume();distance+=amount }
            }.semantics { customActions=listOf(CustomAccessibilityAction(hideLabel) { hideRest();true }) }) {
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
        if(hideMessage && restHidden) Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant) {
            Column(Modifier.fillMaxWidth().padding(8.dp)) {
                Text(stringResource(R.string.rest_hidden),style=MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                    TextButton(onClick={onSaveResult(session.copy(restHiddenFor=null)) { if(it) hideMessage=false }},enabled=!saving){Text(stringResource(R.string.review_undo))}
                    TextButton(onClick={onRestPreference(false);hideMessage=false}) {Text(stringResource(R.string.rest_disable_permanent))}
                }
            }
        }
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=12.dp)) {
            items(plan.exercises,key={it.row}) { e ->
                val old=plan.prior(e)
                val different=old!=null && !ExerciseNames.sameExercise(e.name,old.name)
                val exerciseKey=ExerciseNames.key(e.name)
                val sourceNotes=(e.sheetNotes()+if(old!=null&&!different) old.sheetNotes() else emptyList()).filter { it.isNotBlank() }.distinct()
                val note=PersonalNote.merged(persistentNotes[exerciseKey],sourceNotes).first
                val urls=links.filterKeys { (r,col)-> (r==e.row || e.sets.any { it.row==r }) && (col<3 || col==plan.week.startColumn+5) }.values.flatten().distinct()
                val done=if(e.warmup) session.setComplete(WorkoutChecklist.key(e),e.completionMarker) else e.sets.isNotEmpty() && e.sets.all { s->session.setComplete(setKey(e,s),s.completed) }
                OutlinedCard(Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),border=BorderStroke(1.dp,if(done) weekStatusColor(WeekStatus.COMPLETE).copy(alpha=.55f) else MaterialTheme.colorScheme.outlineVariant),
                    colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Surface(color=MaterialTheme.colorScheme.primary.copy(alpha=.09f),modifier=Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(horizontal=8.dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(0.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        WeekChangeIcon(plan.weekChange(e))
                                        Text(e.label.title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                                    }
                                    if(e.label.detail.isNotBlank()) Text(e.label.detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    if(e.warmup) Text(stringResource(R.string.warmup),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if(done) Icon(painterResource(R.drawable.ic_done),stringResource(R.string.workout_completed),tint=weekStatusColor(WeekStatus.COMPLETE))
                                IconButton(onClick={entireHistory=false;historyRow=e.row}) { Icon(painterResource(R.drawable.ic_nav_history),stringResource(R.string.exercise_history)) }
                                if(!e.warmup) IconButton(onClick={feedbackReview=done && e.sets.any { it.film };feedback=e.name},enabled=!saving) {
                                    val status=session.feedbackReviews[e.name]
                                    val pending=done && e.sets.any { it.film } && status !in setOf("confirmed","declined")
                                    val hasText=session.hasExerciseFeedback(e.name)
                                    val icon=when {
                                        status=="confirmed" -> R.drawable.ic_feedback_done
                                        status=="declined" -> R.drawable.ic_feedback_declined
                                        pending -> R.drawable.ic_feedback_pending
                                        else -> R.drawable.ic_nav_feedback
                                    }
                                    val label=when {
                                        status=="confirmed" -> R.string.feedback_status_confirmed
                                        status=="declined" -> R.string.feedback_status_declined
                                        pending -> R.string.feedback_status_pending
                                        hasText -> R.string.feedback_status_draft
                                        else -> R.string.exercise_feedback
                                    }
                                    val tint=when {
                                        status=="confirmed" -> weekStatusColor(WeekStatus.COMPLETE)
                                        pending -> weekStatusColor(WeekStatus.IN_PROGRESS)
                                        hasText -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Icon(painterResource(icon),stringResource(label),tint=tint)
                                }
                                if(urls.isNotEmpty()) {
                                    var linkMenu by remember { mutableStateOf(false) }
                                    Box {
                                        IconButton(onClick={if(urls.size==1) onLink(urls.first()) else linkMenu=true}) { Icon(painterResource(R.drawable.ic_external_link),stringResource(R.string.open_link)) }
                                        DropdownMenu(expanded=linkMenu,onDismissRequest={linkMenu=false}) { urls.forEach { url->DropdownMenuItem(text={Text(url,maxLines=2)},onClick={linkMenu=false;onLink(url)}) } }
                                    }
                                }
                            }
                        }
                        Column(Modifier.padding(horizontal=8.dp,vertical=2.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                        if(e.warmup) Row(verticalAlignment=Alignment.CenterVertically) {
                            Checkbox(checked=done,onCheckedChange={onSaveResult(session.toggleCheck(WorkoutChecklist.key(e))) { ok->if(ok) onEvent("warmup_checked") }},enabled=!saving)
                            Text(stringResource(R.string.warmup_done))
                        }
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(note.ifBlank { stringResource(R.string.personal_notes) },style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f).clickable(enabled=!saving) { personal=e.name })
                            IconButton(onClick={personal=e.name},enabled=!saving) { Icon(painterResource(R.drawable.ic_edit_note),stringResource(R.string.edit_note)) }
                        }
                        if(old!=null && different && ((old.raw.isNotBlank() && old.sharedWeight==null) || old.sets.any { it.actual!=null || (it.rawActual.isNotBlank() && it.coachWeight.isBlank()) })) {
                            Surface(color=MaterialTheme.colorScheme.surfaceVariant,shape=MaterialTheme.shapes.small) {
                                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                    Text(stringResource(R.string.previous_replacement),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelMedium)
                                    Text(old.label.title,style=MaterialTheme.typography.titleSmall)
                                    if(old.label.detail.isNotBlank()) Text(old.label.detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    old.sets.forEach { s->(s.actual?.display() ?: s.rawActual.takeIf { s.coachWeight.isBlank() }.orEmpty()).takeIf { it.isNotBlank() }?.let { Text(s.index.toString()+": "+it,style=MaterialTheme.typography.bodySmall) } }
                                    if(old.raw.isNotBlank() && old.sharedWeight==null) Text(old.raw,style=MaterialTheme.typography.bodySmall)
                                    Text(stringResource(R.string.replacement_explanation),style=MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if(e.sets.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val compact=maxWidth>=280.dp && LocalDensity.current.fontScale<=1.2f
                            Column(verticalArrangement=Arrangement.spacedBy(if(compact) 3.dp else 6.dp)) {
                                if(compact) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Text(stringResource(R.string.set_short),style=MaterialTheme.typography.labelSmall,modifier=Modifier.width(48.dp),textAlign=TextAlign.Center)
                                    for(label in listOf(stringResource(R.string.reps_short),"kg","RPE")) Text(label,style=MaterialTheme.typography.labelSmall,modifier=Modifier.weight(1f),textAlign=TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(48.dp))
                                }
                                for(s in e.sets) key(session.id,e.row,s.index) {
                                    SetEditor(plan,e,s,session,saving,onSaveResult,
                                        {if(canStartRest) { deadline=SystemClock.elapsedRealtime()+duration*1000L;onEvent("timer_started") }}, { k->singleKey=k;feedbackReview=false;feedback=e.name },onVideo,onShare,onCopy,onEvent,priorActuals[setKey(e,s)],setKey(e,s) in priorActuals && priorActuals[setKey(e,s)]==null,compact)
                                }
                            }
                        }
                        }
                    }
                }
            }
            item {
                if(session.notes.isNotBlank()) Text(session.notes,style=MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick={feedbackReview=false;feedback=""},enabled=!saving,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.day_feedback)) }
                Button(onClick={finish=true},enabled=!saving,modifier=Modifier.fillMaxWidth()) { Text(stringResource(if(session.finished) R.string.edit_session else R.string.finish_session)) }
            }
        }
    }
    personal?.let { name ->
        val k=ExerciseNames.key(name)
        val exercise=plan.exercises.singleOrNull { it.name==name }
        val previous=exercise?.let { plan.prior(it) }?.takeIf { ExerciseNames.sameExercise(it.name,name) }
        val source=exercise?.sheetNotes().orEmpty()+previous?.sheetNotes().orEmpty()
        val merged=PersonalNote.merged(persistentNotes[k],source)
        val currentBaseline=exercise?.let { e->noteGrid?.let { NoteWritePreview.capture(plan,e,it) } }
        val openedBaseline=remember(session.id,name) { currentBaseline }
        var content by rememberSaveable(session.id,name) { mutableStateOf(merged.first) }
        var expanded by rememberSaveable(session.id,name) { mutableStateOf(false) }
        val rows=remember(expanded,noteHistory,k,session.id,session.block,session.week,blockOrder,tabId) {
            if(!expanded) emptyList() else noteHistory.filter { it.key==k && ((it.revision && it.sessionId==session.id) || earlierWorkout(it.block,it.week,session.block,session.week,blockOrder,tabId)) }.sortedWith(compareBy<WorkoutNoteHistory> { blockOrder.index(it.block,null) ?: Int.MAX_VALUE }
            .thenByDescending { PlanSelection.number(it.block) ?: -1 }.thenByDescending { Regex("[0-9]+").find(it.week)?.value?.toIntOrNull() ?: -1 }.thenByDescending { it.updated ?: 0L })
        }
        ModalBottomSheet(
            onDismissRequest={personal=null},
            sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)
        ) {
            val focus=LocalFocusManager.current
            val inset=GrizzlyLayout.pageInset
            Column(Modifier.fillMaxWidth().imePadding().padding(horizontal=inset)) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f,fill=false),
                    contentPadding=PaddingValues(vertical=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    item {
                        FeatureTitle(stringResource(R.string.personal_notes)+" · "+name,R.string.help_train_history_body)
                    }
                    item {
                        OutlinedTextField(content,{content=it.take(10000)},modifier=Modifier.fillMaxWidth(),
                            label={Text(stringResource(R.string.current_note))},minLines=4,maxLines=8,enabled=!saving)
                    }
                    item {
                        val action=stringResource(if(expanded) R.string.hide_note_history else R.string.show_note_history)
                        val state=stringResource(if(expanded) R.string.notes_expanded else R.string.notes_collapsed)
                        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).semantics { stateDescription=state }
                            .clickable(role=Role.Button,onClickLabel=action) {
                            focus.clearFocus()
                            expanded=!expanded
                        },verticalAlignment=Alignment.CenterVertically) {
                            Text(stringResource(R.string.note_history),Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                            val tint=MaterialTheme.colorScheme.primary
                            Canvas(Modifier.size(24.dp)) {
                                val dy=if(expanded) -3.dp.toPx() else 3.dp.toPx()
                                val tip=Offset(center.x,center.y+dy)
                                for(dx in listOf(-6f,6f)) drawLine(tint,Offset(center.x+dx.dp.toPx(),center.y-dy),tip,2.dp.toPx())
                            }
                        }
                    }
                    if(expanded) {
                        if(rows.isEmpty()) item {
                            Text(stringResource(R.string.no_note_history),style=MaterialTheme.typography.bodyMedium)
                        }
                        items(rows,key={it.id}) { entry->
                            Column(Modifier.fillMaxWidth().padding(bottom=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                Text(entry.block+" · "+entry.week+" · "+entry.day,style=MaterialTheme.typography.labelMedium,
                                    color=MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(entry.text.ifBlank { "—" },style=MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp,Alignment.End)) {
                    TextButton(onClick={personal=null},enabled=!saving) { Text(stringResource(android.R.string.cancel)) }
                    Button(enabled=!saving,onClick={
                        val baseline=openedBaseline?.takeIf { it==currentBaseline }
                        onSaveResult(session.saveNote(k,PersonalNote(content,System.currentTimeMillis(),merged.second,baseline))) { if(it){personal=null;onEvent("personal_note_saved")} }
                    }) { Text(stringResource(R.string.save)) }
                }
            }
        }
    }
    historyRow?.let { row ->
        val exercise=plan.exercises.singleOrNull { it.row==row }
        if(exercise!=null) {
            val current=HistoryPosition(session.block,session.week,session.day,session.dayNumber,plan.day.headerRow,exercise.row,
                plan.exercises.count { ExerciseNames.sameExercise(it.name,exercise.name) }==1,tabId,plan.week.startColumn,plan.day.weeks.count { it.number==plan.week.number }==1)
            val groups=remember(current,exercise.name,history,entireHistory,blockOrder) {
                history.filter { ExerciseNames.sameExercise(it.name,exercise.name) && ExerciseHistoryScope.includes(it.position,current,entireHistory,blockOrder) }
                    .sortedWith(compareBy<HistoryEntry> { blockOrder.index(it.block,it.position.tabId) ?: Int.MAX_VALUE }
                        .thenByDescending { PlanSelection.number(it.block) ?: -1 }
                        .thenByDescending { ExerciseHistoryScope.weekNumber(it.week) ?: -1 }.thenByDescending { it.position.dayNumber ?: -1 }
                        .thenByDescending { it.date ?: 0L }.thenBy { it.index })
                    .groupBy { it.occurrenceId }.entries.toList()
            }
            var historyHelp by rememberSaveable(row) { mutableStateOf(false) }
            ModalBottomSheet(onDismissRequest={historyRow=null}) {
                Row(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset),verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.exercise_history)+" · "+exercise.label.title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                    IconButton(onClick={historyHelp=true}) { Icon(painterResource(R.drawable.ic_help),stringResource(R.string.help_title)) }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    FilterChip(!entireHistory,{entireHistory=false},{Text(stringResource(R.string.history_current_block))})
                    FilterChip(entireHistory,{entireHistory=true},{Text(stringResource(R.string.history_entire))})
                }
                Text(stringResource(if(entireHistory) R.string.history_entire_info else R.string.history_current_block_info),style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(horizontal=16.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max=420.dp),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(groups.isEmpty()) item { Text(stringResource(R.string.no_local_workouts)) }
                    items(groups,key={it.key}) { group->
                        val first=group.value.first()
                        Text(first.block+" · "+first.week+" · "+first.day,style=MaterialTheme.typography.labelMedium)
                        for(entry in group.value.sortedBy { it.index }) {
                            val value=entry.actual?.let { "${it.repsText} × ${decimalText(it.kg)} kg @ ${decimalText(it.rpe).ifBlank { "—" }}" } ?: entry.measurement?.display().orEmpty()
                            Text(stringResource(R.string.set_number,entry.index)+": "+value,style=MaterialTheme.typography.bodyMedium)
                        }
                        HorizontalDivider(Modifier.padding(top=6.dp))
                    }
                }
            }
            if(historyHelp) GrizzlyHelpDialog(overview=R.string.help_history,onClose={historyHelp=false})
        }
    }
    feedback?.let { name ->
        CoachFeedbackDialog(session,name.takeIf { it.isNotBlank() },feedbackReview,allowLater=true,saving=saving,
            singleKey=singleKey,onClose={singleKey=null;feedback=null;feedbackReview=false},onSave={ updated->
                onSaveResult(updated) { if(it){singleKey=null;feedback=null;feedbackReview=false;onEvent("feedback_saved")} }
            })
    }
    if(finish) {
        var rpe by rememberSaveable(session.id) { mutableStateOf(session.rpe) }
        val valid=SessionDraft(session.id,session.dayNumber,sessionRpe=PlanParser.decimal(rpe)).canFinish()
        AlertDialog(onDismissRequest={finish=false},title={FeatureTitle(stringResource(R.string.finish_session),R.string.help_training)},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.finish_info),style=MaterialTheme.typography.bodySmall)
                if(completed<total) Text(stringResource(R.string.incomplete_session),color=MaterialTheme.colorScheme.error)
                PickerCell(rpe,{rpe=it},"Session RPE","",TrainingInputs.rpeChoices,!saving,Modifier.fillMaxWidth(),rpeWheel=true)
            }
        },confirmButton={TextButton(enabled=valid&&!saving,onClick={
            onFinishResult(session.copy(rpe=rpe,finished=true,timing=session.timing.finish(System.currentTimeMillis()))) { if(it){finish=false;onEvent("session_finished");onFinished()} }
        }){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick={finish=false}){Text(stringResource(android.R.string.cancel))}})
    }
}


/** Isolate the per-second chronometer invalidation from the exercise list. */
@Composable private fun WorkoutElapsed(session:LocalSession) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.id,session.timing) {
        now=System.currentTimeMillis()
        while(session.timing.running && !session.timing.paused) { delay(1000);now=System.currentTimeMillis() }
    }
    Text(stringResource(R.string.workout_duration,formatWorkoutTime(session.timing.elapsed(now))),
        style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
}
