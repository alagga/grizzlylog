package com.grizzlylog.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*

private fun LocalSet.asEntry()=FeedbackEntry(key,name,number,total,actual,note,video)
fun LocalSession.captionFor(set:LocalSet):String {
    val part=queue().parts.firstOrNull { it.id=="set:"+set.key && !it.missing }
    return part?.text ?: FeedbackWorkflow.caption(set.asEntry(),exerciseNotes[set.name].orEmpty())
}
private fun LocalSession.editableSlots():List<FeedbackSlot> {
    val source=effectiveFeedbackSlots.orEmpty()
    val keys=source.map { it.key }.toSet()
    return (source+sets.values.filter { it.key !in keys }.map { s->
        FeedbackSlot(s.key,s.name,s.number,s.total,s.key.substringBefore(':'),false,false,s.actual)
    }).distinctBy { it.key }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(sessions:List<LocalSession>,saving:Boolean,selectedId:String?,
                   onOpen:(String)->Unit,onArchive:(String,Boolean,(Boolean)->Unit)->Unit,
                   onSave:(LocalSession,(Boolean)->Unit)->Unit,onVideo:(LocalSession,LocalSet)->Unit,
                   onTrim:(LocalSession,String)->Unit,onVideoStatus:(LocalSession,FeedbackPart)->VideoExportState?,
                   onShare:(LocalSession,FeedbackPart)->Boolean,onCopy:(String)->Unit,modifier:Modifier=Modifier) {
    var folder by rememberSaveable { mutableStateOf(FeedbackPresentation.Folder.OPEN.name) }
    val overviewState=rememberLazyListState()
    val snackbar=remember { SnackbarHostState() }
    val scope=rememberCoroutineScope()
    val archivedMessage=stringResource(R.string.feedback_archived_message)
    val restoredMessage=stringResource(R.string.feedback_restored_message)
    val undoLabel=stringResource(R.string.review_undo)
    val groups=remember(sessions) { sessions.groupBy { FeedbackPresentation.folder(it.feedbackArchived,it.feedbackComplete(),it.timing.running) } }
    val session=sessions.firstOrNull { it.id==selectedId }
    if(session!=null) {
        key(session.id) {
            FeedbackDetail(session,saving,onSave,onVideo,onTrim,onVideoStatus,onShare,onCopy,modifier)
        }
        return
    }
    val current=FeedbackPresentation.Folder.valueOf(folder)
    fun archive(w:LocalSession,next:Boolean) {
        onArchive(w.id,next) { ok->
            if(ok) scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                if(snackbar.showSnackbar(if(next) archivedMessage else restoredMessage,
                    actionLabel=undoLabel,withDismissAction=true,duration=SnackbarDuration.Long)==SnackbarResult.ActionPerformed)
                    onArchive(w.id,!next) {}
            }
        }
    }
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            GrizzlyChipStrip {
                for(f in FeedbackPresentation.Folder.entries) {
                    item(key=f.name) {
                        val label=stringResource(when(f) {
                            FeedbackPresentation.Folder.OPEN->R.string.feedback_folder_open
                            FeedbackPresentation.Folder.COMPLETE->R.string.feedback_folder_complete
                            FeedbackPresentation.Folder.ARCHIVE->R.string.feedback_folder_archive
                        })
                        FilterChip(selected=current==f,onClick={folder=f.name;scope.launch { overviewState.scrollToItem(0) }},
                            label={Text("$label (${groups[f].orEmpty().size})")})
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=overviewState,verticalArrangement=Arrangement.spacedBy(8.dp),
                contentPadding=PaddingValues(start=12.dp,end=12.dp,top=6.dp,bottom=72.dp)) {
                if(groups[current].orEmpty().isEmpty()) item {
                    Text(stringResource(if(sessions.isEmpty()) R.string.no_local_workouts else R.string.feedback_folder_empty),
                        style=MaterialTheme.typography.bodyMedium,modifier=Modifier.padding(vertical=12.dp))
                }
                items(groups[current].orEmpty(),key={it.id}) { w->
                    val q=w.queue()
                    val sent=q.parts.count { q.sent(it,w.receipts) }
                    val missing=q.parts.count { it.missing || (it.missingVideo && !q.sent(it,w.receipts)) }
                    val pending=w.pendingExerciseFeedback(forSharing=true).size
                    val archived=current==FeedbackPresentation.Folder.ARCHIVE
                    val canArchive=!saving && !w.timing.running
                    FeedbackSwipeCard(canArchive,archived,{archive(w,!archived)}) {
                        Card(onClick={onOpen(w.id)},modifier=Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(w.day,style=MaterialTheme.typography.titleMedium)
                                        Text(w.block+" · "+w.week,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(painterResource(R.drawable.ic_chevron_right),null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(stringResource(if(w.feedbackComplete()) R.string.feedback_done else if(!q.known) R.string.feedback_unknown else R.string.feedback_pending),
                                    color=weekStatusColor(if(w.feedbackComplete()) WeekStatus.COMPLETE else if(!q.known) WeekStatus.UNKNOWN else WeekStatus.IN_PROGRESS),
                                    style=MaterialTheme.typography.labelLarge)
                                Text(stringResource(R.string.feedback_progress,sent,q.parts.size),style=MaterialTheme.typography.bodySmall)
                                if(missing+pending>0) Text(stringResource(R.string.feedback_missing_count,missing+pending),
                                    color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                                if(canArchive) TextButton(onClick={archive(w,!archived)},modifier=Modifier.align(Alignment.End)) {
                                    Text(stringResource(if(archived) R.string.feedback_restore else R.string.feedback_archive_action))
                                }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar,Modifier.align(Alignment.BottomCenter).padding(horizontal=12.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedbackSwipeCard(enabled:Boolean,archived:Boolean,onSwipe:()->Unit,content:@Composable ()->Unit) {
    if(!enabled) { content();return }
    val action by rememberUpdatedState(onSwipe)
    val state=rememberSwipeToDismissBoxState(confirmValueChange={ v->
        if((!archived && v==SwipeToDismissBoxValue.EndToStart) || (archived && v==SwipeToDismissBoxValue.StartToEnd)) action()
        v==SwipeToDismissBoxValue.Settled
    })
    SwipeToDismissBox(state=state,modifier=Modifier.clip(RoundedCornerShape(12.dp)),
        enableDismissFromStartToEnd=archived,enableDismissFromEndToStart=!archived,
        backgroundContent={
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal=20.dp),contentAlignment=if(archived) Alignment.CenterStart else Alignment.CenterEnd) {
                if(state.dismissDirection!=SwipeToDismissBoxValue.Settled && state.progress>.15f)
                    Icon(painterResource(if(archived) R.drawable.ic_back else R.drawable.ic_review_archive),
                        stringResource(if(archived) R.string.feedback_restore else R.string.feedback_archive_action),
                        tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }) { content() }
}

@Composable
private fun FeedbackDetail(session:LocalSession,saving:Boolean,
                   onSave:(LocalSession,(Boolean)->Unit)->Unit,onVideo:(LocalSession,LocalSet)->Unit,
                   onTrim:(LocalSession,String)->Unit,onVideoStatus:(LocalSession,FeedbackPart)->VideoExportState?,
                   onShare:(LocalSession,FeedbackPart)->Boolean,onCopy:(String)->Unit,modifier:Modifier=Modifier) {
    val w=session
    val q=w.queue()
    val queue=q
    val slots=remember(w) { w.editableSlots() }
    val pending=remember(w) { w.pendingExerciseFeedback(forSharing=true) }
    var setEditor by rememberSaveable { mutableStateOf<String?>(null) }
    var pickAfterRepair by rememberSaveable { mutableStateOf(false) }
    var choosePart by rememberSaveable { mutableStateOf<String?>(null) }
    var exerciseEditor by rememberSaveable { mutableStateOf<String?>(null) }
    var dayEditor by rememberSaveable { mutableStateOf(false) }
    var reviewBeforeShare by rememberSaveable { mutableStateOf(false) }
    var warningPart by rememberSaveable { mutableStateOf<String?>(null) }
    var warningSignature by rememberSaveable { mutableStateOf<String?>(null) }
    var warningMarkOnly by rememberSaveable { mutableStateOf(false) }
    fun editExercise(name:String) { reviewBeforeShare=name in pending;exerciseEditor=name }
    fun reviewRequired():Boolean {
        val name=pending.firstOrNull() ?: return false
        editExercise(name);return true
    }
    fun repair(slot:FeedbackSlot,video:Boolean) {
        val local=w.sets[slot.key]
        if(video && local!=null && slot.key !in w.reopenedKeys) onVideo(w,local)
        else { pickAfterRepair=video;setEditor=slot.key }
    }
    fun mark(part:FeedbackPart,checked:Boolean) {
        onSave(w.copy(receipts=if(checked) w.receipts+(part.id to part.signature) else w.receipts-part.id,restoredMediaReceipts=w.restoredMediaReceipts-part.id)) {}
    }
    fun share(part:FeedbackPart) {
        // User-approved optimistic share progress: Android chooser launch is not delivery.
        // Persist the exact content signature; the same check icon can undo it.
        if(onShare(w,part)) mark(part,true)
    }
    val next=q.parts.firstOrNull { !q.sent(it,w.receipts) }?.id
    val names=w.exerciseNotes.keys+slots.map { it.exercise }
    val exerciseByPart=remember(q,slots,names) { q.parts.associate { it.id to FeedbackPresentation.exercise(it,slots,names.toSet()) } }
    val editAnchor=remember(q,exerciseByPart) {
        q.parts.filter { exerciseByPart[it.id]!=null }.groupBy { exerciseByPart[it.id]!! }
            .mapValues { (_,parts)->(parts.firstOrNull { it.video!=null } ?: parts.first()).id }
    }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(horizontal=12.dp,vertical=8.dp)) {
        item(key="summary") {
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(w.block+" · "+w.week,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.feedback_progress,q.parts.count { q.sent(it,w.receipts) },q.parts.size),style=MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.feedback_share_info),style=MaterialTheme.typography.bodySmall)
                if(!q.known) Text(stringResource(R.string.feedback_legacy_info),style=MaterialTheme.typography.bodySmall)
            }
        }
        if(pending.isNotEmpty()) item(key="pending-title") {
            Text(stringResource(R.string.feedback_review_title),style=MaterialTheme.typography.titleSmall)
        }
        items(pending,key={"review:"+it}) { name->
            OutlinedCard(onClick={editExercise(name)},enabled=!saving,modifier=Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(name,style=MaterialTheme.typography.titleSmall)
                        Text(w.exerciseNotes[name].orEmpty().ifBlank { stringResource(R.string.feedback_status_pending) },style=MaterialTheme.typography.bodySmall)
                    }
                    Icon(painterResource(R.drawable.ic_chevron_right),null)
                }
            }
        }
        if(q.parts.isEmpty()) item(key="empty") {
            Text(stringResource(R.string.feedback_no_items),style=MaterialTheme.typography.bodySmall)
        } else item(key="messages-title") {
            Text(stringResource(R.string.feedback_send_title),style=MaterialTheme.typography.titleMedium)
        }
        itemsIndexed(q.parts,key={_,part->"message:"+part.id}) { index,part->
            val done=q.sent(part,w.receipts)
            val exportState=onVideoStatus(w,part)
            val name=exerciseByPart[part.id]
            val repairSlots=remember(part,slots) { FeedbackPresentation.repairSlots(part,slots) }
            val editExerciseNote=name!=null && name !in pending && w.exerciseNotes[name].orEmpty().isNotBlank() && editAnchor[name]==part.id
            fun openRepair() {
                if(repairSlots.size>1) choosePart=part.id else repairSlots.singleOrNull()?.let { repair(it,!part.missing) }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(stringResource(R.string.feedback_step,index+1),style=MaterialTheme.typography.labelLarge,modifier=Modifier.weight(1f))
                        if(!part.missing && repairSlots.isNotEmpty()) {
                            IconButton(onClick=::openRepair,enabled=!saving,modifier=Modifier.size(48.dp)) {
                                Icon(painterResource(R.drawable.ic_workout_camera),
                                    stringResource(if(part.video!=null) R.string.replace_video else R.string.feedback_select_video),
                                    tint=if(part.missingVideo && !saving) MaterialTheme.colorScheme.error else LocalContentColor.current)
                            }
                        }
                        if(!part.missing && part.video!=null && part.id.startsWith("set:")) {
                            IconButton(onClick={onTrim(w,part.id.removePrefix("set:"))},enabled=!saving,modifier=Modifier.size(48.dp)) {
                                Icon(painterResource(R.drawable.ic_video_trim),stringResource(R.string.video_trim_title),
                                    tint=if(exportState==VideoExportState.READY) weekStatusColor(WeekStatus.COMPLETE)
                                        else if(exportState==VideoExportState.FAILED) MaterialTheme.colorScheme.error
                                        else LocalContentColor.current)
                            }
                        }
                        if(editExerciseNote || part.id=="day") {
                            IconButton(onClick={ if(part.id=="day") dayEditor=true else name?.let(::editExercise) },
                                enabled=!saving,modifier=Modifier.size(48.dp)) {
                                Icon(painterResource(R.drawable.ic_edit_note),
                                    stringResource(if(part.id=="day") R.string.feedback_edit_day else R.string.feedback_edit_exercise))
                            }
                        }
                        if(!part.missing) {
                            val green=weekStatusColor(WeekStatus.COMPLETE)
                            FilledIconButton(onClick={
                                if(!done && reviewRequired()) return@FilledIconButton
                                if(!done && part.missingVideo) { warningPart=part.id;warningSignature=part.signature;warningMarkOnly=true }
                                else mark(part,!done)
                            },enabled=!saving && (done || part.id==next),
                                colors=IconButtonDefaults.filledIconButtonColors(
                                    containerColor=if(done) green.copy(alpha=.20f) else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor=if(done) green else MaterialTheme.colorScheme.onSurfaceVariant)) {
                                Icon(painterResource(R.drawable.ic_done),stringResource(if(done) R.string.feedback_undo_mark else R.string.feedback_mark_done))
                            }
                        }
                    }
                    Text(part.text)
                    if(exportState!=null) {
                        val label=when(exportState) {
                            VideoExportState.IDLE->R.string.video_trim_saved
                            VideoExportState.PREPARING->R.string.video_preparing
                            VideoExportState.READY->R.string.video_ready
                            VideoExportState.FAILED->R.string.video_prepare_failed
                        }
                        Text(stringResource(label),style=MaterialTheme.typography.bodySmall,
                            color=if(exportState==VideoExportState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        if(exportState==VideoExportState.PREPARING) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    if(part.missing) {
                        Text(stringResource(R.string.feedback_missing_item),color=MaterialTheme.colorScheme.error)
                        if(repairSlots.isEmpty()) Text(stringResource(R.string.feedback_repair_in_training),style=MaterialTheme.typography.bodySmall)
                    }
                    if(part.missingVideo) Text(stringResource(if(done && part.id in w.restoredMediaReceipts) R.string.feedback_restored_media else if(done) R.string.feedback_sent_without_video else R.string.feedback_video_missing),
                        color=weekStatusColor(WeekStatus.IN_PROGRESS),style=MaterialTheme.typography.bodySmall)
                    if(part.missing && repairSlots.isNotEmpty()) TextButton(enabled=!saving,onClick=::openRepair) {
                        Text(stringResource(if(repairSlots.size>1) R.string.feedback_choose_required_set else R.string.edit_set))
                    }
                    if(!part.missing) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Button(onClick={
                                if(reviewRequired()) return@Button
                                if(part.missingVideo) { warningPart=part.id;warningSignature=part.signature;warningMarkOnly=false }
                                else share(part)
                            },enabled=!saving && exportState!=VideoExportState.PREPARING && (part.id==next || done),modifier=Modifier.weight(1f)) {
                                Text(stringResource(when(exportState) {
                                    VideoExportState.PREPARING->R.string.video_preparing
                                    VideoExportState.FAILED->R.string.video_prepare_retry
                                    else->if(part.video!=null) R.string.share_video else R.string.feedback_share_text
                                }))
                            }
                            TextButton(onClick={if(!reviewRequired()) onCopy(part.text)},enabled=!saving) {Text(stringResource(R.string.copy_caption))}
                        }

                    }
                }
            }
        }
    }
    val selectedPart=q.parts.firstOrNull { it.id==choosePart }
    if(selectedPart!=null) AlertDialog(onDismissRequest={choosePart=null},title={Text(stringResource(R.string.feedback_choose_required_set))},
        text={Column(Modifier.verticalScroll(rememberScrollState())) {
            FeedbackPresentation.repairSlots(selectedPart,slots).forEach { s->
                TextButton(onClick={choosePart=null;repair(s,!selectedPart.missing)},enabled=!saving,modifier=Modifier.fillMaxWidth()) {
                    val actual=w.sets[s.key]?.actual ?: s.actual
                    Text(stringResource(R.string.set_number,s.index)+(actual?.let { " · "+EntryCodec.encode(it,Prescription(null,null,null),Layout.GROUPED) }.orEmpty()))
                }
            }
        }},confirmButton={TextButton(onClick={choosePart=null}) { Text(stringResource(android.R.string.cancel)) }})
    run {
        val slot=slots.firstOrNull { it.key==setEditor }
        if(slot!=null) {
            val old=session.sets[slot.key]
            val initial=old?.actual ?: slot.actual
            var reps by rememberSaveable(session.id,slot.key) { mutableStateOf(initial?.repsText.orEmpty()) }
            var kg by rememberSaveable(session.id,slot.key) { mutableStateOf(initial?.kg?.stripTrailingZeros()?.toPlainString()?.replace('.',',').orEmpty()) }
            var rpe by rememberSaveable(session.id,slot.key) { mutableStateOf(initial?.rpe?.stripTrailingZeros()?.toPlainString()?.replace('.',',').orEmpty()) }
            val note=old?.note.orEmpty()
            val value=TrainingInputs.actual(reps,kg,rpe)
            AlertDialog(onDismissRequest={setEditor=null;pickAfterRepair=false},title={Text(slot.exercise+" · "+slot.index)},
                text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    if(slot.film) Text(stringResource(if(slot.grouped) R.string.feedback_group_requirement else R.string.feedback_film_required),color=MaterialTheme.colorScheme.error)
                    if(old==null || slot.key in session.reopenedKeys) {
                        OutlinedTextField(reps,{reps=it.take(5)},label={Text(stringResource(R.string.reps))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
                        OutlinedTextField(kg,{kg=it.take(12)},label={Text(stringResource(R.string.weight))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                        OutlinedTextField(rpe,{rpe=it.take(6)},label={Text(stringResource(R.string.actual_rpe))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                    }
                    if(note.isNotBlank()) Text(note,style=MaterialTheme.typography.bodyMedium)
                }},confirmButton={TextButton(enabled=value!=null&&!saving,onClick={
                    val v=LocalSet(slot.key,slot.exercise,slot.index,slot.total,requireNotNull(value),note,session.videoFor(slot.key),false)
                    onSave(session.confirmSet(v.key,v,slot.exercise)) { if(it) { setEditor=null;if(pickAfterRepair) { pickAfterRepair=false;onVideo(session,v) } } }
                }){Text(stringResource(R.string.save_local))}},
                dismissButton={TextButton(onClick={setEditor=null;pickAfterRepair=false}){Text(stringResource(android.R.string.cancel))}})
        }
        if(exerciseEditor!=null || dayEditor) {
            val name=exerciseEditor
            val existing=if(name==null) session.notes else session.exerciseNotes[name].orEmpty()
            val legacy=name!=null && session.sets.values.any { it.name==name && it.note.isNotBlank() }
            var note by rememberSaveable(session.id,name,dayEditor) { mutableStateOf(existing) }
            fun close() { exerciseEditor=null;dayEditor=false;reviewBeforeShare=false }
            fun persist(status:String?) {
                val updated=if(name==null) session.copy(notes=note) else session.copy(exerciseNotes=session.exerciseNotes+(name to note),
                    feedbackReviews=if(status!=null) session.feedbackReviews+(name to status)
                        else if(note.isNotBlank() && session.feedbackReviews[name]=="confirmed") session.feedbackReviews
                        else session.feedbackReviews-name)
                onSave(updated) { if(it) close() }
            }
            AlertDialog(onDismissRequest={close()},title={Text(name ?: stringResource(R.string.day_feedback))},
                text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(reviewBeforeShare) Text(stringResource(R.string.feedback_review_prompt))
                    OutlinedTextField(note,{note=it.take(10000)},minLines=4)
                    if(reviewBeforeShare && existing.isBlank() && note.isBlank() && !legacy) TextButton(onClick={persist("declined")},enabled=!saving) { Text(stringResource(R.string.feedback_decline)) }
                }},
                confirmButton={TextButton(enabled=!saving && (!reviewBeforeShare || note.isNotBlank() || legacy),onClick={persist(if(reviewBeforeShare) "confirmed" else null)}) {Text(stringResource(R.string.save_local))}},
                dismissButton={TextButton(onClick={close()}){Text(stringResource(android.R.string.cancel))}})
        }
        val warning=queue.parts.firstOrNull { it.id==warningPart && it.signature==warningSignature && it.missingVideo && !it.missing }
        if(warning!=null) AlertDialog(onDismissRequest={warningPart=null;warningSignature=null},
            title={Text(stringResource(R.string.feedback_video_missing))},
            text={Text(stringResource(if(warningMarkOnly) R.string.feedback_waive_mark_info else R.string.feedback_waive_share_info))},
            confirmButton={TextButton(enabled=!saving,onClick={
                if(warningMarkOnly) {
                    onSave(session.copy(receipts=session.receipts+(warning.id to warning.signature),restoredMediaReceipts=session.restoredMediaReceipts-warning.id)) { ok->
                        if(ok) { warningPart=null;warningSignature=null }
                    }
                } else {
                    warningPart=null;warningSignature=null
                    share(warning)
                }
            }) {Text(stringResource(if(warningMarkOnly) R.string.feedback_shared else R.string.feedback_share_without_video))}},
            dismissButton={TextButton(onClick={warningPart=null;warningSignature=null}) {Text(stringResource(android.R.string.cancel))}})
    }
}
