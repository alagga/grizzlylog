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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class HistoryEntry(val id:String,val name:String,val block:String,val week:String,val day:String,
                        val index:Int,val total:Int,val actual:Actual?,val date:Long?,val local:Boolean,
                        val measurement:ImportedMeasurement?=null,val label:ExerciseLabel=ExerciseNames.presentation(name))

/** Current connected spreadsheet only for imported exercise statistics. Unmatched old
 * local drafts remain accessible in the workouts tab; no invented dates or merged variants. */
fun historyEntries(sessions:List<LocalSession>,sheet:String?,blocks:List<ArchivedBlock>):List<HistoryEntry> {
    val scope=sheet?.let(PlanParser::digest)
    val contexts=if(sheet==null) emptySet() else blocks.flatMap { b->b.projection.days.map { (_,p)->LocalSession.context(sheet,b.tab.id,p) } }.toSet()
    val eligible=if(scope==null) sessions else sessions.filter { it.sheetScope==scope || (it.sheetScope.isBlank() && it.context in contexts) }
    val local=eligible.flatMap { w->w.sets.values.map { s->HistoryEntry(w.id+":"+s.key,s.name,w.block,w.week,w.day,s.number,s.total,s.actual,w.timing.endedAt ?: w.timing.startedAt,true) } }
    val matched=eligible.groupBy { it.context to it.fingerprint }
    val imported=if(sheet==null) emptyList() else blocks.flatMap { b->b.projection.days.flatMap { (_,p)->
        val context=LocalSession.context(sheet,b.tab.id,p)
        val drafts=matched[context to p.fingerprint].orEmpty()
        p.exercises.flatMap { e->e.sets.mapNotNull { s->
            val k=WorkoutChecklist.key(e,s)
            val a=s.actual
            val exists=drafts.any { w->w.sets[k]?.let { v->v.name==e.name && v.number==s.index && v.total==e.sets.size }==true }
            if((a==null && s.measurement==null) || exists) null
            else HistoryEntry("import:"+context+":"+k,e.name,b.tab.name,p.week.label,p.day.title,s.index,e.sets.size,a,null,false,s.measurement,e.label)
        } }
    } }
    return local+imported
}
data class WorkoutNoteHistory(val id:String,val key:String,val block:String,val week:String,val day:String,val text:String,val updated:Long?=null,val revision:Boolean=false,val sessionId:String?=null)
fun earlierWorkout(block:String,week:String,currentBlock:String,currentWeek:String):Boolean {
    val b=PlanSelection.number(block) ?: return false
    val current=PlanSelection.number(currentBlock) ?: return false
    if(b!=current) return b<current
    val w=Regex("[0-9]+").find(week)?.value?.toIntOrNull() ?: return false
    val cw=Regex("[0-9]+").find(currentWeek)?.value?.toIntOrNull() ?: return false
    return w<cw
}
fun workoutNoteEntries(sessions:List<LocalSession>,sheet:String?,blocks:List<ArchivedBlock>):List<WorkoutNoteHistory> {
    val scope=sheet?.let(PlanParser::digest) ?: return emptyList()
    val local=sessions.filter { it.sheetScope==scope }.flatMap { session->
        session.personalNotes.map { (key,n)->WorkoutNoteHistory(session.id+":"+key,key,session.block,session.week,session.day,n.text,n.updated) }+
        session.noteRevisions.flatMap { (key,notes)->notes.mapIndexed { i,n->WorkoutNoteHistory(session.id+":"+key+":"+i,key,session.block,session.week,session.day,n.text,n.updated,true,session.id) } }
    }
    val imported=blocks.flatMap { b->b.projection.days.flatMap { (_,p)->p.exercises.mapNotNull { e->
        val note=(listOf(e.notes)+e.sets.map { it.notes }).filter { it.isNotBlank() }.distinct().joinToString("\n")
        if(note.isBlank()) null else WorkoutNoteHistory("note:"+b.tab.id+":"+p.day.headerRow+":"+p.week.startColumn+":"+e.row,ExerciseNames.key(e.name),b.tab.name,p.week.label,p.day.title,note)
    } } }
    return local+imported
}
@Composable
fun HistoryScreen(sessions:List<LocalSession>,sheet:String?,selectedTab:SheetTab?,selectedPlan:PlanProjection?,archive:ArchiveState,modifier:Modifier=Modifier,recheck:ReviewRecheck?,onRecheck:(ReviewTarget)->Unit,onExternal:(ReviewTarget)->Unit,allowTour:Boolean) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val blocks=remember(sheet,selectedTab,selectedPlan,archive.blocks,archive.sheet) {
        val map=if(archive.sheet==sheet) archive.blocks.toMutableMap() else mutableMapOf()
        if(selectedTab!=null && selectedPlan!=null) map[selectedTab.id]=ArchivedBlock(selectedTab,selectedPlan,0)
        map.values.sortedByDescending { PlanSelection.number(it.tab.name) ?: -1 }
    }
    var grouped by remember(sessions,sheet,blocks) { mutableStateOf<Map<String,List<HistoryEntry>>?>(null) }
    LaunchedEffect(sessions,sheet,blocks) {
        val result=withContext(Dispatchers.Default) { historyEntries(sessions,sheet,blocks).groupBy { ExerciseNames.historyKey(it.name) } }
        grouped=result
    }
    val visible=remember(grouped,query) { grouped.orEmpty().entries.filter { (_,v)->v.any { it.name.contains(query,true) } }.sortedBy { it.value.first().label.title.lowercase() } }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=16.dp)) {
        item {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(mode==0,{mode=0;selected=null},{Text(stringResource(R.string.history_exercises))})
                FilterChip(mode==1,{mode=1;selected=null},{Text(stringResource(R.string.history_sessions))})
            }
            OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.search_history))},singleLine=true,modifier=Modifier.fillMaxWidth())
            Text(stringResource(R.string.history_scope),style=MaterialTheme.typography.bodySmall)
            if(archive.sheet==sheet) ArchiveSummary(archive,selectedTab?.id,recheck,onRecheck,onExternal,allowTour)
        }
        if(mode==0) {
            if(grouped==null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if(visible.isEmpty()) item { Text(stringResource(R.string.no_local_workouts)) }
            for(entry in visible) {
                item(key="exercise:"+entry.key) {
                    Card(onClick={selected=if(selected==entry.key) null else entry.key},modifier=Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            val label=entry.value.firstOrNull { it.label.detail.isBlank() }?.label ?: entry.value.first().label
                            Text(label.title,style=MaterialTheme.typography.titleMedium)
                            val commonDetail=remember(entry.value) { entry.value.map { it.label.detail }.distinct().singleOrNull().orEmpty() }
                            if(commonDetail.isNotBlank()) Text(commonDetail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            val complete=remember(entry.value) { entry.value.count { it.actual!=null } }
                            Text(stringResource(R.string.history_set_count,complete),style=MaterialTheme.typography.bodySmall)
                            if(entry.value.size>complete) Text(stringResource(R.string.history_partial_count,entry.value.size-complete),style=MaterialTheme.typography.bodySmall)
                            val best=remember(entry.value) { entry.value.mapNotNull { if(it.measurement?.recordEligible!=false && (it.actual?.reps ?: 0)>0) it.actual?.kg else null }.maxOrNull()?.stripTrailingZeros()?.toPlainString() }
                            if(best!=null) Text(stringResource(R.string.history_heaviest,best),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if(selected==entry.key) items(entry.value,key={it.id}) { s->
                    Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=3.dp)) {
                        Text(s.block+" · "+s.week+" · "+s.day,style=MaterialTheme.typography.labelMedium)
                        if(s.label.detail.isNotBlank()) Text(s.label.detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        val source=s.measurement?.display() ?: s.actual?.let { EntryCodec.encode(it,Prescription(null,null,null),Layout.GROUPED) }.orEmpty()
                        Text(source+" · "+stringResource(if(s.local) R.string.saved_set else R.string.from_sheet))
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
