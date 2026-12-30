package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.grizzlylog.core.*

@Composable
fun weekStatusColor(status:WeekStatus):Color {
    val dark=isSystemInDarkTheme()
    return when(status) {
        WeekStatus.COMPLETE -> if(dark) Color(0xFF83D49A) else Color(0xFF24753B)
        WeekStatus.IN_PROGRESS -> if(dark) Color(0xFFFFB45C) else Color(0xFFA64B00)
        WeekStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
        WeekStatus.UPCOMING -> MaterialTheme.colorScheme.outline
    }
}
fun weekStatusLabel(status:WeekStatus):Int=when(status) {
    WeekStatus.COMPLETE->R.string.week_completed
    WeekStatus.IN_PROGRESS->R.string.week_started
    WeekStatus.UNKNOWN->R.string.week_unknown
    WeekStatus.UPCOMING->R.string.week_upcoming
}
@Composable
fun WeekStrip(weeks:List<WeekPreview>,selected:Int?,statuses:Map<Int,WeekStatus>,onWeek:(Int)->Unit) {
    val ordered=weeks.sortedWith(compareByDescending<WeekPreview>{it.number}.thenByDescending{it.startColumn})
    val state=rememberLazyListState(initialFirstVisibleItemIndex=ordered.indexOfFirst { it.startColumn==selected }.coerceAtLeast(0))
    LaunchedEffect(selected,ordered.map { it.startColumn }) {
        val index=ordered.indexOfFirst { it.startColumn==selected }
        if(index>=0 && state.layoutInfo.visibleItemsInfo.none { it.index==index }) state.scrollToItem(index)
    }
    GrizzlyChipStrip(state=state) {
        items(ordered,key={it.startColumn}) { w->
            val status=statuses[w.startColumn] ?: WeekStatus.UPCOMING
            val color=weekStatusColor(status)
            val isSelected=w.startColumn==selected
            val statusLabel=stringResource(weekStatusLabel(status))
            FilterChip(selected=isSelected,onClick={onWeek(w.startColumn)},
                label={Text(w.label,fontWeight=if(isSelected) FontWeight.Medium else FontWeight.Normal)},
                border=FilterChipDefaults.filterChipBorder(enabled=true,selected=isSelected,borderColor=MaterialTheme.colorScheme.outlineVariant,selectedBorderColor=MaterialTheme.colorScheme.primary,borderWidth=1.dp,selectedBorderWidth=1.dp),
                leadingIcon={ if(status==WeekStatus.COMPLETE) Icon(painterResource(R.drawable.ic_done),stringResource(weekStatusLabel(status)),Modifier.size(18.dp),tint=color)
                    else Box(Modifier.size(9.dp).background(color,CircleShape).semantics { contentDescription=statusLabel }) },
                colors=FilterChipDefaults.filterChipColors(containerColor=if(status==WeekStatus.UPCOMING) Color.Transparent else color.copy(alpha=.10f),
                    labelColor=MaterialTheme.colorScheme.onSurface,selectedContainerColor=MaterialTheme.colorScheme.primary.copy(alpha=.16f),selectedLabelColor=MaterialTheme.colorScheme.onSurface))
        }
    }
}

@Composable
fun WeekCard(week:WeekPreview,days:List<TrainingDayItem>,publications:List<Pair<String,Publication>>,status:WeekStatus,active:Boolean,onOpen:()->Unit) {
    val color=weekStatusColor(status)
    Card(onClick=onOpen,modifier=Modifier.fillMaxWidth(),border=if(active) BorderStroke(2.dp,color) else null) {
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(week.label,style=MaterialTheme.typography.titleLarge,fontWeight=if(active) FontWeight.Bold else FontWeight.Normal,modifier=Modifier.weight(1f))
                Icon(painterResource(R.drawable.ic_chevron_right),null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(weekStatusLabel(status)),color=color,style=MaterialTheme.typography.labelMedium)
            Text(stringResource(R.string.week_progress,days.count { it.complete },days.size),style=MaterialTheme.typography.bodySmall)
            if(days.any { it.complete }) Text(stringResource(R.string.feedback_week_progress,days.count { it.session?.feedbackComplete()==true },days.count { it.complete }),style=MaterialTheme.typography.bodySmall,color=weekStatusColor(if(days.filter { it.complete }.all { it.session?.feedbackComplete()==true }) WeekStatus.COMPLETE else WeekStatus.IN_PROGRESS))
            publications.filter { it.second!=Publication.HIDDEN }.forEach { (name,pub)->
                val d=days.firstOrNull { it.plan.day.title==name }
                val state=when {
                    d?.complete==true -> WeekStatus.COMPLETE
                    d?.session?.timing?.running==true || d?.session?.sets?.isNotEmpty()==true -> WeekStatus.IN_PROGRESS
                    d?.importedFull==true || status==WeekStatus.UNKNOWN -> WeekStatus.UNKNOWN
                    d?.importedProgress==true -> WeekStatus.IN_PROGRESS
                    else -> WeekStatus.UPCOMING
                }
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).background(weekStatusColor(state),CircleShape))
                    Text(name,modifier=Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
                    Column(Modifier.weight(1.6f),horizontalAlignment=Alignment.End) {
                        val dayLabel=when {
                            pub==Publication.NEEDS_REVIEW -> R.string.unsupported
                            pub!=Publication.AVAILABLE -> R.string.not_released
                            state==WeekStatus.COMPLETE -> R.string.training_day_completed
                            else -> weekStatusLabel(state)
                        }
                        Text(stringResource(dayLabel),textAlign=TextAlign.End,style=MaterialTheme.typography.labelSmall,color=weekStatusColor(state))
                        if(d?.complete==true) Text(stringResource(if(d.session?.feedbackComplete()==true) R.string.feedback_done else R.string.feedback_pending),textAlign=TextAlign.End,style=MaterialTheme.typography.labelSmall,color=weekStatusColor(if(d.session?.feedbackComplete()==true) WeekStatus.COMPLETE else WeekStatus.IN_PROGRESS))
                    }
                }
            }
        }
    }
}

