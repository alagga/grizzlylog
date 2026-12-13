package com.grizzlylog.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.grizzlylog.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat

private fun formatted(n:Double?,digits:Int=2):String=n?.let { NumberFormat.getNumberInstance().apply { maximumFractionDigits=digits }.format(it) } ?: "—"
private val mainKeys=listOf("squat","bench press","deadlift")
private val mainLabels=listOf(R.string.stats_squat,R.string.stats_bench,R.string.stats_deadlift)
private val metricOrder=listOf(StatsMetric.E1RM,StatsMetric.LOAD,StatsMetric.VOLUME,StatsMetric.RPE)
private fun metricLabel(metric:StatsMetric)=when(metric) {
    StatsMetric.E1RM->R.string.stats_e1rm
    StatsMetric.LOAD->R.string.stats_load
    StatsMetric.VOLUME->R.string.stats_volume
    StatsMetric.RPE->R.string.stats_rpe
}
@Composable private fun metricUnit(metric:StatsMetric?)=when(metric) {
    StatsMetric.E1RM,StatsMetric.LOAD->"kg"
    StatsMetric.VOLUME->stringResource(R.string.stats_volume_unit)
    else->"RPE"
}
private fun display(value:Double?,unit:String)=if(value==null) "—" else formatted(value)+(if(unit=="RPE") "" else " "+unit)

