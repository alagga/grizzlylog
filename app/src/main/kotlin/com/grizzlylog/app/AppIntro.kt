package com.grizzlylog.app

import androidx.compose.runtime.saveable.rememberSaveable

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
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
    val weeks=weekLabels.mapIndexed { i,label->WeekPreview(label,i+1,2+6*i,0,Publication.AVAILABLE,listOf(3,4,5,6),null) }
    val day=DayPreview(dayTitle,0,weeks)
    fun exercises(week:Int):List<PlanExercise> = names.mapIndexed { i,name->
        val row=3+i
        val kg=listOf(100,70,130,45)[i]+5*week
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
                    Actual(5,BigDecimal(listOf(85,55,115,30)[i]+week*5),BigDecimal("7")))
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
    val accessory=stringResource(R.string.intro_accessory)
    val week1=stringResource(R.string.intro_week,1)
    val week2=stringResource(R.string.intro_week,2)
    val note=stringResource(R.string.intro_feedback_example)
    val meetTitle=stringResource(R.string.intro_meet)
    val demo=remember(block,planTitle,archiveTitle,dayTitle,squat,bench,deadlift,accessory,week1,week2,note,meetTitle) {
        IntroFixtures(block,planTitle,archiveTitle,dayTitle,listOf(squat,bench,deadlift,accessory),listOf(week1,week2),note,meetTitle,LocalDate.now())
    }
    // Only the sample plan add and the ordered tab navigation are interactive.
    // No training edits or archive import are needed to complete the overview.
    var step by rememberSaveable { mutableStateOf(AppIntroStep.PLAN) }
    var planAdded by rememberSaveable { mutableStateOf(false) }
    val anchors=remember { TourAnchors() }
    var root by remember { mutableStateOf<Rect?>(null) }
    val sessions=demo.initialSessions
    val selectedWeek=demo.weeks.last().startColumn
    val items=remember(demo) { demo.plans.map { plan->
        val context=LocalSession.context(demo.source,demo.tab.id,plan)
        TrainingDayItem(plan,context,1,sessions.singleOrNull { it.context==context })
    } }
    val statuses=items.associate { it.plan.week.startColumn to if(it.complete) WeekStatus.COMPLETE else WeekStatus.UPCOMING }
    fun advance() {
        if(!planAdded) { planAdded=true;return }
        val next=AppIntroPolicy.advance(step,true)
        if(next==null) onClose(false) else step=next
    }
    fun previous() {
        if(step==AppIntroStep.PLAN) {
            if(planAdded) planAdded=false else onClose(false)
        } else step=AppIntroPolicy.previous(step)
    }
    BackHandler { previous() }
    val guide=when(step) {
        AppIntroStep.PLAN->if(planAdded) GuidedStep("nav:1",R.string.intro_plan_title,R.string.intro_plan_ready)
            else GuidedStep("add-plan",R.string.intro_plan_title,R.string.intro_plan_body)
        AppIntroStep.TRAINING->GuidedStep("nav:2",R.string.intro_training_title,R.string.intro_training_body)
        AppIntroStep.FEEDBACK->GuidedStep("nav:3",R.string.intro_feedback_title,R.string.intro_feedback_body)
        AppIntroStep.STATISTICS->GuidedStep("nav:4",R.string.intro_stats_title,R.string.intro_stats_body)
        AppIntroStep.CALENDAR->GuidedStep(null,R.string.intro_calendar_title,R.string.intro_calendar_body)
    }
    val actionLabel=stringResource(when {
        !planAdded->R.string.add_plan
        step==AppIntroStep.PLAN->R.string.nav_training
        step==AppIntroStep.TRAINING->R.string.feedback
        step==AppIntroStep.FEEDBACK->R.string.stats_nav
        step==AppIntroStep.STATISTICS->R.string.calendar_nav
        else->R.string.tour_finish
    })
    val tip=if(step==AppIntroStep.PLAN && planAdded) stringResource(R.string.intro_archive_body) else null
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
    Box(Modifier.fillMaxSize().onGloballyPositioned { root=it.boundsInRoot() }) {
        // This column has exactly the normal screen's constraints. Overlay is a
        // sibling, not another layout row. The underlying sample is inert.
        Column(Modifier.fillMaxSize().clearAndSetSemantics {}) {
            val label=stringResource(when(step) {
                AppIntroStep.PLAN->R.string.nav_plan
                AppIntroStep.TRAINING->R.string.nav_training
                AppIntroStep.FEEDBACK->R.string.feedback
                AppIntroStep.STATISTICS->R.string.stats_title
                AppIntroStep.CALENDAR->R.string.calendar_title
            })
            GrizzlyTopBar(label,branded=true,blockName=if(planAdded) demo.block else null) {
                if(step==AppIntroStep.PLAN && planAdded) IconButton(onClick={}) {
                    Icon(painterResource(R.drawable.ic_layers),stringResource(R.string.choose_block))
                }
                IconButton(onClick={}) {
                    Icon(painterResource(R.drawable.ic_more),stringResource(R.string.more_options))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when(step) {
                    AppIntroStep.PLAN->LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),
                        contentPadding=PaddingValues(bottom=20.dp)) {
                        if(!planAdded) item { EmptyPlanContent(::advance,buttonModifier=Modifier.tourAnchor(anchors,"add-plan")) }
                        else {
                            item { PlanRootHeader(demo.block,demo.planTitle,onOpenLibrary={}) }
                            items(items.asReversed(),key={it.plan.week.startColumn}) { i->
                                Box(Modifier.padding(horizontal=12.dp)) {
                                    WeekCard(i.plan.week,listOf(i),listOf(i.plan.day.title to Publication.AVAILABLE),
                                        statuses.getValue(i.plan.week.startColumn),i.plan.week.startColumn==selectedWeek) {}
                                }
                            }
                        }
                    }
                    AppIntroStep.TRAINING->TrainingWeekScreen(demo.block,demo.weeks,selectedWeek,
                        items.filter { it.plan.week.startColumn==selectedWeek },emptyList(),false,
                        onWeek={},onOpen={},onPlan={},onFinishDetached={_,_->},onAbort={},weekStatuses=statuses)
                    AppIntroStep.FEEDBACK->FeedbackScreen(sessions,false,null,onOpen={},
                        onArchive={_,_,done->done(false)},onSave={_,done->done(false)},onVideo={_,_->},onTrim={_,_->},
                        onVideoStatus={_,_->null},onShare={_,_->false},onCopy={})
                    AppIntroStep.STATISTICS->StatisticsScreen(sessions,demo.source,demo.tab,demo.projection,ArchiveState(),
                        listOf(demo.archive),false,demo=true)
                    AppIntroStep.CALENDAR->CalendarScreen(sessions,listOf(demo.meet),false,false,onRetry={},onWorkout={},
                        onSave={_,done->done(false)},onDelete={_,done->done(false)})
                }
            }
            GrizzlyBottomNavigation(step.tab,onSelect={},anchors=anchors)
        }
        AppIntroOverlay(guide,if(planAdded) step.ordinal+1 else 0,AppIntroStep.entries.size+1,root,anchors[guide.anchor],
            actionLabel,tip,::advance,::previous,{onClose(false)},
            onConnect=if(step==AppIntroStep.CALENDAR) ({onClose(true)}) else null)
    }
    }
}
