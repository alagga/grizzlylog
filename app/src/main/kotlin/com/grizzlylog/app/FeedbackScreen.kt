package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
private fun LocalSession.editableSlots():List<FeedbackSlot> =
    (feedbackSlots.orEmpty()+sets.values.filter { s->feedbackSlots.orEmpty().none { it.key==s.key } }.map { s->
        FeedbackSlot(s.key,s.name,s.number,s.total,s.key.substringBefore(':'),false,false,s.actual)
    }).distinctBy { it.key }

@Composable
fun FeedbackScreen(sessions:List<LocalSession>,saving:Boolean,
                   onSave:(LocalSession,(Boolean)->Unit)->Unit,onVideo:(LocalSession,LocalSet)->Unit,
                   onShare:(FeedbackPart)->Boolean,onCopy:(String)->Unit,modifier:Modifier=Modifier) {
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var setEditor by rememberSaveable { mutableStateOf<String?>(null) }
    var exerciseEditor by rememberSaveable { mutableStateOf<String?>(null) }
    var dayEditor by rememberSaveable { mutableStateOf(false) }
    var reviewBeforeShare by rememberSaveable { mutableStateOf(false) }
    var pendingShare by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSignature by rememberSaveable { mutableStateOf<String?>(null) }
    var warningPart by rememberSaveable { mutableStateOf<String?>(null) }
    var warningSignature by rememberSaveable { mutableStateOf<String?>(null) }
    var warningMarkOnly by rememberSaveable { mutableStateOf(false) }
    val session=sessions.firstOrNull { it.id==expanded }
    val queue=session?.queue()
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)) {
        item {
            if(sessions.isEmpty()) Text(stringResource(R.string.no_local_workouts))
        }
        items(sessions,key={it.id}) { w->
            val q=w.queue()
            val pending=w.pendingExerciseFeedback(forSharing=true)
            fun reviewRequired():Boolean {
                val name=pending.firstOrNull() ?: return false
                reviewBeforeShare=true;exerciseEditor=name;return true
            }
            val sent=q.parts.count { q.sent(it,w.receipts) }
            val missing=q.parts.count { it.missing }
            Card(onClick={expanded=if(expanded==w.id) null else w.id;setEditor=null;exerciseEditor=null;dayEditor=false;reviewBeforeShare=false;pendingShare=null;warningPart=null;warningSignature=null},
                modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Text(w.block+" · "+w.week+" · "+w.day,style=MaterialTheme.typography.titleMedium)
                    Text(stringResource(if(w.finished) R.string.finished_local else R.string.draft_local),style=MaterialTheme.typography.labelMedium)
                    Text(stringResource(if(w.feedbackComplete()) R.string.feedback_done else if(!q.known) R.string.feedback_unknown else R.string.feedback_pending),
                        color=weekStatusColor(if(w.feedbackComplete()) WeekStatus.COMPLETE else if(!q.known) WeekStatus.UNKNOWN else WeekStatus.IN_PROGRESS))
                    Text(stringResource(R.string.feedback_progress,sent,q.parts.size),style=MaterialTheme.typography.bodySmall)
                    if(missing>0) Text(stringResource(R.string.feedback_missing_count,missing),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                }
            }
            if(expanded==w.id) {
                val slots=w.editableSlots()
                val names=(slots.map { it.exercise }+w.exerciseNotes.keys).distinct()
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.feedback_edit_title),style=MaterialTheme.typography.titleMedium)
                    if(!q.known) Text(stringResource(R.string.feedback_legacy_info),style=MaterialTheme.typography.bodySmall)
                    for(name in names) {
                        val group=slots.filter { it.exercise==name }
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                Text(name,style=MaterialTheme.typography.titleMedium)
                                if(group.any { it.film && it.grouped }) Text(stringResource(R.string.feedback_group_requirement),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                                for(s in group) {
                                    val v=w.sets[s.key]
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(stringResource(R.string.set_number,s.index),style=MaterialTheme.typography.labelLarge)
                                            if(s.film&&!s.grouped) Text(stringResource(R.string.feedback_film_required),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.labelSmall)
                                            if(v!=null) {
                                                Text(EntryCodec.encode(v.actual,Prescription(null,null,null),Layout.GROUPED),style=MaterialTheme.typography.bodySmall)
                                                if(v.note.isNotBlank()) Text(v.note,style=MaterialTheme.typography.bodySmall)
                                                if(v.video!=null) Text(stringResource(R.string.feedback_video_attached),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        TextButton(onClick={setEditor=s.key},enabled=!saving){Text(stringResource(R.string.edit_set))}
                                    }
                                    if(v!=null) TextButton(onClick={onVideo(w,v)},enabled=!saving) {Text(stringResource(if(v.video==null) R.string.pick_video else R.string.replace_video))}
                                }
                                if(w.exerciseNotes[name].orEmpty().isNotBlank()) Text(w.exerciseNotes[name].orEmpty())
                                TextButton(onClick={reviewBeforeShare=name in pending;exerciseEditor=name},enabled=!saving) { Text(stringResource(R.string.exercise_feedback)) }
                            }
                        }
                    }
                    OutlinedButton(onClick={dayEditor=true},enabled=!saving,modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.day_feedback))}
                    if(w.notes.isNotBlank()) Text(w.notes)
                    Text(stringResource(R.string.feedback_send_title),style=MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.feedback_share_info),style=MaterialTheme.typography.bodySmall)
                    if(pending.isNotEmpty()) OutlinedButton(onClick={reviewRequired()},enabled=!saving,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.feedback_review_prompt)) }
                    val next=q.parts.firstOrNull { !q.sent(it,w.receipts) }?.id
                    if(q.parts.isEmpty()) Text(stringResource(R.string.feedback_no_items),style=MaterialTheme.typography.bodySmall)
                    q.parts.forEachIndexed { index,part->
                        val done=q.sent(part,w.receipts)
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Text(stringResource(R.string.feedback_step,index+1),style=MaterialTheme.typography.labelLarge,modifier=Modifier.weight(1f))
                                    if(done) Icon(painterResource(R.drawable.ic_done),stringResource(R.string.feedback_shared),tint=weekStatusColor(WeekStatus.COMPLETE))
                                }
                                Text(part.text)
                                if(part.missing) Text(stringResource(R.string.feedback_missing_item),color=MaterialTheme.colorScheme.error)
                                else {
                                    if(part.missingVideo) Text(stringResource(if(done) R.string.feedback_sent_without_video else R.string.feedback_video_missing),color=weekStatusColor(WeekStatus.IN_PROGRESS),style=MaterialTheme.typography.bodySmall)
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Button(onClick={
                                            if(reviewRequired()) return@Button
                                            if(part.missingVideo) { warningPart=part.id;warningSignature=part.signature;warningMarkOnly=false }
                                            else if(onShare(part)) { pendingShare=part.id;pendingSignature=part.signature }
                                        },enabled=!saving && (part.id==next || done),modifier=Modifier.weight(1f)) {
                                            Text(stringResource(if(part.video!=null) R.string.share_video else R.string.feedback_share_text))
                                        }
                                        TextButton(onClick={if(!reviewRequired()) onCopy(part.text)}) {Text(stringResource(R.string.copy_caption))}
                                    }
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Checkbox(checked=done,onCheckedChange={ checked->
                                            if(checked && reviewRequired()) return@Checkbox
                                            if(checked && part.missingVideo) { warningPart=part.id;warningSignature=part.signature;warningMarkOnly=true }
                                            else onSave(w.copy(receipts=if(checked) w.receipts+(part.id to part.signature) else w.receipts-part.id)) {}
                                        },enabled=!saving && (done || part.id==next))
                                        Text(stringResource(R.string.feedback_shared),style=MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if(session!=null && queue!=null) {
        val slot=session.editableSlots().firstOrNull { it.key==setEditor }
        if(slot!=null) {
            val old=session.sets[slot.key]
            val initial=old?.actual ?: slot.actual
            var reps by rememberSaveable(session.id,slot.key) { mutableStateOf(initial?.reps?.toString().orEmpty()) }
            var kg by rememberSaveable(session.id,slot.key) { mutableStateOf(initial?.kg?.stripTrailingZeros()?.toPlainString()?.replace('.',',').orEmpty()) }
            var rpe by rememberSaveable(session.id,slot.key) { mutableStateOf(initial?.rpe?.stripTrailingZeros()?.toPlainString()?.replace('.',',').orEmpty()) }
            var note by rememberSaveable(session.id,slot.key) { mutableStateOf(old?.note.orEmpty()) }
            val value=TrainingInputs.actual(reps,kg,rpe)
            AlertDialog(onDismissRequest={setEditor=null},title={Text(slot.exercise+" · "+slot.index)},
                text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    if(slot.film) Text(stringResource(if(slot.grouped) R.string.feedback_group_requirement else R.string.feedback_film_required),color=MaterialTheme.colorScheme.error)
                    if(old==null) {
                        OutlinedTextField(reps,{reps=it.take(5)},label={Text(stringResource(R.string.reps))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
                        OutlinedTextField(kg,{kg=it.take(12)},label={Text(stringResource(R.string.weight))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                        OutlinedTextField(rpe,{rpe=it.take(6)},label={Text(stringResource(R.string.actual_rpe))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                    }
                    if(note.isNotBlank()) Text(note,style=MaterialTheme.typography.bodyMedium)
                }},confirmButton={TextButton(enabled=value!=null&&!saving,onClick={
                    val v=LocalSet(slot.key,slot.exercise,slot.index,slot.total,requireNotNull(value),note,old?.video,false)
                    onSave(session.confirmSet(v.key,v,slot.exercise)) { if(it) setEditor=null }
                }){Text(stringResource(R.string.save_local))}},
                dismissButton={TextButton(onClick={setEditor=null}){Text(stringResource(android.R.string.cancel))}})
        }
        if(exerciseEditor!=null || dayEditor) {
            val name=exerciseEditor
            val existing=if(name==null) session.notes else session.exerciseNotes[name].orEmpty()
            val legacy=name!=null && session.sets.values.any { it.name==name && it.note.isNotBlank() }
            var note by rememberSaveable(session.id,name,dayEditor) { mutableStateOf(existing) }
            fun close() { exerciseEditor=null;dayEditor=false;reviewBeforeShare=false }
            fun persist(status:String?) {
                val updated=if(name==null) session.copy(notes=note) else session.copy(exerciseNotes=session.exerciseNotes+(name to note),
                    feedbackReviews=if(status==null) session.feedbackReviews-name else session.feedbackReviews+(name to status))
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
                    onSave(session.copy(receipts=session.receipts+(warning.id to warning.signature))) { ok->
                        if(ok) { warningPart=null;warningSignature=null }
                    }
                } else {
                    warningPart=null;warningSignature=null
                    if(onShare(warning)) { pendingShare=warning.id;pendingSignature=warning.signature }
                }
            }) {Text(stringResource(if(warningMarkOnly) R.string.feedback_shared else R.string.feedback_share_without_video))}},
            dismissButton={TextButton(onClick={warningPart=null;warningSignature=null}) {Text(stringResource(android.R.string.cancel))}})
        val part=queue.parts.firstOrNull { it.id==pendingShare && it.signature==pendingSignature && !it.missing }
        if(part!=null) AlertDialog(onDismissRequest={pendingShare=null;pendingSignature=null},
            title={Text(stringResource(R.string.feedback_confirm_title))},text={Text(stringResource(R.string.feedback_confirm_info))},
            confirmButton={TextButton(enabled=!saving,onClick={
                onSave(session.copy(receipts=session.receipts+(part.id to part.signature))) { if(it){pendingShare=null;pendingSignature=null} }
            }) {Text(stringResource(R.string.feedback_shared))}},
            dismissButton={TextButton(onClick={pendingShare=null;pendingSignature=null}) {Text(stringResource(R.string.feedback_not_sent))}})
    }
}