@Composable
fun StatisticsScreen(sessions:List<LocalSession>,sheet:String?,selectedTab:SheetTab?,selectedPlan:PlanProjection?,archive:ArchiveState,
                     sources:List<StatisticsSource>,loading:Boolean,modifier:Modifier=Modifier) {
    var mode by rememberSaveable { mutableStateOf("main") }
    val shownMode=if(mode in listOf("main","other","history")) mode else "main"
    val holder=rememberSaveableStateHolder()
    Column(modifier.fillMaxSize()) {
        GrizzlyChipStrip {
            item { FilterChip(shownMode=="main",{mode="main"},{Text(stringResource(R.string.stats_main))}) }
            item { FilterChip(shownMode=="other",{mode="other"},{Text(stringResource(R.string.stats_other))}) }
            item { FilterChip(shownMode=="history",{mode="history"},{Text(stringResource(R.string.history))}) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if(shownMode=="history") holder.SaveableStateProvider("history") {
                HistoryScreen(sessions,sheet,selectedTab,selectedPlan,archive,Modifier.fillMaxSize())
            } else holder.SaveableStateProvider("charts-v2") {
                StatisticsDashboard(sessions,sheet,selectedTab,selectedPlan,archive,sources,loading,shownMode,Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun StatisticsDashboard(sessions:List<LocalSession>,sheet:String?,selectedTab:SheetTab?,selectedPlan:PlanProjection?,archive:ArchiveState,
    sources:List<StatisticsSource>,loading:Boolean,mode:String,modifier:Modifier) {
    var source by rememberSaveable { mutableStateOf("all") }
    var menu by remember { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf(false) }
    var detailKey by rememberSaveable { mutableStateOf<String?>(null) }
    var sessionDetail by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val detached=remember(sources,sheet) { sources.filter { it.id!=sheet } }
    val blocks=remember(sheet,selectedTab,selectedPlan,archive.blocks,archive.sheet) {
        val map=if(archive.sheet==sheet) archive.blocks.toMutableMap() else mutableMapOf()
        if(selectedTab!=null && selectedPlan!=null) map[selectedTab.id]=ArchivedBlock(selectedTab,selectedPlan,0)
        map.values.toList()
    }
    var active by remember(sessions,sheet,blocks) { mutableStateOf<StatsDataset?>(null) }
    LaunchedEffect(sessions,sheet,blocks) { active=withContext(Dispatchers.Default) { StatisticsProjection.build(sessions,sheet,blocks) } }
    var combined by remember(active,detached) { mutableStateOf<Pair<StatsDataset,Int>?>(null) }
    LaunchedEffect(active,detached) {
        combined=active?.let { a->withContext(Dispatchers.Default) { TrainingStatistics.combined(a,detached.map { it.data }) } }
    }
    LaunchedEffect(detached,source,loading) {
        if(!loading && source!="all" && source!="current" && detached.none { it.id==source }) source="all"
    }
    val data=when(source) {
        "all"->combined?.first
        "current"->active
        else->detached.firstOrNull { it.id==source }?.data
    }
    var exercises by remember(data) { mutableStateOf<List<ExerciseStats>?>(null) }
    LaunchedEffect(data) { exercises=data?.let { withContext(Dispatchers.Default) { TrainingStatistics.exercises(it) } } }
    var previews by remember(exercises) { mutableStateOf<Map<String,List<StatsPoint>>?>(null) }
    LaunchedEffect(exercises) {
        previews=exercises?.let { rows->withContext(Dispatchers.Default) {
            rows.filter { it.category==StatsCategory.MAIN }.associate { it.key to TrainingStatistics.points(it.sets,StatsMetric.E1RM) }
        } }
    }
    var sessionPoints by remember(data) { mutableStateOf<List<StatsPoint>?>(null) }
    LaunchedEffect(data) { sessionPoints=data?.let { withContext(Dispatchers.Default) { TrainingStatistics.sessionPoints(it.sessions) } } }
    val selectedSource=detached.firstOrNull { it.id==source }
    val overlap=if(source=="all") combined?.second ?: 0 else 0
    val currentIncomplete=source in listOf("all","current") && archive.sheet==sheet && archive.total>blocks.size
    val archiveIncomplete=when(source) {
        "all"->detached.any { it.tabs.size<it.total }
        "current"->false
        else->selectedSource?.let { it.tabs.size<it.total }==true
    }
    val incomplete=currentIncomplete || archiveIncomplete || overlap>0 || (data?.excluded ?: 0)>0
    val sourceLabel=when(source) {
        "all"->stringResource(R.string.stats_all_sources)
        "current"->stringResource(R.string.stats_current_source)
        else->selectedSource?.title.orEmpty()
    }
    val others=remember(exercises,query) { exercises.orEmpty().filter {
        it.category!=StatsCategory.MAIN && (query.isBlank() || it.name.contains(query,true) || it.key.contains(query,true))
    } }
    Column(modifier) {
        if(detached.isNotEmpty() || incomplete) Row(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset),verticalAlignment=Alignment.CenterVertically) {
            if(detached.isNotEmpty()) Box(Modifier.weight(1f)) {
                TextButton(onClick={menu=true}) { Text(sourceLabel+" ▾",maxLines=1,overflow=TextOverflow.Ellipsis) }
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                    DropdownMenuItem(text={Text(stringResource(R.string.stats_all_sources))},onClick={source="all";detailKey=null;sessionDetail=false;menu=false})
                    DropdownMenuItem(text={Text(stringResource(R.string.stats_current_source))},onClick={source="current";detailKey=null;sessionDetail=false;menu=false})
                    detached.forEach { s->DropdownMenuItem(text={Text(s.title)},onClick={source=s.id;detailKey=null;sessionDetail=false;menu=false}) }
                }
            } else Spacer(Modifier.weight(1f))
            if(incomplete) IconButton(onClick={info=true}) { Icon(painterResource(R.drawable.ic_review_warning),stringResource(R.string.stats_data_info),tint=MaterialTheme.colorScheme.tertiary) }
        }
        if(loading || archive.syncing) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(exercises==null || data==null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset))
        else LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)) {
            if(mode=="main") {
                item {
                    Text(stringResource(R.string.stats_main_intro),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset,vertical=4.dp))
                }
                items(mainKeys.size,key={mainKeys[it]}) { index->
                    val key=mainKeys[index]
                    val exercise=exercises.orEmpty().firstOrNull { it.key==key && it.category==StatsCategory.MAIN }
                    val all=previews?.get(key).orEmpty()
                    val recent=remember(all) { all.takeLast(12) }
                    val best=remember(all) { all.mapNotNull { it.value }.maxOrNull() }
                    LiftPreview(stringResource(mainLabels[index]),stringResource(R.string.stats_e1rm),recent,best,"kg",
                        ready=previews!=null,enabled=exercise!=null,onOpen={detailKey=key})
                }
                item {
                    val all=sessionPoints.orEmpty()
                    val recent=remember(all) { all.takeLast(12) }
                    LiftPreview("Session RPE",stringResource(R.string.stats_session_metric),recent,null,"RPE",
                        ready=sessionPoints!=null,enabled=all.isNotEmpty(),onOpen={sessionDetail=true},rpe=true)
                }
            } else {
                item {
                    OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.search_history))},singleLine=true,
                        modifier=Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset))
                }
                if(others.isEmpty()) item { Text(stringResource(R.string.stats_no_data),modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset)) }
                for(category in listOf(StatsCategory.VARIANT,StatsCategory.ACCESSORY)) {
                    val group=others.filter { it.category==category }
                    if(group.isNotEmpty()) item(key=category.name) {
                        Text(stringResource(if(category==StatsCategory.VARIANT) R.string.stats_variants else R.string.stats_accessories),
                            style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset,vertical=4.dp))
                    }
                    items(group,key={it.key}) { exercise->
                        Card(onClick={detailKey=exercise.key},modifier=Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                            Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(exercise.name,style=MaterialTheme.typography.titleMedium)
                                    Text(stringResource(R.string.history_set_count,exercise.sets.size),style=MaterialTheme.typography.bodySmall)
                                }
                                Icon(painterResource(R.drawable.ic_chevron_right),null)
                            }
                        }
                    }
                }
            }
        }
    }
    if(info) AlertDialog(onDismissRequest={info=false},title={Text(stringResource(R.string.stats_data_info))},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(currentIncomplete) Text(stringResource(R.string.stats_blocks,blocks.size,archive.total))
            if(archiveIncomplete) Text(stringResource(R.string.stats_archive_incomplete))
            if(overlap>0) Text(stringResource(R.string.stats_overlap,overlap))
            if((data?.excluded ?: 0)>0) Text(stringResource(R.string.stats_excluded,data!!.excluded))
            Text(stringResource(R.string.stats_chronology))
        }
    },confirmButton={TextButton(onClick={info=false}) { Text(stringResource(android.R.string.ok)) }})
    val selected=exercises?.firstOrNull { it.key==detailKey }
    if(sessionDetail && sessionPoints!=null) ChartDetail("Session RPE",null,sessionPoints.orEmpty(),onClose={sessionDetail=false})
    else if(selected!=null) key(selected.key) { ChartDetail(selected.name,selected,emptyList(),onClose={detailKey=null}) }
}

