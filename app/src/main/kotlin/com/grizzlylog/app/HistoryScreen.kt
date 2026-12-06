package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*

data class HistoryEntry(val id:String,val name:String,val block:String,val week:String,val day:String,
                        val index:Int,val total:Int,val actual:Actual,val date:Long?,val local:Boolean)

fun historyEntries(sessions:List<LocalSession>,block:String,days:List<TrainingDayItem>):List<HistoryEntry> {
    val local=sessions.flatMap { w->w.sets.values.map { s->HistoryEntry(w.id+":"+s.key,s.name,w.block,w.week,w.day,s.number,s.total,s.actual,w.timing.endedAt ?: w.timing.startedAt,true) } }
    val imported=days.flatMap { d->d.plan.exercises.flatMap { e->e.sets.mapNotNull { s->
        val k=e.row.toString()+":"+s.index
        val a=s.actual
        if(a==null || d.session?.sets?.containsKey(k)==true) null
        else HistoryEntry("import:"+d.context+":"+k,e.name,block,d.plan.week.label,d.plan.day.title,s.index,e.sets.size,a,null,false)
    } } }
    return local+imported
}
@Composable
fun HistoryScreen(sessions:List<LocalSession>,block:String,days:List<TrainingDayItem>,modifier:Modifier=Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val records=remember(sessions,block,days) { historyEntries(sessions,block,days) }
    val grouped=records.groupBy { ExerciseNames.key(it.name) }
    val visible=grouped.entries.filter { (_,v)->v.any { it.name.contains(query,true) } }.sortedBy { it.value.first().name.lowercase() }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=16.dp)) {
        item {
            Text(stringResource(R.string.history),style=MaterialTheme.typography.headlineSmall)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(mode==0,{mode=0;selected=null},{Text(stringResource(R.string.history_exercises))})
                FilterChip(mode==1,{mode=1;selected=null},{Text(stringResource(R.string.history_sessions))})
            }
            OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.search_history))},singleLine=true,modifier=Modifier.fillMaxWidth())
            Text(stringResource(R.string.history_scope),style=MaterialTheme.typography.bodySmall)
        }
        if(mode==0) {
            if(visible.isEmpty()) item { Text(stringResource(R.string.no_local_workouts)) }
            items(visible,key={it.key}) { entry->
                Card(onClick={selected=if(selected==entry.key) null else entry.key},modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(entry.value.first().name,style=MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.history_set_count,entry.value.size),style=MaterialTheme.typography.bodySmall)
                        val best=entry.value.maxOf { it.actual.kg }.stripTrailingZeros().toPlainString()
                        Text(stringResource(R.string.history_heaviest,best),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
                        if(selected==entry.key) for(s in entry.value) {
                            HorizontalDivider()
                            Text(s.block+" · "+s.week+" · "+s.day,style=MaterialTheme.typography.labelMedium)
                            Text(EntryCodec.encode(s.actual,Prescription(null,null,null),Layout.GROUPED)+" · "+stringResource(if(s.local) R.string.saved_set else R.string.from_sheet))
                        }
                    }
                }
            }
        } else {
            val visibleSessions=sessions.filter { it.block.contains(query,true) || it.day.contains(query,true) || it.sets.values.any { s->s.name.contains(query,true) } }
            if(visibleSessions.isEmpty()) item {Text(stringResource(R.string.no_local_workouts))}
            items(visibleSessions,key={it.id}) { w->
                Card(onClick={selected=if(selected==w.id) null else w.id},modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Text(w.block+" · "+w.week+" · "+w.day,style=MaterialTheme.typography.titleMedium)
                        Text(stringResource(if(w.finished) R.string.finished_local else R.string.draft_local))
                        if(w.timing.startedAt!=null) Text(stringResource(R.string.workout_duration,formatWorkoutTime(w.timing.elapsed(System.currentTimeMillis()))))
                        if(w.rpe.isNotBlank()) Text("Session RPE: "+w.rpe)
                        Text(stringResource(R.string.history_set_count,w.sets.size))
                        if(selected==w.id) w.sets.values.forEach { s->Text(s.name+" · "+EntryCodec.encode(s.actual,Prescription(null,null,null),Layout.GROUPED)) }
                    }
                }
            }
        }
    }
}
