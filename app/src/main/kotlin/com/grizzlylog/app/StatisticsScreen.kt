package com.grizzlylog.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import java.text.NumberFormat

private fun formatted(n:Double?):String=n?.let { NumberFormat.getNumberInstance().apply { maximumFractionDigits=1 }.format(it) } ?: "—"

@Composable
fun StatisticsScreen(sessions:List<LocalSession>,sheet:String?,selectedTab:SheetTab?,selectedPlan:PlanProjection?,archive:ArchiveState,
                     sources:List<StatisticsSource>,loading:Boolean,importing:Boolean,importProgress:Pair<Int,Int>?,
                     canImport:Boolean,onImport:(String,String)->Unit,modifier:Modifier=Modifier) {
    var source by rememberSaveable { mutableStateOf("all") }
    var mode by rememberSaveable { mutableStateOf("overview") }
    var category by rememberSaveable { mutableStateOf(StatsCategory.MAIN.name) }
    var query by rememberSaveable { mutableStateOf("") }
    var exercise by rememberSaveable { mutableStateOf<String?>(null) }
    var range by rememberSaveable { mutableIntStateOf(30) }
    var weekly by rememberSaveable { mutableStateOf(false) }
    var importDialog by rememberSaveable { mutableStateOf(false) }
    var url by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    val blocks=remember(sheet,selectedTab,selectedPlan,archive.blocks,archive.sheet) {
        val map=if(archive.sheet==sheet) archive.blocks.toMutableMap() else mutableMapOf()
        if(selectedTab!=null && selectedPlan!=null) map[selectedTab.id]=ArchivedBlock(selectedTab,selectedPlan,0)
        map.values.toList()
    }
    var active by remember(sessions,sheet,blocks) { mutableStateOf<StatsDataset?>(null) }
    LaunchedEffect(sessions,sheet,blocks) {
        active=withContext(Dispatchers.Default) { StatisticsProjection.build(sessions,sheet,blocks) }
    }
    var combined by remember(active,sources,sheet) { mutableStateOf<Pair<StatsDataset,Int>?>(null) }
    LaunchedEffect(active,sources,sheet) {
        combined=active?.let { a->withContext(Dispatchers.Default) { TrainingStatistics.combined(a,sources.filter { it.id!=sheet }.map { it.data }) } }
    }
    val data=when(source) {
        "all"->combined?.first
        "current"->active
        else->sources.firstOrNull { it.id==source }?.data
    }
    var exercises by remember(data) { mutableStateOf<List<ExerciseStats>?>(null) }
    LaunchedEffect(data) { exercises=data?.let { withContext(Dispatchers.Default) { TrainingStatistics.exercises(it) } } }
    val selected=exercises?.firstOrNull { it.key==exercise }
    var family by rememberSaveable { mutableStateOf("all") }
    val visible=remember(exercises,category,query,family) { exercises.orEmpty().filter {
        it.category.name==category && (category!=StatsCategory.VARIANT.name || family=="all" || it.family?.name==family) &&
            (query.isBlank() || it.name.contains(query,true) || it.key.contains(query,true))
    } }
    var charts by remember(selected,weekly) { mutableStateOf<Map<StatsMetric,List<StatsPoint>>?>(null) }
    LaunchedEffect(selected,weekly) {
        charts=selected?.let { e-> withContext(Dispatchers.Default) { StatsMetric.entries.associateWith { TrainingStatistics.points(e.sets,it,weekly) } } }
    }
    var mainCards by remember(exercises) { mutableStateOf<List<Pair<ExerciseStats,List<StatsPoint>>>>(emptyList()) }
    LaunchedEffect(exercises) { mainCards=withContext(Dispatchers.Default) { exercises.orEmpty().filter { it.category==StatsCategory.MAIN }.map { it to TrainingStatistics.points(it.sets,StatsMetric.E1RM) } } }
    var sessionPoints by remember(data) { mutableStateOf<List<StatsPoint>>(emptyList()) }
    LaunchedEffect(data) { sessionPoints=withContext(Dispatchers.Default) { TrainingStatistics.sessionPoints(data?.sessions.orEmpty()) } }
    LazyColumn(modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)) {
        item {
            Column(Modifier.padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.stats_title),style=MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.stats_chronology),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(archive.syncing || loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(archive.sheet==sheet && archive.total>0) Text(stringResource(R.string.stats_blocks,blocks.size,archive.total),style=MaterialTheme.typography.labelMedium)
                if(importing) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    importProgress?.let { Text(stringResource(R.string.stats_import_progress,it.first,it.second)) }
                }
            }
        }
        item {
            GrizzlyChipStrip {
                item { FilterChip(source=="all",{source="all";exercise=null},{Text(stringResource(R.string.stats_all_sources))}) }
                item { FilterChip(source=="current",{source="current";exercise=null},{Text(stringResource(R.string.stats_current_source))}) }
                items(sources.filter { it.id!=sheet },key={it.id}) { s->FilterChip(source==s.id,{source=s.id;exercise=null},{Text(s.title)}) }
            }
        }
        item {
            Column(Modifier.padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                if(source=="all" && (combined?.second ?: 0)>0) Text(stringResource(R.string.stats_overlap,combined!!.second),style=MaterialTheme.typography.bodySmall)
                sources.firstOrNull { it.id==source }?.let { Text(stringResource(R.string.stats_blocks,it.tabs.size,it.total),style=MaterialTheme.typography.labelMedium) }
                if((data?.excluded ?: 0)>0) Text(stringResource(R.string.stats_excluded,data!!.excluded),style=MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick={importDialog=true},enabled=canImport&&!importing&&!loading,modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.stats_import)) }
            }
        }
        item {
            GrizzlyChipStrip {
                item { FilterChip(mode=="overview",{mode="overview";exercise=null},{Text(stringResource(R.string.stats_overview))}) }
                item { FilterChip(mode=="exercises",{mode="exercises";exercise=null},{Text(stringResource(R.string.stats_exercises))}) }
                item { FilterChip(mode=="sessions",{mode="sessions";exercise=null},{Text("Session RPE")}) }
            }
        }
        item {
            GrizzlyChipStrip {
                for(n in listOf(12,30,60,0)) item(key=n) { FilterChip(range==n,{range=n},{Text(if(n==0) stringResource(R.string.stats_all_points) else n.toString())}) }
            }
        }
        if(data==null || exercises==null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal=12.dp)) }
        else if(mode=="overview") {
            item {
                Text(stringResource(R.string.stats_main),style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(horizontal=12.dp))
            }
            if(mainCards.isEmpty()) item { Text(stringResource(R.string.stats_no_data),modifier=Modifier.padding(horizontal=12.dp)) }
            items(mainCards,key={it.first.key}) { (e,points)->
                Card(onClick={mode="exercises";category=e.category.name;exercise=e.key},modifier=Modifier.padding(horizontal=12.dp).fillMaxWidth()) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Text(e.name,style=MaterialTheme.typography.titleMedium)
                        val best=remember(points) { points.mapNotNull { it.value }.maxOrNull() }
                        if(best!=null) Text(stringResource(R.string.stats_best,formatted(best)),style=MaterialTheme.typography.labelMedium)
                        StatsChart(stringResource(R.string.stats_e1rm),"kg",points,range)
                    }
                }
            }
            item {
                Card(onClick={mode="sessions"},modifier=Modifier.padding(horizontal=12.dp).fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) { StatsChart("Session RPE","",sessionPoints,range,10.0) }
                }
            }
        } else if(mode=="sessions") {
            item { Card(Modifier.padding(horizontal=12.dp).fillMaxWidth()) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    val values=remember(sessionPoints,range) { (if(range==0) sessionPoints else sessionPoints.takeLast(range)).mapNotNull { it.value } }
                    if(values.isNotEmpty()) Text(stringResource(R.string.stats_session_summary,values.size,formatted(values.average())),style=MaterialTheme.typography.labelMedium)
                    StatsChart("Session RPE","",sessionPoints,range,10.0)
                }
            } }
        
        } else {
            item {
                GrizzlyChipStrip {
                    for(c in StatsCategory.entries) item(key=c.name) {
                        FilterChip(category==c.name,{category=c.name;exercise=null},{Text(stringResource(when(c) {
                            StatsCategory.MAIN->R.string.stats_main
                            StatsCategory.VARIANT->R.string.stats_variants
                            StatsCategory.ACCESSORY->R.string.stats_accessories
                        }))})
                    }
                }
            }
            if(selected==null) {
                if(category==StatsCategory.VARIANT.name) item {
                    GrizzlyChipStrip {
                        item { FilterChip(family=="all",{family="all"},{Text(stringResource(R.string.stats_all_points))}) }
                        for(f in LiftFamily.entries) item(key=f.name) {
                            FilterChip(family==f.name,{family=f.name},{Text(stringResource(when(f) {
                                LiftFamily.SQUAT->R.string.stats_squat
                                LiftFamily.BENCH->R.string.stats_bench
                                LiftFamily.DEADLIFT->R.string.stats_deadlift
                            }))})
                        }
                    }
                }
                item { OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.search_history))},singleLine=true,modifier=Modifier.padding(horizontal=12.dp).fillMaxWidth()) }
                if(visible.isEmpty()) item { Text(stringResource(R.string.stats_no_data),modifier=Modifier.padding(horizontal=12.dp)) }
                items(visible,key={it.key}) { e->
                    Card(onClick={exercise=e.key},modifier=Modifier.padding(horizontal=12.dp).fillMaxWidth()) {
                        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name,style=MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.history_set_count,e.sets.size),style=MaterialTheme.typography.labelMedium)
                            }
                            Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_chevron_right),null)
                        }
                    }
                }
            } else {
                item {
                    Column(Modifier.padding(horizontal=12.dp)) {
                        TextButton(onClick={exercise=null}) { Text(stringResource(R.string.stats_back_exercises)) }
                        Text(selected.name,style=MaterialTheme.typography.titleLarge)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            FilterChip(!weekly,{weekly=false},{Text(stringResource(R.string.stats_per_session))})
                            FilterChip(weekly,{weekly=true},{Text(stringResource(R.string.stats_per_week))})
                        }
                    }
                }
                if(charts==null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal=12.dp)) }
                else for(metric in StatsMetric.entries) item(key=metric.name) {
                    val label=stringResource(when(metric) {
                        StatsMetric.LOAD->R.string.stats_load
                        StatsMetric.VOLUME->R.string.stats_volume
                        StatsMetric.RPE->R.string.stats_rpe
                        StatsMetric.E1RM->R.string.stats_e1rm
                    })
                    val unit=when(metric) { StatsMetric.LOAD,StatsMetric.E1RM->"kg";StatsMetric.VOLUME->stringResource(R.string.stats_volume_unit);StatsMetric.RPE->"" }
                    Card(Modifier.padding(horizontal=12.dp).fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            StatsChart(label,unit,charts.orEmpty()[metric].orEmpty(),range,if(metric==StatsMetric.RPE) 10.0 else null)
                            if(metric==StatsMetric.E1RM) Text(stringResource(R.string.stats_e1rm_info),style=MaterialTheme.typography.bodySmall)
                            if(metric==StatsMetric.VOLUME && ExerciseNames.bodyweightExercise(selected.name)) Text(stringResource(R.string.stats_bw_info),style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
    if(importDialog) AlertDialog(onDismissRequest={importDialog=false},title={Text(stringResource(R.string.stats_import))},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.stats_import_info))
            OutlinedTextField(title,{title=it.take(80)},label={Text(stringResource(R.string.stats_source_name))},singleLine=true)
            OutlinedTextField(url,{url=it.take(1000)},label={Text(stringResource(R.string.sheet_link))},singleLine=true)
        }},confirmButton={TextButton(enabled=canImport && title.isNotBlank() && SpreadsheetLink.parse(url)!=null && SpreadsheetLink.parse(url)!=sheet,
            onClick={importDialog=false;onImport(url,title);url="";title=""}) { Text(stringResource(R.string.stats_import)) }},
        dismissButton={TextButton(onClick={importDialog=false}) { Text(stringResource(android.R.string.cancel)) }})
}