@Composable
private fun LiftPreview(title:String,subtitle:String,points:List<StatsPoint>,best:Double?,unit:String,ready:Boolean,enabled:Boolean,onOpen:()->Unit,rpe:Boolean=false) {
    val latest=remember(points) { points.lastOrNull { it.value!=null } }
    Card(onClick=onOpen,enabled=enabled,modifier=Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title,style=MaterialTheme.typography.titleLarge)
                    Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if(enabled) Icon(painterResource(R.drawable.ic_chevron_right),stringResource(R.string.stats_open_chart))
            }
            if(!ready) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if(latest==null) Text(stringResource(R.string.stats_no_data),style=MaterialTheme.typography.bodySmall)
            else {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(display(latest.value,unit),style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.stats_last_value),style=MaterialTheme.typography.labelSmall)
                    }
                    if(best!=null) Column(Modifier.weight(1f),horizontalAlignment=Alignment.End) {
                        Text(display(best,unit),style=MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.stats_best_all),style=MaterialTheme.typography.labelSmall)
                    } else if(rpe) Column(Modifier.weight(1f),horizontalAlignment=Alignment.End) {
                        val mean=remember(points) { points.mapNotNull { it.value }.average() }
                        Text(formatted(mean,1),style=MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.stats_mean_visible),style=MaterialTheme.typography.labelSmall)
                    }
                }
                ChartPlot(points,rpe=rpe,zeroBaseline=false,height=110.dp)
            }
        }
    }
}

