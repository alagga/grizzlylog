package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*

@Composable
fun WeekStrip(weeks:List<WeekPreview>,selected:Int?,complete:Set<Int>,onWeek:(Int)->Unit) {
    val ordered=weeks.sortedWith(compareByDescending<WeekPreview>{it.number}.thenByDescending{it.startColumn})
    LazyRow(Modifier.fillMaxWidth(),contentPadding=PaddingValues(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        items(ordered,key={it.startColumn}) { w->
            FilterChip(selected=w.startColumn==selected,onClick={onWeek(w.startColumn)},label={Text(w.label)},
                leadingIcon=if(w.startColumn in complete) {{ Icon(painterResource(R.drawable.ic_done),stringResource(R.string.week_completed),Modifier.size(18.dp),tint=MaterialTheme.colorScheme.primary) }} else null)
        }
    }
}

@Composable
fun DayCard(item:TrainingDayItem,onOpen:()->Unit) {
    Card(onClick=onOpen,modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(item.plan.day.title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                if(item.complete) Icon(painterResource(R.drawable.ic_done),stringResource(R.string.finished_local),Modifier.size(21.dp),tint=MaterialTheme.colorScheme.primary)
                else if(item.session?.timing?.running==true) Text(stringResource(R.string.workout_running),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelSmall)
                else Text("›",style=MaterialTheme.typography.headlineSmall)
            }
            Text(item.plan.exercises.filter { !it.warmup }.joinToString(" · ") { it.name },style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.progress_sets,item.recorded,item.total),style=MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun PlanDayDetail(item:TrainingDayItem,saving:Boolean,otherRunning:Boolean,onBack:()->Unit,onStart:()->Unit,modifier:Modifier=Modifier) {
    Column(modifier.fillMaxSize().padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        TextButton(onClick=onBack){Text(stringResource(R.string.week_overview))}
        Text(item.plan.day.title,style=MaterialTheme.typography.headlineMedium)
        Text(item.plan.week.label,style=MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.progress_sets,item.recorded,item.total))
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            items(item.plan.exercises,key={it.row}) { e->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Text(e.name,style=MaterialTheme.typography.titleMedium)
                        if(e.warmup) Text(stringResource(R.string.warmup))
                        else Text(stringResource(R.string.set_count,e.count),style=MaterialTheme.typography.labelMedium)
                        for(s in e.sets) Text(stringResource(R.string.set_number,s.index)+" · "+stringResource(R.string.targets,s.reps.ifBlank{"—"},s.kg.ifBlank{"—"},s.rpe.ifBlank{"—"}),style=MaterialTheme.typography.bodySmall)
                        (listOf(e.notes)+e.sets.map { it.notes }).filter { it.isNotBlank() }.distinct().forEach { Text(it,style=MaterialTheme.typography.bodySmall) }
                        if(e.raw.isNotBlank()) Text(stringResource(R.string.raw_entry,e.raw),style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if(otherRunning && !item.complete) Text(stringResource(R.string.finish_active_first),style=MaterialTheme.typography.bodySmall)
        Button(onClick=onStart,enabled=!saving && (!otherRunning || item.complete),modifier=Modifier.fillMaxWidth()) {
            Text(stringResource(when { item.session?.timing?.running==true->R.string.resume_workout;item.complete->R.string.view_workout;else->R.string.start_workout }))
        }
        Spacer(Modifier.height(6.dp))
    }
}
