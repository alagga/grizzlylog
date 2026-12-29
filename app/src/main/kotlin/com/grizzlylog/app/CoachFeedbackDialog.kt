package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** The same local-only editor in Training and Feedback. All fields are
 * independent; editing a note never creates an actual or marks a set done. */
@Composable
fun CoachFeedbackDialog(session:LocalSession,name:String?,review:Boolean,allowLater:Boolean,saving:Boolean,
                       onClose:()->Unit,onSave:(LocalSession)->Unit,singleKey:String?=null) {
    val slots=remember(session,name,singleKey) { name?.let(session::feedbackEditorSlots).orEmpty().filter { singleKey==null || it.key==singleKey } }
    val keys=slots.map { it.key }
    val initial=if(name==null) session.notes else session.exerciseNotes[name].orEmpty()
    var overall by rememberSaveable(session.id,name) { mutableStateOf(initial) }
    var setNotes by rememberSaveable(session.id,name,keys) {
        mutableStateOf(ArrayList(keys.map(session::setFeedback)))
    }
    val hasText=overall.isNotBlank() || setNotes.any { it.isNotBlank() }
    fun persist(status:String?) {
        val updated=if(name==null) session.copy(notes=overall)
        else session.saveExerciseFeedback(name,overall,keys.zip(setNotes).toMap(),
            status ?: session.feedbackReviews[name]?.takeIf { it=="confirmed" && hasText })
        onSave(updated)
    }
    AlertDialog(onDismissRequest={if(!saving && (!review || !allowLater)) onClose()},
        title={
            Column(verticalArrangement=Arrangement.spacedBy(3.dp)) {
                FeatureTitle(name ?: stringResource(R.string.day_feedback),R.string.help_feedback)
                if(name!=null) Text(stringResource(R.string.coach_feedback),
                    style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text={Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(review) Text(stringResource(R.string.feedback_review_prompt),style=MaterialTheme.typography.bodySmall)
            slots.forEachIndexed { index,slot->
                key(slot.key) {
                    OutlinedTextField(setNotes[index],{ text->setNotes=ArrayList(setNotes).apply { set(index,text.take(10000)) }},
                        label={Text(stringResource(R.string.feedback_set_label,slot.index,slot.total))},
                        modifier=Modifier.fillMaxWidth(),enabled=!saving,minLines=1)
                }
            }
            if(singleKey==null) OutlinedTextField(overall,{overall=it.take(10000)},modifier=Modifier.fillMaxWidth(),enabled=!saving,
                label=if(name!=null) ({Text(stringResource(R.string.exercise_feedback))}) else null,minLines=if(name==null) 4 else 2)
            if(review && allowLater) TextButton(onClick={persist("later")},enabled=!saving) {Text(stringResource(R.string.feedback_later))}
            if(review && !hasText) TextButton(onClick={persist("declined")},enabled=!saving) {Text(stringResource(R.string.feedback_decline))}
        }},
        confirmButton={TextButton(enabled=!saving && (!review || hasText),onClick={persist(if(review) "confirmed" else null)}) {
            Text(stringResource(R.string.save_device_only))
        }},
        dismissButton={if(!review || !allowLater) TextButton(enabled=!saving,onClick={if(singleKey==null) onClose() else persist(null)}) {Text(stringResource(if(singleKey!=null) R.string.feedback_later else android.R.string.cancel))}})
}
