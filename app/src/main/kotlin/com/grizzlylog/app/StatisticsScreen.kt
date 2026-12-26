package com.grizzlylog.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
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
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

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
                     sources:List<StatisticsSource>,loading:Boolean,modifier:Modifier=Modifier,coverageRequest:Long=0L,demo:Boolean=false) {
    var mode by rememberSaveable { mutableStateOf("main") }
    var modeRequest by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(coverageRequest) {
        if(coverageRequest!=0L && coverageRequest!=modeRequest) {
            modeRequest=coverageRequest
            if(mode=="history") mode="main"
        }
    }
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
                HistoryScreen(sessions,sheet,selectedTab,selectedPlan,archive,Modifier.fillMaxSize(),sources.filter { it.id!=sheet })
            } else holder.SaveableStateProvider("charts-v2") {
                StatisticsDashboard(sessions,sheet,selectedTab,selectedPlan,archive,sources,loading,shownMode,Modifier.fillMaxSize(),coverageRequest,demo)
            }
        }
    }
}

@Composable
private fun StatisticsDashboard(sessions:List<LocalSession>,sheet:String?,selectedTab:SheetTab?,selectedPlan:PlanProjection?,archive:ArchiveState,
    sources:List<StatisticsSource>,loading:Boolean,mode:String,modifier:Modifier,coverageRequest:Long,demo:Boolean) {
    var source by rememberSaveable { mutableStateOf("all") }
    var menu by remember { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf(false) }
    val context=LocalContext.current
    val noticePrefs=remember(context,demo) { if(demo) null else HelpNoticePreferences.statistics(context) }
    val noticeRevision=remember(noticePrefs) { noticePrefs?.getLong(HelpNoticePreferences.REVISION,0L) ?: 0L }
    var suppressed by remember(noticePrefs) { mutableStateOf(demo || noticePrefs?.getBoolean(HelpNoticePreferences.COVERAGE_SUPPRESSED,false)==true) }
    var dontShow by rememberSaveable { mutableStateOf(false) }
    var acknowledgedRevision by rememberSaveable { mutableLongStateOf(-1L) }
    var handledCoverageRequest by rememberSaveable { mutableLongStateOf(0L) }
    var detailKey by rememberSaveable { mutableStateOf<String?>(null) }
    var sessionDetail by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val detachedRaw=remember(sources,sheet) { sources.filter { it.id!=sheet } }
    var detached by remember(detachedRaw,sessions) { mutableStateOf(detachedRaw) }
    LaunchedEffect(detachedRaw,sessions) {
        detached=withContext(Dispatchers.Default) { detachedRaw.map { source->
            val scope=PlanParser.digest(source.id)
            // A detached imported-only dataset already exists on disk. Only
            // reconcile when there are local sessions that might affect it.
            if(source.blocks.isEmpty() || sessions.none { it.sheetScope==scope || it.sheetScope.isBlank() }) source
            else source.copy(data=StatisticsProjection.build(sessions,source.id,source.blocks))
        } }
    }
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
    val rawData=when(source) {
        "all"->combined?.first
        "current"->active
        else->detached.firstOrNull { it.id==source }?.data
    }
    var data by remember(rawData) { mutableStateOf<StatsDataset?>(null) }
    LaunchedEffect(rawData) { data=rawData?.let { withContext(Dispatchers.Default) { it.withPlanDates() } } }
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
    LaunchedEffect(data!=null,incomplete,loading,archive.syncing,coverageRequest,detailKey,sessionDetail,suppressed,noticeRevision,acknowledgedRevision) {
        if(data==null || detailKey!=null || sessionDetail) return@LaunchedEffect
        val manual=coverageRequest!=0L && coverageRequest!=handledCoverageRequest
        if(manual || NoticePolicy.shouldAutoShow(incomplete,loading || archive.syncing,suppressed,noticeRevision,acknowledgedRevision)) {
            if(manual) handledCoverageRequest=coverageRequest
            dontShow=suppressed
            info=true
        }
    }
    fun closeCoverage(save:Boolean) {
        if(save) {
            suppressed=dontShow
            noticePrefs?.edit()?.putBoolean(HelpNoticePreferences.COVERAGE_SUPPRESSED,dontShow)?.apply()
        }
        acknowledgedRevision=noticeRevision
        info=false
    }
    val sourceLabel=when(source) {
        "all"->stringResource(R.string.stats_all_sources)
        "current"->stringResource(R.string.stats_current_source)
        else->selectedSource?.title.orEmpty()
    }
    val others=remember(exercises,query) { exercises.orEmpty().filter {
        it.category!=StatsCategory.MAIN && (query.isBlank() || it.name.contains(query,true) || it.key.contains(query,true))
    } }
    Column(modifier) {
        if(detached.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                TextButton(onClick={menu=true}) { Text(sourceLabel+" ▾",maxLines=1,overflow=TextOverflow.Ellipsis) }
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                    DropdownMenuItem(text={Text(stringResource(R.string.stats_all_sources))},onClick={source="all";detailKey=null;sessionDetail=false;menu=false})
                    DropdownMenuItem(text={Text(stringResource(R.string.stats_current_source))},onClick={source="current";detailKey=null;sessionDetail=false;menu=false})
                    detached.forEach { s->DropdownMenuItem(text={Text(s.title)},onClick={source=s.id;detailKey=null;sessionDetail=false;menu=false}) }
                }
            }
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
    if(info) AlertDialog(onDismissRequest={closeCoverage(false)},title={FeatureTitle(stringResource(R.string.stats_data_info),R.string.help_statistics)},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if(incomplete) R.string.stats_coverage_notice else R.string.stats_coverage_ok))
            if(currentIncomplete) Text(stringResource(R.string.stats_blocks,blocks.size,archive.total))
            if(archiveIncomplete) Text(stringResource(R.string.stats_archive_incomplete))
            if(overlap>0) Text(stringResource(R.string.stats_overlap,overlap))
            if((data?.excluded ?: 0)>0) Text(stringResource(R.string.stats_excluded,data!!.excluded))
            Text(stringResource(R.string.stats_coverage_repair))
            Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(checked=dontShow,onCheckedChange={dontShow=it})
                Text(stringResource(R.string.stats_coverage_suppress),modifier=Modifier.weight(1f))
            }
        }
    },confirmButton={TextButton(onClick={closeCoverage(true)}) { Text(stringResource(R.string.stats_understood)) }})
    val selected=exercises?.firstOrNull { it.key==detailKey }
    var retainedDetail by remember(detailKey,source) { mutableStateOf<ExerciseStats?>(null) }
    var retainedSessions by remember(sessionDetail,source) { mutableStateOf<List<StatsPoint>?>(null) }
    SideEffect {
        if(selected!=null) retainedDetail=selected
        if(sessionDetail && sessionPoints!=null) retainedSessions=sessionPoints
    }
    val chartExercise=selected ?: retainedDetail.takeIf { exercises==null }
    val chartSessions=sessionPoints ?: retainedSessions
    if(sessionDetail && chartSessions!=null) ChartDetail("Session RPE",null,chartSessions,onClose={sessionDetail=false},demo=demo)
    else if(chartExercise!=null) key(chartExercise.key) { ChartDetail(chartExercise.name,chartExercise,emptyList(),onClose={detailKey=null},demo=demo) }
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
private fun AxisPicker(mode:StatsAxisMode,onChange:(StatsAxisMode)->Unit,modifier:Modifier=Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier,contentAlignment=Alignment.Center) {
        TextButton(onClick={open=true}) {
            Text(stringResource(if(mode==StatsAxisMode.BLOCKS) R.string.stats_axis_blocks else R.string.stats_axis_time)+" ▾")
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}) {
            for(option in StatsAxisMode.entries) DropdownMenuItem(
                text={Text(stringResource(if(option==StatsAxisMode.BLOCKS) R.string.stats_axis_blocks else R.string.stats_axis_time))},
                leadingIcon=if(mode==option) ({ Icon(painterResource(R.drawable.ic_done),null) }) else null,
                onClick={open=false;onChange(option)})
        }
    }
}