@Composable
private fun StatsChart(title:String,unit:String,all:List<StatsPoint>,range:Int,maxFixed:Double?=null) {
    val points=remember(all,range) { if(range==0) all else all.takeLast(range) }
    val valid=remember(points) { points.mapNotNull { it.value } }
    var selected by remember(points) { mutableIntStateOf(points.lastIndex) }
    val point=points.getOrNull(selected)
    val color=MaterialTheme.colorScheme.primary
    val grid=MaterialTheme.colorScheme.outlineVariant
    Text(title,style=MaterialTheme.typography.titleSmall)
    if(valid.isEmpty()) { Text(stringResource(R.string.stats_no_data),style=MaterialTheme.typography.bodySmall);return }
    val min=if(maxFixed!=null) 0.0 else valid.minOrNull()!!
    val max=maxFixed ?: valid.maxOrNull()!!
    val low=if(min==max && maxFixed==null) (min-1).coerceAtLeast(0.0) else min
    val high=if(max<=low) low+1 else max
    val display=formatted(point?.value)+(if(unit.isBlank()) "" else " "+unit)
    Text(display,style=MaterialTheme.typography.headlineSmall,color=color)
    Text(point?.label.orEmpty(),style=MaterialTheme.typography.labelSmall)
    val coverage=stringResource(R.string.stats_coverage,point?.known ?: 0,point?.recorded ?: 0)
    Text(coverage,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Text(formatted(high),style=MaterialTheme.typography.labelSmall)
        Text(stringResource(R.string.stats_points,valid.size,points.size),style=MaterialTheme.typography.labelSmall)
    }
    Canvas(Modifier.fillMaxWidth().height(116.dp).semantics { contentDescription=title+" "+display+" "+coverage }
        .pointerInput(points) { detectTapGestures { tap->
            if(points.isNotEmpty()) selected=((tap.x/size.width.coerceAtLeast(1))*(points.size-1)).roundToInt().coerceIn(0,points.lastIndex)
        } }) {
        val pad=5.dp.toPx()
        val width=(size.width-2*pad).coerceAtLeast(1f);val height=(size.height-2*pad).coerceAtLeast(1f)
        for(i in 0..3) { val y=pad+height*i/3;drawLine(grid,Offset(pad,y),Offset(pad+width,y),strokeWidth=1.dp.toPx()) }
        fun x(i:Int)=if(points.size==1) size.width/2 else pad+width*i/(points.size-1)
        fun y(v:Double)=pad+height*(1-((v-low)/(high-low)).coerceIn(0.0,1.0)).toFloat()
        var prev:Offset?=null
        for((i,p) in points.withIndex()) {
            val value=p.value
            if(value==null) { prev=null;continue }
            val at=Offset(x(i),y(value))
            if(!p.breakBefore) prev?.let { drawLine(color,it,at,strokeWidth=2.dp.toPx()) }
            if(points.size<=60 || i==selected || prev==null || p.breakBefore) drawCircle(color,radius=if(i==selected) 4.dp.toPx() else 2.dp.toPx(),center=at)
            prev=at
        }
        if(selected in points.indices) drawLine(grid,Offset(x(selected),pad),Offset(x(selected),pad+height),strokeWidth=1.dp.toPx())
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Text(formatted(low),style=MaterialTheme.typography.labelSmall)
        Text(stringResource(R.string.stats_tap_point),style=MaterialTheme.typography.labelSmall)
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        TextButton(onClick={selected=(selected-1).coerceAtLeast(0)},enabled=selected>0) { Text("‹") }
        Text("${selected+1} / ${points.size}",style=MaterialTheme.typography.labelSmall)
        TextButton(onClick={selected=(selected+1).coerceAtMost(points.lastIndex)},enabled=selected<points.lastIndex) { Text("›") }
    }
}