@Composable
fun DayCard(item:TrainingDayItem,onOpen:()->Unit) {
    Card(onClick=onOpen,modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(item.plan.day.title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                if(item.complete) Icon(painterResource(R.drawable.ic_done),stringResource(R.string.workout_completed),Modifier.size(21.dp),tint=weekStatusColor(WeekStatus.COMPLETE))
                else if(item.importedFull) Text(stringResource(R.string.week_unknown),style=MaterialTheme.typography.labelSmall,color=weekStatusColor(WeekStatus.UNKNOWN))
                else if(item.session?.timing?.running==true) Text(stringResource(R.string.workout_running),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelSmall)
                else Icon(painterResource(R.drawable.ic_chevron_right),null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(item.plan.exercises.filter { !it.warmup }.joinToString(" · ") { it.label.title },style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.progress_sets,item.recorded,item.total),style=MaterialTheme.typography.labelMedium,modifier=Modifier.weight(1f))
                item.sessionRpe?.let { Text(stringResource(R.string.stats_session_value,it),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary) }
            }
            if(item.complete) Text(stringResource(if(item.session?.feedbackComplete()==true) R.string.feedback_done else R.string.feedback_pending),style=MaterialTheme.typography.labelMedium,color=weekStatusColor(if(item.session?.feedbackComplete()==true) WeekStatus.COMPLETE else WeekStatus.IN_PROGRESS))
        }
    }
}