@Composable
private fun ChartRangePicker(mode:StatsAxisMode,availableBlocks:Int,years:List<Int>,blockCount:Int,year:Int,
    onBlocks:(Int)->Unit,onYear:(Int)->Unit) {
    var open by remember { mutableStateOf(false) }
    val options=if(mode==StatsAxisMode.BLOCKS) listOf(0)+(1..availableBlocks).toList() else listOf(0)+years
    val selected=if(mode==StatsAxisMode.BLOCKS) blockCount else year
    val allLabel=stringResource(if(mode==StatsAxisMode.BLOCKS) R.string.stats_all_blocks else R.string.stats_all_years)
    val lastBlock=stringResource(R.string.stats_last_block)
    val blockLabels=if(mode==StatsAxisMode.BLOCKS) options.associateWith { n->
        when(n) { 0->allLabel;1->lastBlock;else->stringResource(R.string.stats_last_blocks,n) }
    } else emptyMap()
    fun label(option:Int):String=if(option==0) allLabel else blockLabels[option] ?: option.toString()
    Box {
        TextButton(onClick={open=true}) { Text(label(selected)+" ▾") }
        DropdownMenu(expanded=open,onDismissRequest={open=false},modifier=Modifier.heightIn(max=320.dp)) {
            for(option in options) DropdownMenuItem(text={Text(label(option))},
                leadingIcon=if(option==selected) ({ Icon(painterResource(R.drawable.ic_done),null) }) else null,
                onClick={open=false;if(mode==StatsAxisMode.BLOCKS) onBlocks(option) else onYear(option)})
        }
    }
}