@Composable
private fun ChartDetail(title:String,exercise:ExerciseStats?,sessionPoints:List<StatsPoint>,onClose:()->Unit) {
    var metricName by rememberSaveable { mutableStateOf(if(exercise?.category==StatsCategory.ACCESSORY) StatsMetric.LOAD.name else StatsMetric.E1RM.name) }
    val metric=StatsMetric.valueOf(metricName)
    var weekly by rememberSaveable { mutableStateOf(false) }
    var range by rememberSaveable { mutableIntStateOf(30) }
    var help by rememberSaveable { mutableStateOf(false) }
    var points by remember(exercise,metric,weekly,sessionPoints) { mutableStateOf<List<StatsPoint>?>(if(exercise==null) sessionPoints else null) }
    LaunchedEffect(exercise,metric,weekly) {
        if(exercise!=null) points=withContext(Dispatchers.Default) { TrainingStatistics.points(exercise.sets,metric,weekly) }
    }
    val shown=remember(points,range) { points?.let { if(range==0) it else it.takeLast(range) } }
    var selected by remember(shown) { mutableIntStateOf(shown?.indexOfLast { it.value!=null }?.takeIf { it>=0 } ?: (shown?.lastIndex ?: -1)) }
    val point=shown?.getOrNull(selected)
    val unit=metricUnit(if(exercise==null) null else metric)
    val rpe=exercise==null || metric==StatsMetric.RPE
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                GrizzlyTopBar(title,onUp=onClose) {
                    IconButton(onClick={help=true}) { Icon(painterResource(R.drawable.ic_help),stringResource(R.string.help_title)) }
                }
                if(exercise!=null) GrizzlyChipStrip {
                    for(m in metricOrder) item(key=m.name) {
                        FilterChip(metric==m,{metricName=m.name;weekly=m==StatsMetric.VOLUME},{Text(stringResource(metricLabel(m)))})
                    }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)) {
                    if(exercise!=null) item {
                        GrizzlyChipStrip {
                            item { FilterChip(!weekly,{weekly=false},{Text(stringResource(R.string.stats_per_session))}) }
                            item { FilterChip(weekly,{weekly=true},{Text(stringResource(R.string.stats_per_week))}) }
                        }
                    }
                    item {
                        GrizzlyChipStrip {
                            for(n in listOf(12,30,0)) item(key=n) {
                                FilterChip(range==n,{range=n},{Text(if(n==0) stringResource(R.string.stats_all_points) else stringResource(R.string.stats_last_n,n))})
                            }
                        }
                    }
                    if(shown==null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) }
                    else item {
                        Card(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                Text(display(point?.value,unit),style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.primary)
                                if(point!=null) {
                                    Text(point.label,style=MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.stats_coverage,point.known,point.recorded),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if(shown.none { it.value!=null }) Text(stringResource(R.string.stats_no_data))
                                else {
                                    Text(unit,style=MaterialTheme.typography.labelMedium)
                                    ChartPlot(shown,rpe,exercise!=null && metric==StatsMetric.VOLUME,300.dp,selected,{selected=it})
                                    Text(stringResource(if(exercise!=null && weekly) R.string.stats_axis_week else R.string.stats_axis_session),
                                        style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if(shown.isNotEmpty()) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                                    TextButton(onClick={selected=(selected-1).coerceAtLeast(0)},enabled=selected>0) { Text(stringResource(R.string.stats_previous_point)) }
                                    Text("${selected+1} / ${shown.size}",style=MaterialTheme.typography.labelMedium)
                                    TextButton(onClick={selected=(selected+1).coerceAtMost(shown.lastIndex)},enabled=selected<shown.lastIndex) { Text(stringResource(R.string.stats_next_point)) }
                                }
                            }
                        }
                    }
                    if(exercise!=null && metric==StatsMetric.E1RM) item {
                        Text(stringResource(R.string.stats_e1rm_info),style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset))
                    }
                    if(exercise!=null && ExerciseNames.bodyweightExercise(exercise.name) && metric in listOf(StatsMetric.LOAD,StatsMetric.VOLUME)) item {
                        Text(stringResource(R.string.stats_bw_info),style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset))
                    }
                }
            }
            if(help) GrizzlyHelpDialog(overview=R.string.help_statistics,onClose={help=false})
        }
    }
}

