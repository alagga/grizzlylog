package com.grizzlylog.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

/** Only synthetic in-memory domain objects. No repository, URI, document picker,
 * network, clipboard, notification, WhatsApp or persistent workout callback. */
private class IntroFixtures(val block:String,val planTitle:String,val archiveTitle:String,
                            val dayTitle:String,val names:List<String>,val weekLabels:List<String>,
                            val note:String,val meetTitle:String,val today:LocalDate) {
    val source="intro-only-active"
    val tab=SheetTab(1,block)
    val weeks=weekLabels.mapIndexed { i,label->WeekPreview(label,i+1,2+6*i,0,Publication.AVAILABLE,listOf(3,4,5),null) }
    val day=DayPreview(dayTitle,0,weeks)
    fun exercises(week:Int):List<PlanExercise> = names.mapIndexed { i,name->
        val row=3+i
        val kg=listOf(100,70,130)[i]+5*week
        val sets=(1..2).map { j->PlanSet(j,row,"5",kg.toString(),"7","",null,i==0 && j==1,"") }
        PlanExercise(name,row,sets.size,Layout.GROUPED,sets)
    }
    val plans=weeks.mapIndexed { i,w->PlannedDay(day,w,exercises(i),if(i==0) emptyList() else exercises(i-1)) }
    val projection=PlanProjection(Discovery(listOf(day),emptyList()),plans.map { 1 to it })
    fun fresh(plan:PlannedDay):LocalSession=LocalSession.fresh(LocalSession.context(source,tab.id,plan),block,1,plan)
        .copy(sheetScope=PlanParser.digest(source))
    private fun finishTime(date:LocalDate)=date.atTime(12,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun completed(plan:PlannedDay,date:LocalDate):LocalSession {
        val end=finishTime(date)
        val rows=plan.exercises.flatMap { e->e.sets.map { s->
            val key=WorkoutChecklist.key(e,s)
            LocalSet(key,e.name,s.index,e.sets.size,Actual(5,requireNotNull(s.target.kg),BigDecimal("7")))
        } }
        return fresh(plan).copy(sets=rows.associateBy { it.key },rpe="7",finished=true,
            timing=WorkoutTiming(end-3_000_000L,end),exerciseNotes=mapOf(names.first() to note),
            feedbackReviews=mapOf(names.first() to "confirmed"))
    }
    val initialSessions=listOf(completed(plans.first(),today))
    val archive:StatisticsSource=run {
        val historical=(1..3).flatMap { week->
            val moment=StatsMoment("intro-history-$week","Block 1",weekLabels.first().replace("1",week.toString()),
                dayTitle,week,1,date=today.minusWeeks((4-week).toLong()))
            names.mapIndexed { i,name->
                TrainingStatistics.local("intro-history-$week-$i",name,moment,
                    Actual(5,BigDecimal(listOf(85,55,115)[i]+week*5),BigDecimal("7")))
            }
        }
        val rpes=historical.map { it.moment }.distinctBy { it.id }.map { StatsSession(it,7.0) }
        StatisticsSource("xlsx_"+"0".repeat(64),archiveTitle,listOf(SheetTab(1,"Block 1")),1,
            StatsDataset(historical,rpes,setOf("Block 1")),localWorkbook=true)
    }
    val meet=Competition("intro-meet",meetTitle,today.plusDays(28))
}

@Composable
fun AppIntro(onClose:(connectRealPlan:Boolean)->Unit) {
    val block=stringResource(R.string.intro_block)
    val planTitle=stringResource(R.string.intro_demo_plan)
    val archiveTitle=stringResource(R.string.intro_demo_archive)
    val dayTitle=stringResource(R.string.intro_day)
    val squat=stringResource(R.string.stats_squat)
    val bench=stringResource(R.string.stats_bench)
    val deadlift=stringResource(R.string.stats_deadlift)
    val week1=stringResource(R.string.intro_week,1)
    val week2=stringResource(R.string.intro_week,2)
    val note=stringResource(R.string.intro_feedback_example)
    val meetTitle=stringResource(R.string.intro_meet)
    val demo=remember(block,planTitle,archiveTitle,dayTitle,squat,bench,deadlift,week1,week2,note,meetTitle) {
        IntroFixtures(block,planTitle,archiveTitle,dayTitle,listOf(squat,bench,deadlift),listOf(week1,week2),note,meetTitle,LocalDate.now())
    }
    // No saved-state persistence for example workouts: leaving or process recreation
    // discards all example edits. The host only persists the seen-version marker.
    var step by remember { mutableStateOf(AppIntroStep.PLAN) }
    var tab by remember { mutableIntStateOf(0) }
    var planAdded by remember { mutableStateOf(false) }
    var archiveAdded by remember { mutableStateOf(false) }
    var sessions by remember(demo) { mutableStateOf(demo.initialSessions) }
    var meets by remember(demo) { mutableStateOf(listOf(demo.meet)) }
    var selectedWeek by remember(demo) { mutableIntStateOf(demo.weeks.last().startColumn) }
    var detailColumn by remember { mutableStateOf<Int?>(null) }
    var workoutColumn by remember { mutableStateOf<Int?>(null) }
    var feedbackId by remember { mutableStateOf<String?>(null) }
    var calendarId by remember { mutableStateOf<String?>(null) }
    var help by remember { mutableStateOf(false) }
    var simulatedAction by remember { mutableStateOf(false) }
    var restEnabled by remember { mutableStateOf(true) }
    var restAsked by remember { mutableStateOf(true) }

    fun save(session:LocalSession) { sessions=sessions.filterNot { it.id==session.id }+session }
    fun item(plan:PlannedDay):TrainingDayItem {
        val context=LocalSession.context(demo.source,demo.tab.id,plan)
        return TrainingDayItem(plan,context,1,sessions.singleOrNull { it.context==context })
    }
    val items=demo.plans.map(::item)
    val selectedPlan=demo.plans.firstOrNull { it.week.startColumn==selectedWeek } ?: demo.plans.last()
    val detail=items.firstOrNull { it.plan.week.startColumn==detailColumn }
    val workout=items.firstOrNull { it.plan.week.startColumn==workoutColumn }
    val active=workout?.session
    fun selectTab(index:Int) {
        if(!planAdded || !archiveAdded) return
        tab=index;detailColumn=null;workoutColumn=null;feedbackId=null;calendarId=null
    }
    fun previous() {
        if(step.ordinal==0) {onClose(false);return}
        step=AppIntroStep.entries[step.ordinal-1]
        tab=step.tab
        detailColumn=null;workoutColumn=null;feedbackId=null;calendarId=null
    }
    val ready=AppIntroPolicy.canAdvance(step,tab,planAdded,archiveAdded)
    fun next() {
        if(!ready) return
        if(step==AppIntroStep.FINISH) {onClose(false);return}
        step=AppIntroStep.entries[step.ordinal+1]
        // Keep current tab: the highlighted real navigation item must be tapped.
        detailColumn=null;workoutColumn=null;feedbackId=null;calendarId=null
    }
    fun back() {
        when {
            workoutColumn!=null->workoutColumn=null
            detailColumn!=null->detailColumn=null
            feedbackId!=null->feedbackId=null
            calendarId!=null->calendarId=null
            else->previous()
        }
    }
    BackHandler { back() }
    val currentHelp=when(tab) {
        0->R.string.help_plan;1->R.string.help_training;2->R.string.help_feedback
        3->R.string.help_statistics;else->R.string.help_calendar
    }
    if(help) GrizzlyHelpDialog(overview=currentHelp,onClose={help=false})
    if(simulatedAction) AlertDialog(onDismissRequest={simulatedAction=false},title={Text(stringResource(R.string.intro_demo_title))},
        text={Text(stringResource(R.string.intro_external_blocked))},
        confirmButton={TextButton(onClick={simulatedAction=false}) {Text(stringResource(android.R.string.ok))}})
    val steps=listOf(
        GuidedStep(null,R.string.intro_plan_title,R.string.intro_plan_body),
        GuidedStep(null,R.string.intro_archive_title,R.string.intro_archive_body),
        GuidedStep(null,R.string.intro_training_title,R.string.intro_training_body),
        GuidedStep(null,R.string.intro_feedback_title,R.string.intro_feedback_body),
        GuidedStep(null,R.string.intro_stats_title,R.string.intro_stats_body),
        GuidedStep(null,R.string.intro_calendar_title,R.string.intro_calendar_body),
        GuidedStep(null,R.string.intro_done_title,R.string.intro_done_body))
    val statuses=items.associate { i->i.plan.week.startColumn to when {
        i.complete->WeekStatus.COMPLETE
        i.session?.let { it.timing.running || it.sets.isNotEmpty() || it.checkedItems.isNotEmpty() }==true->WeekStatus.IN_PROGRESS
        else->WeekStatus.UNKNOWN
    } }
    // The sample's nested screens keep the tutorial navigation visible; production
    // still uses its own detail/back navigation. The persistent banner labels it demo.
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        GrizzlyTopBar(stringResource(R.string.intro_title),branded=true,
            blockName=stringResource(R.string.intro_demo_title),
            onUp=if(detail!=null || workout!=null || feedbackId!=null || calendarId!=null) ({back()}) else null) {
            IconButton(onClick={help=true}) {Icon(painterResource(R.drawable.ic_help),stringResource(R.string.help_title))}
        }
        GuidedTourInstruction(steps[step.ordinal],step.ordinal,steps.size,ready,::previous,::next,{onClose(false)})
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                step==AppIntroStep.FINISH->Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(R.drawable.ic_done),null,modifier=Modifier.size(48.dp),tint=MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.intro_demo_removed),style=MaterialTheme.typography.bodyMedium)
                    Button(onClick={onClose(true)},modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.intro_connect_real))}
                    OutlinedButton(onClick={onClose(false)},modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.tour_finish))}
                }
                tab==0->Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=GrizzlyLayout.pageInset,vertical=8.dp),
                    verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    if(!planAdded) {
                        Text(stringResource(R.string.no_plan),style=MaterialTheme.typography.titleLarge)
                        Button(onClick={planAdded=true},modifier=Modifier.fillMaxWidth()) {
                            Text("+  "+stringResource(R.string.intro_add_demo))
                        }
                    } else {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text(stringResource(R.string.plan_library_current),style=MaterialTheme.typography.labelLarge)
                                Text(demo.planTitle,style=MaterialTheme.typography.titleLarge)
                                Text(stringResource(R.string.intro_demo_connected),style=MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text(stringResource(R.string.plan_library_archived),style=MaterialTheme.typography.titleMedium)
                        if(!archiveAdded) Button(onClick={archiveAdded=true},modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.intro_import_demo))}
                        else Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(demo.archiveTitle,style=MaterialTheme.typography.titleMedium)
                                    Text(stringResource(R.string.plan_library_saved),style=MaterialTheme.typography.bodySmall)
                                }
                                Icon(painterResource(R.drawable.ic_done),null,tint=MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text(demo.block,style=MaterialTheme.typography.titleLarge)
                        for(i in items.asReversed()) WeekCard(i.plan.week,listOf(i),listOf(i.plan.day.title to Publication.AVAILABLE),
                            statuses.getValue(i.plan.week.startColumn),i.plan.week.startColumn==selectedWeek) {
                            if(archiveAdded) {selectedWeek=i.plan.week.startColumn;selectTab(1)}
                        }
                    }
                }
                tab==1 && workout!=null && active!=null -> WorkoutScreen(workout.plan,active,emptyMap(),active.personalNotes,false,false,
                    onSave=::save,onSaveResult={s,done->save(s);done(true)},onFinishResult={s,done->save(s);done(true)},
                    onLink={simulatedAction=true},onVideo={_,_->simulatedAction=true},onShare={simulatedAction=true},onCopy={simulatedAction=true},
                    onEvent={},onPauseToggle={val now=System.currentTimeMillis();save(active.copy(timing=if(active.timing.paused) active.timing.resume(now) else active.timing.pause(now)))},
                    onFinished={workoutColumn=null;detailColumn=null},modifier=Modifier.fillMaxSize().padding(horizontal=12.dp),
                    restEnabled=restEnabled,restAsked=restAsked,onRestPreference={restEnabled=it;restAsked=true})
                tab==1 && detail!=null -> PlanDayDetail(detail,false,sessions.any { it.timing.running && it.id!=detail.session?.id },onStart={
                    val s=detail.session ?: demo.fresh(detail.plan)
                    save(if(s.finished) s else s.copy(timing=s.timing.start(System.currentTimeMillis())))
                    workoutColumn=detail.plan.week.startColumn
                })
                tab==1->TrainingWeekScreen(demo.block,demo.weeks,selectedPlan.week.startColumn,
                    items.filter { it.plan.week.startColumn==selectedPlan.week.startColumn },sessions.filter { it.timing.running },false,
                    onWeek={selectedWeek=it},onOpen={detailColumn=it.plan.week.startColumn},onPlan={selectTab(0)},
                    onFinishDetached={s,rpe->save(s.copy(rpe=rpe,finished=true,timing=s.timing.finish(System.currentTimeMillis())))},
                    onAbort={save(it.abort())},weekStatuses=statuses)
                tab==2->FeedbackScreen(sessions,false,feedbackId,{feedbackId=it},
                    onArchive={id,archived,done->sessions=sessions.map { if(it.id==id) it.copy(feedbackArchived=archived) else it };done(true)},
                    onSave={s,done->save(s);done(true)},onVideo={_,_->simulatedAction=true},onTrim={_,_->simulatedAction=true},
                    onVideoStatus={_,_->null},onShare={_,_->simulatedAction=true;true},onCopy={simulatedAction=true})
                tab==3->StatisticsScreen(sessions,demo.source,demo.tab,demo.projection,ArchiveState(),
                    if(archiveAdded) listOf(demo.archive) else emptyList(),false,demo=true)
                tab==4->{
                    val w=sessions.singleOrNull { it.id==calendarId && it.finished }
                    if(w!=null) CalendarWorkoutDetail(w)
                    else CalendarScreen(sessions,meets,false,false,onRetry={},onWorkout={calendarId=it},
                        onSave={meet,done->meets=meets.filterNot { it.id==meet.id }+meet;done(true)},
                        onDelete={id,done->meets=meets.filterNot { it.id==id };done(true)})
                }
            }
        }
        GrizzlyBottomNavigation(tab,::selectTab,highlighted=step.tab,enabled=planAdded && archiveAdded)
    }
}