@Composable
private fun ChartDetail(title:String,exercise:ExerciseStats?,sessionPoints:List<StatsPoint>,onClose:()->Unit,demo:Boolean=false) {
    var metricName by rememberSaveable { mutableStateOf(if(exercise?.category==StatsCategory.ACCESSORY) StatsMetric.LOAD.name else StatsMetric.E1RM.name) }
    val metric=StatsMetric.valueOf(metricName)
    var weekly by rememberSaveable { mutableStateOf(false) }
    var blockCount by rememberSaveable { mutableIntStateOf(3) }
    var year by rememberSaveable { mutableIntStateOf(0) }
    var help by rememberSaveable { mutableStateOf(false) }
    var axisName by rememberSaveable { mutableStateOf(StatsAxisMode.BLOCKS.name) }
    val axisMode=StatsAxisMode.valueOf(axisName)
    val context=LocalContext.current
    val scheme=MaterialTheme.colorScheme
    var launchId by rememberSaveable { mutableStateOf<String?>(null) }
    var restoredSelection by remember { mutableStateOf<Int?>(null) }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result->
        launchId?.let(FullscreenChartTransfer::clear)
        launchId=null
        result.data?.takeIf { result.resultCode==Activity.RESULT_OK }?.let { data->
            axisName=data.getStringExtra("axis")?.takeIf { it in StatsAxisMode.entries.map { mode->mode.name } } ?: axisName
            blockCount=data.getIntExtra("blocks",blockCount)
            year=data.getIntExtra("year",year)
            restoredSelection=data.getIntExtra("selected",-1)
        }
    }
    var points by remember(exercise,metric,weekly,sessionPoints) { mutableStateOf<List<StatsPoint>?>(if(exercise==null) sessionPoints else null) }
    LaunchedEffect(exercise,metric,weekly) {
        if(exercise!=null) points=withContext(Dispatchers.Default) { TrainingStatistics.points(exercise.sets,metric,weekly) }
    }
    val dated=remember(points) { points?.let(StatsXAxis::datedPoints) }
    val undated=points.orEmpty().size-dated.orEmpty().size
    val availableBlocks=remember(points) { points.orEmpty().map { it.block }.distinct().size }
    val availableYears=remember(dated) { dated.orEmpty().mapNotNull { it.date?.year }.distinct().sortedDescending() }
    val effectiveYear=year.takeIf { it==0 || it in availableYears } ?: 0
    val effectiveBlocks=if(blockCount>availableBlocks) 0 else blockCount
    val shown=remember(points,dated,effectiveBlocks,effectiveYear,axisMode) {
        if(axisMode==StatsAxisMode.TIME) dated?.let { StatsBlockTimeline.yearRange(it,effectiveYear) }
        else points?.let { StatsBlockTimeline.blockRange(it,effectiveBlocks) }
    }
    val estimated=shown.orEmpty().count { it.estimatedDate }
    val timeQuality=if(axisMode==StatsAxisMode.TIME && (estimated>0 || undated>0))
        stringResource(R.string.stats_time_quality,estimated,undated) else null
    var selected by remember(shown) { mutableIntStateOf(shown?.indexOfLast { it.value!=null }?.takeIf { it>=0 } ?: (shown?.lastIndex ?: -1)) }
    LaunchedEffect(shown,restoredSelection) {
        if(shown!=null) restoredSelection?.let { index->
            selected=if(shown.isEmpty()) -1 else index.coerceIn(0,shown.lastIndex)
            restoredSelection=null
        }
    }
    val point=shown?.getOrNull(selected)
    val unit=metricUnit(if(exercise==null) null else metric)
    val rpe=exercise==null || metric==StatsMetric.RPE
    val zeroBaseline=exercise!=null && metric==StatsMetric.VOLUME
    val locale=LocalConfiguration.current.locales[0]
    val dateLabel=point?.date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    val selectedDate=if(point?.estimatedDate==true && dateLabel!=null) stringResource(R.string.stats_estimated_date,dateLabel) else dateLabel
    val sourceLabel=point?.let { if(axisMode==StatsAxisMode.TIME && selectedDate!=null) selectedDate+" · "+it.label else it.label }
    val fullscreenTitle=if(exercise==null) title else "$title · "+stringResource(metricLabel(metric))
    fun openFullscreen() {
        if(demo) return
        val all=points ?: return
        if(launchId!=null || shown.orEmpty().none { it.value!=null }) return
        val id=FullscreenChartTransfer.put(FullscreenChartPayload(fullscreenTitle,all,unit,rpe,zeroBaseline,axisMode,effectiveBlocks,effectiveYear,selected,scheme))
        launchId=id
        runCatching { launcher.launch(Intent(context,FullscreenChartActivity::class.java).putExtra("chart",id)) }
            .onFailure { FullscreenChartTransfer.clear(id);launchId=null;android.widget.Toast.makeText(context,R.string.stats_fullscreen_failed,android.widget.Toast.LENGTH_SHORT).show() }
    }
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
                    if(shown==null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) }
                    else item {
                        Card(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                    Text(display(point?.value,unit),style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.primary,modifier=Modifier.weight(1f))
                                    if(!demo) IconButton(onClick=::openFullscreen,enabled=launchId==null && shown.any { it.value!=null }) {
                                        Icon(painterResource(R.drawable.ic_chart_fullscreen),stringResource(R.string.stats_fullscreen))
                                    }
                                }
                                if(point!=null) {
                                    Text(sourceLabel.orEmpty(),style=MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.stats_coverage,point.known,point.recorded),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if(shown.none { it.value!=null }) Text(stringResource(if(axisMode==StatsAxisMode.TIME && shown.isEmpty()) R.string.stats_no_dates else R.string.stats_no_data))
                                else {
                                    Text(unit,style=MaterialTheme.typography.labelMedium)
                                    ChartPlot(shown,rpe,zeroBaseline,200.dp,selected,{selected=it},axisMode)
                                }
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
                                    AxisPicker(axisMode,{axisName=it.name})
                                    ChartRangePicker(axisMode,availableBlocks,availableYears,effectiveBlocks,effectiveYear,{blockCount=it},{year=it})
                                }
                                if(timeQuality!=null) Text(timeQuality,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun ChartPlot(points:List<StatsPoint>,rpe:Boolean,zeroBaseline:Boolean,height:Dp,selected:Int=-1,onSelect:((Int)->Unit)?=null,mode:StatsAxisMode=StatsAxisMode.BLOCKS) {
    val values=remember(points) { points.mapNotNull { it.value } }
    if(values.isEmpty()) return
    val axis=remember(values,zeroBaseline,rpe) { StatsChartAxis.build(values,zeroBaseline,rpe) }
    val locale=LocalConfiguration.current.locales[0]
    val xAxis=remember(points,mode,locale) { if(mode==StatsAxisMode.TIME) StatsXAxis.calendar(points,locale) else StatsXAxis.blocks(points) }
    if(xAxis.positions.size!=points.size) return
    val lineColor=MaterialTheme.colorScheme.primary
    val gridColor=MaterialTheme.colorScheme.outlineVariant
    val selectionColor=if(MaterialTheme.colorScheme.surface.luminance()<.5f) Color(0xFF82BAF7) else Color(0xFF246BB3)
    val tickColor=MaterialTheme.colorScheme.onSurfaceVariant
    val a11y=stringResource(R.string.stats_chart_accessibility,points.size)
    val pad=7.dp
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top) {
            Column(Modifier.width(58.dp).height(height),verticalArrangement=Arrangement.SpaceBetween,horizontalAlignment=Alignment.End) {
                for(tick in axis.ticks.asReversed()) Text(formatted(tick,3),style=MaterialTheme.typography.labelSmall,color=tickColor,
                    maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(end=5.dp))
            }
            val touch=if(onSelect==null) Modifier else Modifier.pointerInput(xAxis,onSelect) {
                detectTapGestures { tap->
                    val margin=pad.toPx()
                    onSelect(xAxis.nearest(((tap.x-margin)/(size.width-2*margin).coerceAtLeast(1f)).toDouble()))
                }
            }
            Canvas(Modifier.weight(1f).height(height).then(touch).semantics { contentDescription=a11y }) {
                val inset=pad.toPx()
                val w=(size.width-2*inset).coerceAtLeast(1f)
                val h=(size.height-2*inset).coerceAtLeast(1f)
                fun xx(f:Double)=inset+w*f.toFloat()
                fun x(i:Int)=xx(xAxis.positions[i])
                fun y(v:Double)=inset+h*(1-axis.fraction(v)).toFloat()
                for(tick in axis.ticks) drawLine(gridColor,Offset(inset,y(tick)),Offset(inset+w,y(tick)),1.dp.toPx())
                for(f in xAxis.minorGrid) drawLine(gridColor.copy(alpha=.45f),Offset(xx(f),inset),Offset(xx(f),inset+h),.5.dp.toPx())
                for(f in xAxis.majorGrid) drawLine(gridColor,Offset(xx(f),inset),Offset(xx(f),inset+h),1.dp.toPx())
                if(selected in points.indices) drawLine(selectionColor,Offset(x(selected),inset),Offset(x(selected),inset+h),1.5.dp.toPx())
                var previous:Offset?=null
                for((i,p) in points.withIndex()) {
                    val v=p.value
                    if(v==null) { previous=null;continue }
                    val at=Offset(x(i),y(v))
                    if(!p.breakBefore) previous?.let { drawLine(lineColor,it,at,2.dp.toPx()) }
                    if(points.size<=60 || i==selected || previous==null || p.breakBefore)
                        drawCircle(if(i==selected) selectionColor else lineColor,if(i==selected) 4.dp.toPx() else 2.dp.toPx(),at)
                    previous=at
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start=58.dp+pad,end=pad).height(24.dp)) {
            val labelWidth=(if(mode==StatsAxisMode.TIME) 64.dp else 48.dp).coerceAtMost(maxWidth)
            var lastRight=(-2).dp
            for(tick in xAxis.labels) {
                val left=(maxWidth*tick.fraction.toFloat()-labelWidth/2).coerceIn(0.dp,(maxWidth-labelWidth).coerceAtLeast(0.dp))
                if(left<lastRight+2.dp) continue
                Text(tick.label,style=MaterialTheme.typography.labelSmall,color=tickColor,maxLines=1,overflow=TextOverflow.Ellipsis,
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center,modifier=Modifier.offset(x=left).width(labelWidth))
                lastRight=left+labelWidth
            }
        }
    }
}

/** A single in-process immutable payload avoids large Intent/Binder transfers.
 * No disk or network side effects. If the process was killed, close safely. */
internal data class FullscreenChartPayload(val title:String,val points:List<StatsPoint>,val unit:String,
    val rpe:Boolean,val zeroBaseline:Boolean,val axis:StatsAxisMode,val blocks:Int,val year:Int,val selected:Int,val scheme:ColorScheme)
internal object FullscreenChartTransfer {
    private var entry:Pair<String,FullscreenChartPayload>?=null
    @Synchronized fun put(payload:FullscreenChartPayload):String=java.util.UUID.randomUUID().toString().also { entry=it to payload }
    @Synchronized fun get(id:String?):FullscreenChartPayload?=entry?.takeIf { it.first==id }?.second
    @Synchronized fun clear(id:String?) { if(entry?.first==id) entry=null }
}

/** Only this private Activity requests landscape. MainActivity stays portrait. */
class FullscreenChartActivity:ComponentActivity() {
    private val id:String? get()=intent.getStringExtra("chart")
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val payload=FullscreenChartTransfer.get(id)
        if(payload==null) { finish();return }
        WindowCompat.setDecorFitsSystemWindows(window,false)
        WindowCompat.getInsetsController(window,window.decorView).apply {
            systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        Diagnostics(this).event("stats_fullscreen_open")
        setContent { MaterialTheme(colorScheme=payload.scheme) {
            val configuration=LocalConfiguration.current
            LaunchedEffect(configuration.screenWidthDp,configuration.screenHeightDp,configuration.orientation) {
                val log=Diagnostics(this@FullscreenChartActivity)
                log.event("stats_fullscreen_width_dp",configuration.screenWidthDp)
                log.event("stats_fullscreen_height_dp",configuration.screenHeightDp)
                log.event("stats_fullscreen_orientation",configuration.orientation)
            }
            Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
                FullscreenChartContent(payload,onResult={ axis,blocks,year,selected->
                    setResult(Activity.RESULT_OK,Intent().putExtra("axis",axis.name).putExtra("blocks",blocks).putExtra("year",year).putExtra("selected",selected))
                },onClose={ finish() })
            }
        } }
    }
    override fun onDestroy() {
        if(isFinishing) { FullscreenChartTransfer.clear(id);Diagnostics(this).event("stats_fullscreen_close") }
        super.onDestroy()
    }
}