/** Shared plot geometry. Unknown measurements are gaps, not zeros. */
@Composable
private fun ChartPlot(points:List<StatsPoint>,rpe:Boolean,zeroBaseline:Boolean,height:Dp,selected:Int=-1,onSelect:((Int)->Unit)?=null) {
    val values=remember(points) { points.mapNotNull { it.value } }
    if(values.isEmpty()) return
    val axis=remember(values,zeroBaseline,rpe) { StatsChartAxis.build(values,zeroBaseline,rpe) }
    val lineColor=MaterialTheme.colorScheme.primary
    val gridColor=MaterialTheme.colorScheme.outlineVariant
    val tickColor=MaterialTheme.colorScheme.onSurfaceVariant
    val xIndices=remember(points.size) { StatsChartAxis.xIndices(points.size) }
    val a11y=stringResource(R.string.stats_chart_accessibility,points.size)
    val pad=7.dp
    Column {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top) {
            Column(Modifier.width(58.dp).height(height),verticalArrangement=Arrangement.SpaceBetween,horizontalAlignment=Alignment.End) {
                for(tick in axis.ticks.asReversed()) Text(formatted(tick,3),style=MaterialTheme.typography.labelSmall,color=tickColor,
                    maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(end=5.dp))
            }
            val touch=if(onSelect==null) Modifier else Modifier.pointerInput(points,onSelect) {
                detectTapGestures { tap->
                    val margin=pad.toPx()
                    onSelect(StatsChartAxis.selectedIndex(((tap.x-margin)/(size.width-2*margin).coerceAtLeast(1f)).toDouble(),points.size))
                }
            }
            Canvas(Modifier.weight(1f).height(height).then(touch).semantics { contentDescription=a11y }) {
                val inset=pad.toPx()
                val w=(size.width-2*inset).coerceAtLeast(1f)
                val h=(size.height-2*inset).coerceAtLeast(1f)
                fun x(i:Int)=if(points.size==1) size.width/2 else inset+w*i/(points.size-1)
                fun y(v:Double)=inset+h*(1-axis.fraction(v)).toFloat()
                for(tick in axis.ticks) drawLine(gridColor,Offset(inset,y(tick)),Offset(inset+w,y(tick)),1.dp.toPx())
                var previous:Offset?=null
                for((i,p) in points.withIndex()) {
                    val v=p.value
                    if(v==null) { previous=null;continue }
                    val at=Offset(x(i),y(v))
                    if(!p.breakBefore) previous?.let { drawLine(lineColor,it,at,2.dp.toPx()) }
                    if(points.size<=60 || i==selected || previous==null || p.breakBefore)
                        drawCircle(lineColor,if(i==selected) 4.dp.toPx() else 2.dp.toPx(),at)
                    previous=at
                }
                if(selected in points.indices) drawLine(gridColor,Offset(x(selected),inset),Offset(x(selected),inset+h),1.dp.toPx())
            }
        }
        Row(Modifier.fillMaxWidth().padding(start=58.dp+pad,end=pad),horizontalArrangement=Arrangement.SpaceBetween) {
            for((i,index) in xIndices.withIndex()) {
                Text(points[index].axisLabel ?: "#${index+1}",style=MaterialTheme.typography.labelSmall,color=tickColor,
                    maxLines=1,overflow=TextOverflow.Ellipsis,textAlign=when {
                        xIndices.size==1->androidx.compose.ui.text.style.TextAlign.Center
                        i==0->androidx.compose.ui.text.style.TextAlign.Start
                        i==xIndices.lastIndex->androidx.compose.ui.text.style.TextAlign.End
                        else->androidx.compose.ui.text.style.TextAlign.Center
                    },modifier=Modifier.weight(1f))
            }
        }
    }
}