@Composable
fun PlanDayDetail(item:TrainingDayItem,saving:Boolean,otherRunning:Boolean,onStart:()->Unit,modifier:Modifier=Modifier) {
    Column(modifier.fillMaxSize().padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(item.plan.week.label,style=MaterialTheme.typography.labelMedium)
        (item.sessionRpe ?: item.plan.week.sessionRpeText.takeIf { TrainingStatistics.scalar(it)!=null })?.let { Text(stringResource(R.string.stats_session_value,it),style=MaterialTheme.typography.labelMedium) }
        if(item.plan.week.legacy) Text(stringResource(R.string.legacy_read_only),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.progress_sets,item.recorded,item.total))
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            items(item.plan.exercises,key={it.row}) { e->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            WeekChangeIcon(item.plan.weekChange(e))
                            Text(e.label.title,style=MaterialTheme.typography.titleMedium)
                        }
                        if(e.label.detail.isNotBlank()) Text(e.label.detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        if(e.warmup) Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(stringResource(R.string.warmup),modifier=Modifier.weight(1f))
                            if(item.session?.setComplete(WorkoutChecklist.key(e),e.completionMarker)==true || (item.session==null && e.completionMarker)) Icon(painterResource(R.drawable.ic_done),stringResource(R.string.source_done_marker),tint=weekStatusColor(WeekStatus.COMPLETE))
                        }
                        else if(e.count>0) Text(stringResource(R.string.set_count,e.count),style=MaterialTheme.typography.labelMedium)
                        if(e.prescriptionText.isNotBlank()) Text(stringResource(R.string.source_prescription,e.prescriptionText),style=MaterialTheme.typography.bodyMedium)
                        for(s in e.sets) {
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                WeekChangeIcon(item.plan.weekChange(e,s))
                                Text(stringResource(R.string.set_number,s.index),style=MaterialTheme.typography.labelMedium,modifier=Modifier.weight(1f))
                                Text(stringResource(if(s.durationSeconds!=null) R.string.targets_duration else R.string.targets,s.reps.ifBlank{"—"},s.targetKg.ifBlank{"—"},s.rpe.ifBlank{"—"}),style=MaterialTheme.typography.bodyMedium,modifier=Modifier.weight(2f))
                                Box(Modifier.width(20.dp)) { if(s.film) FilmIcon(e.layout==Layout.GROUPED) }
                            }
                            // Preserve historical/recorded evidence without the redundant "from sheet" label.
                            val key=WorkoutChecklist.key(e,s)
                            val reopened=key in item.session?.reopenedKeys.orEmpty()
                            val actual=if(reopened) null else item.session?.sets?.get(key)?.actual ?: s.actual
                            val measured=if(reopened) "" else actual?.let { a->
                                "${a.repsText} × ${a.kg.stripTrailingZeros().toPlainString()} kg @ ${a.rpe?.stripTrailingZeros()?.toPlainString() ?: "—"}"
                            } ?: s.measurement?.display() ?: if(item.session?.checked(key)==true) CompletionMarkers.CHECK else ""
                            if(measured.isNotBlank()) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                                Spacer(Modifier.weight(1f))
                                Text(measured,style=MaterialTheme.typography.bodySmall,modifier=Modifier.weight(2f),color=MaterialTheme.colorScheme.onSurfaceVariant)
                                Icon(painterResource(R.drawable.ic_done),stringResource(R.string.actual_values_label),Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            // Unrecognized raw entries remain in Import review.
                        }
                        e.noteText().takeIf { it.isNotBlank() }?.let { Text(it,style=MaterialTheme.typography.bodySmall) }
                        val shared=e.sharedWeight
                        if(shared!=null && e.sets.any { it.targetKg!=it.coachWeight }) Text(stringResource(R.string.source_shared_weight,e.raw),style=MaterialTheme.typography.bodySmall)
                        else if(e.warmup && e.completionMarker) Unit
                        // Unrecognized raw entries remain in Import review.
                    }
                }
            }
        }
        if(!item.plan.week.legacy && otherRunning && !item.complete) Text(stringResource(R.string.finish_active_first),style=MaterialTheme.typography.bodySmall)
        if(!item.plan.week.legacy) Button(onClick=onStart,enabled=!saving && (!otherRunning || item.complete || item.importedFull),modifier=Modifier.fillMaxWidth()) {
            Text(stringResource(when { item.session?.timing?.running==true->R.string.resume_workout;item.complete || item.importedFull->R.string.view_workout;else->R.string.start_workout }))
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** Shared root Plan empty state; demo supplies an in-memory add action. */
@Composable
fun EmptyPlanContent(onAdd:()->Unit,enabled:Boolean=true,buttonModifier:Modifier=Modifier) {
    Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.no_plan),style=MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.add_plan_info))
        Button(onClick=onAdd,enabled=enabled,modifier=Modifier.fillMaxWidth().then(buttonModifier)) {
            Text("+  "+stringResource(R.string.add_plan))
        }
    }
}

/** Canonical plain single-line workbook link, not a card or a separate archive section. */
@Composable
fun PlanRootHeader(block:String,planTitle:String,newBlocks:Int=0,onOpenLibrary:()->Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal=12.dp)) {
        Text(block,style=MaterialTheme.typography.headlineSmall)
        Box(Modifier.fillMaxWidth().clickable(role=Role.Button,onClickLabel=stringResource(R.string.settings_archives),
            onClick=onOpenLibrary).heightIn(min=32.dp),contentAlignment=Alignment.CenterStart) {
            Text(planTitle.ifBlank { stringResource(R.string.plan_library_current) },
                modifier=Modifier.horizontalScroll(rememberScrollState()).padding(vertical=4.dp),
                style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary,maxLines=1,softWrap=false)
        }
        if(newBlocks>0) Text(stringResource(R.string.new_block_notice,newBlocks),color=MaterialTheme.colorScheme.primary,
            style=MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.week_overview),style=MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun WeekChangeIcon(change:WeekChange?) {
    val label=when(change) {
        WeekChange.ADDED->R.string.week_added
        WeekChange.REPLACED->R.string.week_replaced
        WeekChange.EXTRA_SET->R.string.week_extra_set
        null->return
    }
    Icon(painterResource(R.drawable.ic_review_warning),stringResource(label),
        modifier=Modifier.padding(end=3.dp).size(16.dp),tint=weekStatusColor(WeekStatus.IN_PROGRESS))
}