@Composable
private fun FullscreenChartContent(p:FullscreenChartPayload,onResult:(StatsAxisMode,Int,Int,Int)->Unit,onClose:()->Unit) {
    var axisName by rememberSaveable { mutableStateOf(p.axis.name) }
    val axis=StatsAxisMode.valueOf(axisName)
    var blocks by rememberSaveable { mutableIntStateOf(p.blocks) }
    var year by rememberSaveable { mutableIntStateOf(p.year) }
    var help by rememberSaveable { mutableStateOf(false) }
    val dated=remember(p.points) { StatsXAxis.datedPoints(p.points) }
    val availableBlocks=remember(p.points) { p.points.map { it.block }.distinct().size }
    val years=remember(dated) { dated.mapNotNull { it.date?.year }.distinct().sortedDescending() }
    val shown=remember(axis,blocks,year,p.points) {
        if(axis==StatsAxisMode.TIME) StatsBlockTimeline.yearRange(dated,year) else StatsBlockTimeline.blockRange(p.points,blocks)
    }
    var selected by rememberSaveable(axisName,blocks,year) {
        mutableIntStateOf(if(axis==p.axis && blocks==p.blocks && year==p.year && p.selected in shown.indices) p.selected
            else shown.indexOfLast { it.value!=null })
    }
    val point=shown.getOrNull(selected)
    val locale=LocalConfiguration.current.locales[0]
    val date=point?.date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    val source=point?.let { if(axis==StatsAxisMode.TIME && date!=null) (if(it.estimatedDate) stringResource(R.string.stats_estimated_date,date) else date)+" · "+it.label else it.label }
    SideEffect { onResult(axis,blocks,year,selected) }
    BackHandler { onClose() }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=8.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onClose) { Icon(painterResource(R.drawable.ic_chart_fullscreen_exit),stringResource(R.string.stats_fullscreen_exit)) }
            Column(Modifier.weight(1f)) {
                Text(p.title,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(source!=null) Text(source,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Text(display(point?.value,p.unit),style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.primary,maxLines=1)
            IconButton(onClick={help=true}) { Icon(painterResource(R.drawable.ic_help),stringResource(R.string.help_title)) }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
            if(shown.none { it.value!=null }) Text(stringResource(if(axis==StatsAxisMode.TIME && shown.isEmpty()) R.string.stats_no_dates else R.string.stats_no_data))
            else ChartPlot(shown,p.rpe,p.zeroBaseline,(maxHeight-24.dp).coerceAtLeast(1.dp),selected,{selected=it},axis)
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton(onClick={selected=(selected-1).coerceAtLeast(0)},enabled=selected>0) { Text(stringResource(R.string.stats_previous_point)) }
            AxisPicker(axis,{axisName=it.name})
            ChartRangePicker(axis,availableBlocks,years,blocks,year,{blocks=it},{year=it})
            TextButton(onClick={selected=(selected+1).coerceAtMost(shown.lastIndex)},enabled=selected<shown.lastIndex) { Text(stringResource(R.string.stats_next_point)) }
        }
        val estimated=shown.count { it.estimatedDate }
        val undated=p.points.size-dated.size
        if(axis==StatsAxisMode.TIME && (estimated>0 || undated>0))
            Text(stringResource(R.string.stats_time_quality,estimated,undated),style=MaterialTheme.typography.labelSmall,modifier=Modifier.align(Alignment.CenterHorizontally))
    }
    if(help) GrizzlyHelpDialog(overview=R.string.help_statistics,onClose={help=false})
}
