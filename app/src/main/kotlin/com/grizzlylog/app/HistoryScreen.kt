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
                        val measurement:ImportedMeasurement?=null,val label:ExerciseLabel=ExerciseNames.presentation(name),
                        val position:HistoryPosition=HistoryPosition(block,week,day,null,null,null),val occurrenceId:String=id.substringBeforeLast(':'))

/** Current connected spreadsheet only for imported exercise statistics. Unmatched old
 * local drafts remain accessible in the workouts tab; no invented dates or merged variants. */
fun historyEntries(sessions:List<LocalSession>,sheet:String?,blocks:List<ArchivedBlock>):List<HistoryEntry> {
    val scope=sheet?.let(PlanParser::digest)
    data class Source(val tab:SheetTab,val dayNumber:Int,val plan:PlannedDay)
    val sources=if(sheet==null) emptyMap() else blocks.flatMap { b->b.projection.days.map { (n,p)->LocalSession.context(sheet,b.tab.id,p) to Source(b.tab,n,p) } }.toMap()
    val eligible=if(scope==null) sessions else sessions.filter { it.sheetScope==scope || (it.sheetScope.isBlank() && it.context in sources) }
    val matched=eligible.groupBy { it.context to it.planFingerprint }
    val local=eligible.flatMap { w->
        val source=sources[w.context]?.takeIf { it.plan.fingerprint==w.planFingerprint }
        w.sets.values.filter { it.key !in w.reopenedKeys }.map { s->
            val row=s.key.substringBefore(':').toIntOrNull()
            val e=source?.plan?.exercises?.singleOrNull { it.row==row && ExerciseNames.sameExercise(it.name,s.name) && it.sets.any { slot->WorkoutChecklist.key(it,slot)==s.key } }
            val unique=e!=null && source!=null && source.plan.exercises.count { ExerciseNames.sameExercise(it.name,e.name) }==1
            val uniqueWeek=source?.plan?.let { p->p.day.weeks.count { it.number==p.week.number }==1 } ?: false
            val occurrence=if(e!=null && matched[w.context to w.planFingerprint]?.size==1) "import:"+w.context+":"+row else w.id+":"+row
            HistoryEntry(w.id+":"+s.key,s.name,w.block,w.week,w.day,s.number,s.total,s.actual,w.timing.endedAt ?: w.timing.startedAt,true,
                position=HistoryPosition(w.block,w.week,w.day,w.dayNumber,source?.plan?.day?.headerRow,e?.row,unique,source?.tab?.id,source?.plan?.week?.startColumn,uniqueWeek),occurrenceId=occurrence)
        }
    }
    val imported=if(sheet==null) emptyList() else sources.flatMap { (context,source)->
        val p=source.plan
        val drafts=matched[context to p.fingerprint].orEmpty()
        p.exercises.flatMap { e->e.sets.mapNotNull { s->
            val k=WorkoutChecklist.key(e,s)
            val a=s.actual
            val m=s.measurement
            val exists=drafts.any { w->k in w.reopenedKeys || w.sets[k]?.let { v->v.name==e.name && v.number==s.index && v.total==e.sets.size }==true }
            if((a==null && (m==null || (m.completionMarker && !m.hasKnownValues))) || exists) null
            else HistoryEntry("import:"+context+":"+k,e.name,source.tab.name,p.week.label,p.day.title,s.index,e.sets.size,a,null,false,m,e.label,
                HistoryPosition(source.tab.name,p.week.label,p.day.title,source.dayNumber,p.day.headerRow,e.row,p.exercises.count { ExerciseNames.sameExercise(it.name,e.name) }==1,source.tab.id,p.week.startColumn,p.day.weeks.count { it.number==p.week.number }==1),"import:"+context+":"+e.row)
        } }
    }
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
        val note=e.noteText()
        if(note.isBlank()) null else WorkoutNoteHistory("note:"+b.tab.id+":"+p.day.headerRow+":"+p.week.startColumn+":"+e.row,ExerciseNames.key(e.name),b.tab.name,p.week.label,p.day.title,note)
    } } }
    return local+imported
}
@Composable
fun HistoryScreen(sessions:List<LocalSession>,sheet:String?,selectedTab:SheetTab?,selectedPlan:PlanProjection?,archive:ArchiveState,modifier:Modifier=Modifier,archived:List<StatisticsSource> = emptyList()) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val blocks=remember(sheet,selectedTab,selectedPlan,archive.blocks,archive.sheet) {
        val map=if(archive.sheet==sheet) archive.blocks.toMutableMap() else mutableMapOf()
        if(selectedTab!=null && selectedPlan!=null) map[selectedTab.id]=ArchivedBlock(selectedTab,selectedPlan,0)
        map.values.sortedByDescending { PlanSelection.number(it.tab.name) ?: -1 }
    }
    var grouped by remember(sessions,sheet,blocks,mode,archived) { mutableStateOf<Map<String,List<HistoryEntry>>?>(null) }
    LaunchedEffect(sessions,sheet,blocks,mode,archived) {
        if(mode==0) grouped=withContext(Dispatchers.Default) {
            val main=historyEntries(sessions,sheet,blocks)
            val old=archived.flatMap { historyEntries(sessions,it.id,it.blocks) }
            (main+old).distinctBy { it.id }.groupBy { ExerciseNames.historyKey(it.name) }
        }
    }
    val visible=remember(grouped,query) { grouped.orEmpty().entries.filter { (_,v)->v.any { it.name.contains(query,true) } }.sortedBy { it.value.first().label.title.lowercase() } }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=16.dp)) {
        item {
            GrizzlyChipStrip {
                item { FilterChip(mode==0,{mode=0;selected=null},{Text(stringResource(R.string.history_exercises))}) }
                item { FilterChip(mode==1,{mode=1;selected=null},{Text(stringResource(R.string.history_sessions))}) }
            }
            Column(Modifier.padding(horizontal=GrizzlyLayout.pageInset),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.search_history))},singleLine=true,modifier=Modifier.fillMaxWidth())
                Text(stringResource(R.string.history_scope),style=MaterialTheme.typography.bodySmall)
            }
        }
        if(mode==0) {
            if(grouped==null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if(visible.isEmpty()) item { Text(stringResource(R.string.no_local_workouts),modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset)) }
            for(entry in visible) {
                item(key="exercise:"+entry.key) {
                    Card(onClick={selected=if(selected==entry.key) null else entry.key},modifier=Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            val label=entry.value.firstOrNull { it.label.detail.isBlank() }?.label ?: entry.value.first().label
                            Text(label.title,style=MaterialTheme.typography.titleMedium)
                            val commonDetail=remember(entry.value) { entry.value.map { it.label.detail }.distinct().singleOrNull().orEmpty() }
                            if(commonDetail.isNotBlank()) Text(commonDetail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            val complete=remember(entry.value) { entry.value.count { it.actual!=null } }
                            Text(stringResource(R.string.history_set_count,complete),style=MaterialTheme.typography.bodySmall)
                            if(entry.value.size>complete) Text(stringResource(R.string.history_partial_count,entry.value.size-complete),style=MaterialTheme.typography.bodySmall)
                            val best=remember(entry.value) { entry.value.mapNotNull { if(it.measurement?.recordEligible!=false && it.actual?.recordEligible==true) it.actual?.kg else null }.maxOrNull()?.stripTrailingZeros()?.toPlainString() }
                            if(best!=null) Text(stringResource(R.string.history_heaviest,best),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if(selected==entry.key) items(entry.value,key={it.id}) { s->
                    Column(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=3.dp)) {
                        Text(s.block+" · "+s.week+" · "+s.day,style=MaterialTheme.typography.labelMedium)
                        if(s.label.detail.isNotBlank()) Text(s.label.detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        val source=s.measurement?.display() ?: s.actual?.let { EntryCodec.encode(it,Prescription(null,null,null),Layout.GROUPED) }.orEmpty()
                        Text(source+" · "+stringResource(if(s.local) R.string.saved_set else R.string.from_sheet))
                    }
                }
            }
        } else {
            val visibleSessions=sessions.filter { it.block.contains(query,true) || it.day.contains(query,true) || it.sets.values.any { s->s.name.contains(query,true) } }
            if(visibleSessions.isEmpty()) item {Text(stringResource(R.string.no_local_workouts),modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset))}
            items(visibleSessions,key={it.id}) { w->
                Card(onClick={selected=if(selected==w.id) null else w.id},modifier=Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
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
