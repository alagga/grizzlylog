package com.grizzlylog.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.grizzlylog.core.*

private fun ReviewCategory.label()=when(this) {
    ReviewCategory.PATTERN->R.string.review_pattern
    ReviewCategory.STRUCTURE->R.string.review_structure
    ReviewCategory.SOURCE->R.string.review_source
}
private fun ReviewKind.label()=when(this) {
    ReviewKind.UNKNOWN_PATTERN->R.string.review_unknown
    ReviewKind.ORPHAN_QUALIFIER->R.string.review_orphan
    ReviewKind.MISSING_ANCHOR->R.string.review_anchor
    ReviewKind.COUNT_MISMATCH->R.string.review_count
    ReviewKind.LAYOUT->R.string.review_layout
    ReviewKind.DATE_VALUE->R.string.review_date
    ReviewKind.MISSING_WEIGHT->R.string.review_weight
    ReviewKind.MISSING_REPS->R.string.review_reps
    ReviewKind.AMBIGUOUS_VALUE->R.string.review_ambiguous
}
data class ReviewTarget(val tab:Int,val finding:ImportFinding?=null)
data class ReviewRecheck(val sheet:String,val tab:Int,val running:Boolean=false,val message:Int?=null,val before:Int?=null,val after:Int?=null,
    val target:ImportFinding?=null,val corrected:String?=null,val partial:Boolean=false,val completedAt:Long=System.currentTimeMillis())
private fun checkingReview(recheck:ReviewRecheck?,sheet:String)=recheck?.let { it.sheet==sheet && it.running }==true
private data class ReviewRow(val block:String,val tab:Int,val finding:ImportFinding,val key:String,val priority:ReviewPriority,val section:ReviewSection)
private enum class ReviewFilter { PLAN, MAIN, OTHER, MAIN_WARNING, WARNING, IGNORED }
private fun ReviewFilter.title()=when(this) {
    ReviewFilter.PLAN->R.string.review_priority_plan
    ReviewFilter.MAIN->R.string.review_filter_main
    ReviewFilter.OTHER->R.string.review_filter_other_short
    ReviewFilter.MAIN_WARNING->R.string.review_filter_main
    ReviewFilter.WARNING->R.string.review_filter_notes
    ReviewFilter.IGNORED->R.string.review_ignored
}
@Composable
private fun ReviewFilter.accent():Color {
    val dark=MaterialTheme.colorScheme.surface.luminance()<.5f
    return when(this) {
        ReviewFilter.PLAN,ReviewFilter.MAIN,ReviewFilter.OTHER->if(dark) Color(0xFFFFB4AB) else Color(0xFFB3261E)
        ReviewFilter.MAIN_WARNING->if(dark) Color(0xFFFFD166) else Color(0xFF795600)
        else->MaterialTheme.colorScheme.onSurfaceVariant
    }
}
private fun ReviewFilter.severityLabel()=when(this) {
    ReviewFilter.PLAN,ReviewFilter.MAIN,ReviewFilter.OTHER->R.string.review_severity_error
    ReviewFilter.MAIN_WARNING->R.string.review_severity_warning
    else->R.string.review_severity_note
}
private fun ReviewFilter.severityIcon()=when(this) {
    ReviewFilter.PLAN,ReviewFilter.MAIN,ReviewFilter.OTHER->R.drawable.ic_review_error
    ReviewFilter.MAIN_WARNING->R.drawable.ic_review_warning
    else->null
}
private fun ReviewRow.filter():ReviewFilter=when(section) {
    ReviewSection.PLAN->ReviewFilter.PLAN
    ReviewSection.MAIN_LIFTS->ReviewFilter.MAIN
    ReviewSection.OTHER->ReviewFilter.OTHER
    ReviewSection.MAIN_WARNING->ReviewFilter.MAIN_WARNING
    ReviewSection.STRUCTURE_WARNING->if(finding.family!=null) ReviewFilter.MAIN_WARNING else ReviewFilter.WARNING
    ReviewSection.MISSING_VALUES,ReviewSection.UNCERTAIN_VALUES->ReviewFilter.WARNING
    ReviewSection.IGNORED->ReviewFilter.IGNORED
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ImportReviewDialog(state:ArchiveState,recheck:ReviewRecheck?,onRecheck:(ReviewTarget)->Unit,onExternal:(ReviewTarget)->Unit,allowTour:Boolean,historicalOnly:Boolean=false,onLocalEdit:((ReviewTarget)->Unit)?=null,operationProgress:OperationProgress?=null,onClose:()->Unit) {
    val context=LocalContext.current
    val prefs=context.getSharedPreferences("import-review",android.content.Context.MODE_PRIVATE)
    val scope=remember(state.sheet) { PlanParser.digest(state.sheet) }
    var ignored by remember(scope) { mutableStateOf(prefs.getStringSet(scope,emptySet()).orEmpty().toSet()) }
    fun acknowledge(key:String,value:Boolean) {
        ignored=if(value) ignored+key else ignored-key
        prefs.edit().putStringSet(scope,ignored).apply()
    }
    var mode by rememberSaveable { mutableIntStateOf(-1) }
    var block by rememberSaveable { mutableStateOf<Int?>(null) }
    var blockMenu by remember { mutableStateOf(false) }
    val blocks=remember(state.blocks) { state.blocks.values.sortedByDescending { PlanSelection.number(it.tab.name) ?: -1 } }
    val current=remember(blocks) { ImportReview.referenceBlock(blocks.map { BlockEntry(it.tab.id,it.tab.name) }) }
    val rows=remember(blocks,state.sheet,current) {
        blocks.flatMap { b->b.projection.review.sortedWith(compareBy<ImportFinding>{ it.row ?: -1 }.thenBy { it.column ?: -1 }.thenBy { it.set ?: -1 }).map {
            ReviewRow(b.tab.name,b.tab.id,it,it.acknowledgementKey(state.sheet,b.tab.id),it.priority(b.tab.id==current),it.section(b.tab.id==current))
        } }.distinctBy { it.key }
    }
    fun ReviewRow.visibleFilter():ReviewFilter =
        if(ImportReview.isIgnored(finding,tab==current,key in ignored)) ReviewFilter.IGNORED else filter()
    val scoped=remember(rows,block) { rows.filter { block==null || it.tab==block } }
    val buckets=remember(scoped,ignored,current) {
        ReviewFilter.entries.map { section->
            scoped.filter { row->
                row.visibleFilter()==section
            }.let { list->
                if(section==ReviewFilter.MAIN_WARNING || section==ReviewFilter.WARNING)
                    list.sortedBy { when(it.finding.kind) {
                        ReviewKind.COUNT_MISMATCH->0
                        ReviewKind.MISSING_WEIGHT,ReviewKind.MISSING_REPS->1
                        else->2
                    } }
                else list
            }
        }
    }
    // Log the same deduplicated categories as the UI, across all blocks,
    // not just the user's selected filter. No sheet ID, title or cell value.
    LaunchedEffect(rows,ignored,state.syncing,state.total,historicalOnly) {
        if(!state.syncing) {
            val perBlock=blocks.mapIndexed { index,b->
                val findings=rows.filter { it.tab==b.tab.id }
                Triple(index+1,b.tab.id==current,findings.map { it.finding to it.visibleFilter() })
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val log=Diagnostics(context)
                log.event(if(historicalOnly) "archive_review_view_detached" else "archive_review_view_connected",blocks.size)
                log.event("archive_review_view_expected_blocks",state.total)
                var budget=100
                for((ordinal,reference,findings) in perBlock) {
                    log.event("archive_review_view_reference",if(reference) 1 else 0,ordinal)
                    log.event("archive_review_view_raw_findings",findings.size,ordinal)
                    log.event("archive_review_view_raw_count_mismatch",findings.count { it.first.kind==ReviewKind.COUNT_MISMATCH },ordinal)
                    for(filter in ReviewFilter.entries)
                        log.event("archive_review_view_"+filter.name.lowercase(java.util.Locale.ROOT),findings.count { it.second==filter },ordinal)
                    for((f,_) in findings) {
                        val r=f.row;val c=f.column
                        if(budget>0 && f.kind==ReviewKind.COUNT_MISMATCH && r!=null && c!=null) {
                            log.event("import_review_view_count_mismatch",r+1,c+1,ordinal)
                            budget--
                        }
                    }
                }
                log.event("archive_review_view_complete",blocks.size)
            }
        }
    }
    val activeMode=if(mode !in ReviewFilter.entries.indices) (0..4).firstOrNull { buckets[it].isNotEmpty() } ?: 0 else mode
    val visible=buckets[activeMode]
    val clipboard=LocalClipboardManager.current
    val uriHandler=LocalUriHandler.current
    fun link(tab:Int,cell:String="")="https://docs.google.com/spreadsheets/d/"+state.sheet+"/edit#gid="+tab+(if(cell.isNotBlank()) "&range="+cell else "")
    var openFailed by remember { mutableStateOf(false) }
    var lastTarget by remember(state.sheet) { mutableStateOf<ReviewTarget?>(null) }
    var syncMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var helpOpen by rememberSaveable { mutableStateOf(false) }
    var tourStep by rememberSaveable { mutableIntStateOf(-1) }
    var interacted by rememberSaveable { mutableStateOf(false) }
    var restoreIndex by rememberSaveable { mutableIntStateOf(0) }
    var restoreOffset by rememberSaveable { mutableIntStateOf(0) }
    val anchors=remember { TourAnchors() }
    var tourRoot by remember { mutableStateOf<Rect?>(null) }
    val snackbar=remember { SnackbarHostState() }
    val coroutineScope=rememberCoroutineScope()
    val ignoredMessage=stringResource(R.string.review_ignored_feedback)
    val restoredMessage=stringResource(R.string.review_restored_feedback)
    val undoLabel=stringResource(R.string.review_undo)
    fun toggleIgnored(row:ReviewRow) {
        interacted=true
        if(row.priority==ReviewPriority.PLAN || checkingReview(recheck,state.sheet)) return
        val next=row.key !in ignored
        acknowledge(row.key,next)
        snackbar.currentSnackbarData?.dismiss()
        coroutineScope.launch {
            val action=snackbar.showSnackbar(if(next) ignoredMessage else restoredMessage,actionLabel=undoLabel,withDismissAction=true,duration=SnackbarDuration.Long)
            if(action==SnackbarResult.ActionPerformed) acknowledge(row.key,!next)
        }
    }
    fun open(target:ReviewTarget) {
        interacted=true;openFailed=false
        if(onLocalEdit!=null) { lastTarget=target;onLocalEdit(target);return }
        runCatching { uriHandler.openUri(link(target.tab,target.finding?.cell.orEmpty())) }.onSuccess { lastTarget=target;onExternal(target) }.onFailure { openFailed=true }
    }
    fun check(target:ReviewTarget) { interacted=true;lastTarget=target;onRecheck(target) }
    val result=recheck?.takeIf { it.sheet==state.sheet }
    val checking=result?.running==true
    val fixed=result?.takeIf { it.corrected!=null && it.target!=null && (block==null || it.tab==block) }
    var showFixed by remember(fixed) { mutableStateOf(fixed!=null) }
    val listState=rememberLazyListState()
    val steps=remember { listOf(
        GuidedStep("filters",R.string.tour_filter_title,R.string.tour_filter_text),
        GuidedStep("gesture-card",R.string.tour_open_title,R.string.tour_open_text),
        GuidedStep("gesture-card",R.string.tour_copy_title,R.string.tour_copy_text),
        GuidedStep("gesture-card",R.string.tour_swipe_title,R.string.tour_swipe_text),
        GuidedStep("sync",R.string.tour_sync_title,R.string.tour_sync_text)
    ) }
    val safe=allowTour && !state.syncing && !checking && !showFixed && blocks.isNotEmpty()
    val tourActive=tourStep in steps.indices
    val gesture=when(tourStep) { 1->TourGesture.TAP;2->TourGesture.HOLD;3->TourGesture.SWIPE;else->null }
    val inlineDemo=tourActive && safe && gesture!=null
    fun startTour() {
        if(!safe) return
        restoreIndex=listState.firstVisibleItemIndex
        restoreOffset=listState.firstVisibleItemScrollOffset
        interacted=true
        helpOpen=false
        tourStep=0
    }
    fun closeTour(markSeen:Boolean) {
        if(markSeen) TourPreferences.finish(context,"import-review",1)
        tourStep=-1
        coroutineScope.launch {
            val last=(listState.layoutInfo.totalItemsCount-1).coerceAtLeast(0)
            listState.scrollToItem(restoreIndex.coerceIn(0,last),restoreOffset)
        }
    }
    LaunchedEffect(safe,helpOpen,interacted,tourActive,state.failed,openFailed) {
        if(tourActive && !safe) closeTour(false)
        else if(TourPolicy.shouldAutoStart(TourPreferences.seen(context,"import-review",1),
                safe && !helpOpen && state.failed.isEmpty() && !openFailed,interacted,tourActive)) {
            delay(300)
            if(!listState.isScrollInProgress) startTour()
            else interacted=true
        }
    }
    LaunchedEffect(listState.isScrollInProgress) {
        if(listState.isScrollInProgress && !tourActive) interacted=true
    }
    LaunchedEffect(tourStep,inlineDemo) {
        when(tourStep) {
            0,4 -> listState.scrollToItem(0)
            1,2,3 -> if(inlineDemo) {
                // The transient sample is always the first item after the controls.
                // Wait for the lazy list to include it before scrolling.
                withFrameNanos { }
                listState.scrollToItem(1)
            }
        }
    }
    LaunchedEffect(fixed) {
        if(fixed!=null && showFixed) {
            // Bring the temporary confirmation into view even after a deep scroll.
            listState.scrollToItem(1)
            delay(5500)
            showFixed=false
        }
    }
    Dialog(onDismissRequest={if(tourActive) closeTour(true) else onClose()},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().safeDrawingPadding().onGloballyPositioned { tourRoot=it.boundsInRoot() }) {
            Column(Modifier.fillMaxSize().then(if(tourActive) Modifier.clearAndSetSemantics {} else Modifier)) {
                GrizzlyTopBar(stringResource(R.string.review_title),onUp=onClose,branded=true,blockName=stringResource(R.string.review_title)) {
                    if(!historicalOnly) Box {
                        IconButton(modifier=Modifier.tourAnchor(anchors,"sync"),enabled=!checking && !state.syncing,onClick={
                            interacted=true
                            val retry=lastTarget?.takeIf { block==null || it.tab==block }
                            val selected=block
                            when {
                                retry!=null -> check(retry)
                                selected!=null -> check(ReviewTarget(selected))
                                else -> syncMenu=true
                            }
                        }) { Icon(painterResource(R.drawable.ic_review_sync),stringResource(R.string.review_sync)) }
                        DropdownMenu(expanded=syncMenu,onDismissRequest={syncMenu=false}) {
                            blocks.forEach { b->DropdownMenuItem(text={Text(b.tab.name)},onClick={syncMenu=false;check(ReviewTarget(b.tab.id))}) }
                        }
                    }
                    Box {
                        IconButton(onClick={interacted=true;moreMenu=true}) { Icon(painterResource(R.drawable.ic_more),stringResource(R.string.more_options)) }
                        DropdownMenu(expanded=moreMenu,onDismissRequest={moreMenu=false}) {
                            DropdownMenuItem(text={Text(stringResource(R.string.help_title))},onClick={moreMenu=false;helpOpen=true})
                        }
                    }
                }
                if(helpOpen) {
                    if(historicalOnly) GrizzlyHelpDialog(overview=if(onLocalEdit!=null) R.string.help_xlsx_review else R.string.help_archive_review,onClose={helpOpen=false})
                    else GrizzlyHelpDialog(includeReview=true,onReplay={startTour()},replayEnabled=safe,onClose={helpOpen=false})
                }
                if(operationProgress!=null) OperationProgressBar(operationProgress)
                else if(checking) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=listState,verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(vertical=10.dp)) {
                    item(key="review_controls") {
                        Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            if(state.syncing || state.failed.isNotEmpty() || state.blocks.size<state.total)
                                Text(stringResource(R.string.review_incomplete),modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset),color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall)
                            Box(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                                OutlinedButton(onClick={interacted=true;blockMenu=true},modifier=Modifier.fillMaxWidth()) {
                                    Text((blocks.firstOrNull { it.tab.id==block }?.tab?.name ?: stringResource(R.string.review_all_blocks))+"  ▾")
                                }
                                DropdownMenu(expanded=blockMenu,onDismissRequest={blockMenu=false}) {
                                    DropdownMenuItem(text={Text(stringResource(R.string.review_all_blocks))},onClick={block=null;blockMenu=false;mode=-1})
                                    blocks.forEach { b->
                                        val n=rows.count { it.tab==b.tab.id && it.priority!=ReviewPriority.WARNING && (it.priority==ReviewPriority.PLAN || it.key !in ignored) }
                                        DropdownMenuItem(text={Text(b.tab.name+" · "+n)},onClick={block=b.tab.id;blockMenu=false;mode=-1})
                                    }
                                }
                            }
                            GrizzlyChipStrip(modifier=Modifier.tourAnchor(anchors,"filters")) {
                                itemsIndexed(ReviewFilter.entries,key={_,filter->filter.name}) { index,filter->
                                    val accent=filter.accent()
                                    val severity=stringResource(filter.severityLabel())
                                    val name=stringResource(filter.title(),buckets[index].size)
                                    val severityIcon=filter.severityIcon()
                                    FilterChip(selected=activeMode==index,onClick={interacted=true;mode=index},
                                        label={Text(name)},leadingIcon=if(severityIcon!=null) {
                                            { Icon(painterResource(severityIcon),severity,Modifier.size(15.dp),tint=accent) }
                                        } else null,
                                        colors=FilterChipDefaults.filterChipColors(containerColor=accent.copy(alpha=.07f),
                                            labelColor=accent,selectedContainerColor=accent.copy(alpha=.20f),selectedLabelColor=accent,
                                            selectedLeadingIconColor=accent,iconColor=accent))
                                }
                            }
                            Column(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                            if(result!=null && (block==null || result.tab==block)) {
                                val label=blocks.firstOrNull { it.tab.id==result.tab }?.tab?.name.orEmpty()
                                val message=result.message
                                val after=result.after
                                val before=result.before
                                if(result.running) Text(stringResource(R.string.review_recheck_running,label),style=MaterialTheme.typography.bodySmall)
                                else if(message!=null) Text(label+": "+stringResource(message),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                                else if(result.target!=null && result.corrected==null) Text(stringResource(R.string.review_checked_not_confirmed),style=MaterialTheme.typography.bodySmall)
                                else if(result.target==null && after!=null && before!=null) Text(stringResource(R.string.review_recheck_result,label,after,before),style=MaterialTheme.typography.bodySmall)
                            }
                            if(openFailed) Text(stringResource(R.string.review_open_failed),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if(inlineDemo && gesture!=null) item(key="tour-gesture-example") {
                        ReviewTourSample(gesture,Modifier.padding(horizontal=GrizzlyLayout.pageInset).tourAnchor(anchors,"gesture-card"))
                    }
                    if(fixed!=null) item(key="review_fixed") {
                        AnimatedVisibility(visible=showFixed,exit=shrinkVertically(animationSpec=tween(300))+fadeOut(animationSpec=tween(250))) {
                            val f=fixed.target!!
                            val green=if(androidx.compose.foundation.isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF2E7D32)
                            OutlinedCard(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset),colors=CardDefaults.outlinedCardColors(containerColor=green.copy(alpha=.10f))) {
                                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                        Icon(painterResource(R.drawable.ic_done),null,tint=green,modifier=Modifier.size(20.dp))
                                        Text(stringResource(R.string.review_fixed),color=green,style=MaterialTheme.typography.titleMedium)
                                    }
                                    Text(listOf(f.exercise,f.week,f.cell).filter { it.isNotBlank() }.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                                    val previous=f.cellValue ?: f.raw
                                    Text(if(previous==fixed.corrected) previous else previous+" → "+fixed.corrected,style=MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    if(visible.isEmpty()) item { Text(stringResource(R.string.review_empty),modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset),style=MaterialTheme.typography.bodyMedium) }
                    items(visible,key={it.key}) { row->
                        val f=row.finding
                        val location=listOf(row.block,f.week,f.day,f.cell).filter { it.isNotBlank() }.joinToString(" · ")
                        val reason=stringResource(f.kind.label())
                        val setText=f.set?.let { stringResource(R.string.set_number,it) }.orEmpty()
                        val expectedCount=f.expectedCount
                        val actualCount=f.actualCount
                        val countText=if(expectedCount!=null && actualCount!=null) stringResource(R.string.count_mismatch,expectedCount,actualCount) else ""
                        val original=stringResource(R.string.review_original)
                        val source=f.cellValue ?: f.raw
                        val shownSource=source.ifBlank { stringResource(R.string.review_blank) }
                        val context=f.raw.takeIf { it.isNotBlank() && it!=source }.orEmpty()
                        val contextLabel=stringResource(R.string.review_context)
                        val copied=stringResource(R.string.review_copied)
                        val target=ReviewTarget(row.tab,f)
                        val copyText=listOf(location,f.exercise,f.detail,setText,reason,countText,original+": "+shownSource,if(context.isNotBlank()) contextLabel+": "+context else "",f.proposedCorrection.orEmpty()).filter { it.isNotBlank() }.joinToString("\n")
                        val canIgnore=row.priority!=ReviewPriority.PLAN && !checking
                        val ignoreAction=stringResource(if(row.key in ignored) R.string.review_restore else R.string.review_ignore)
                        Box(Modifier.fillMaxWidth().padding(horizontal=GrizzlyLayout.pageInset)) {
                        ReviewSwipeCard(enabled=canIgnore,label=ignoreAction,onSwipe={toggleIgnored(row)}) {
                        OutlinedCard(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).semantics {
                            if(canIgnore) customActions=listOf(CustomAccessibilityAction(ignoreAction) { toggleIgnored(row);true })
                        }.combinedClickable(
                            enabled=!checking,onClickLabel=stringResource(if(onLocalEdit!=null) R.string.xlsx_save_cell else R.string.review_open_cell),onLongClickLabel=stringResource(R.string.review_copy),
                            onClick={open(target)},onLongClick={interacted=true;clipboard.setText(AnnotatedString(copyText));coroutineScope.launch { snackbar.showSnackbar(copied,duration=SnackbarDuration.Short) }})) {
                            Column(Modifier.padding(start=12.dp,end=8.dp,top=6.dp,bottom=8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Text(location,style=MaterialTheme.typography.labelMedium,modifier=Modifier.weight(1f))
                                    if(!historicalOnly) IconButton(onClick={check(target)},enabled=!checking && !state.syncing) { Icon(painterResource(R.drawable.ic_review_sync),stringResource(R.string.review_recheck_cell),modifier=Modifier.size(20.dp)) }
                                }
                                if(f.exercise.isNotBlank()) Text(f.exercise,style=MaterialTheme.typography.titleMedium)
                                if(f.detail.isNotBlank()) Text(f.detail,style=MaterialTheme.typography.bodySmall)
                                if(setText.isNotBlank()) Text(setText,style=MaterialTheme.typography.labelSmall)
                                Text(reason,color=if(row.priority==ReviewPriority.PLAN) MaterialTheme.colorScheme.error else if(row.priority==ReviewPriority.MAIN_LIFTS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.titleSmall)
                                if(countText.isNotBlank()) Text(countText,style=MaterialTheme.typography.bodySmall)
                                if(f.cellValue!=null || f.raw.isNotBlank()) {
                                    Text(original,style=MaterialTheme.typography.labelMedium)
                                    Text(shownSource,style=MaterialTheme.typography.bodyMedium)
                                }
                                if(context.isNotBlank()) {
                                    Text(contextLabel,style=MaterialTheme.typography.labelMedium)
                                    Text(context,style=MaterialTheme.typography.bodySmall)
                                }
                                f.proposedCorrection?.let { proposed->
                                    Text(stringResource(R.string.review_proposed_correction),style=MaterialTheme.typography.labelMedium)
                                    Text(proposed,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        }
                        }
                    }
                }
                SnackbarHost(snackbar,modifier=Modifier.padding(horizontal=GrizzlyLayout.pageInset))
            }
            if(tourActive && safe) {
                val step=steps[tourStep]
                val demo: (@Composable ()->Unit)? = gesture?.let { g -> { ReviewTourSample(g) } }
                GuidedTourOverlay(step,tourStep,steps.size,tourRoot,anchors[step.anchor],
                    onBack={if(tourStep>0) tourStep--},onNext={
                        val next=TourPolicy.next(tourStep,steps.size)
                        if(next<0) closeTour(true) else tourStep=next
                    },onSkip={closeTour(true)},fallbackDemonstration=demo)
            }
            }
        }
    }
}

/** Synthetic row, visually aligned with real review cards, but no source identity,
 * gesture handler, sync action or mutation callback. */
@Composable
private fun ReviewTourSample(gesture:TourGesture,modifier:Modifier=Modifier) {
    TourGestureStage(gesture=gesture,modifier=modifier,
        swipeAction=stringResource(R.string.review_ignore),
        swipeDone=stringResource(R.string.tour_demo_undo)) {
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(start=12.dp,end=12.dp,top=10.dp,bottom=12.dp),
                verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.tour_sample),style=MaterialTheme.typography.labelMedium,
                        color=MaterialTheme.colorScheme.primary,modifier=Modifier.weight(1f))
                    Icon(painterResource(R.drawable.ic_review_sync),null,Modifier.size(20.dp),
                        tint=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(stringResource(R.string.tour_sample_exercise),style=MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.tour_sample_finding),style=MaterialTheme.typography.titleSmall,
                    color=ReviewFilter.MAIN_WARNING.accent())
                Text(stringResource(R.string.review_original),style=MaterialTheme.typography.labelMedium)
                Text("8@8",style=MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// One deliberate horizontal swipe, never a tap/vertical scroll, acknowledges optional evidence.
// Returning false keeps the state settled if the keyed row is immediately restored by Undo.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewSwipeCard(enabled:Boolean,label:String,onSwipe:()->Unit,content:@Composable ()->Unit) {
    if(!enabled) { content();return }
    val action by rememberUpdatedState(onSwipe)
    val state=rememberSwipeToDismissBoxState(confirmValueChange={ value->
        if(value==SwipeToDismissBoxValue.EndToStart) action()
        value==SwipeToDismissBoxValue.Settled
    })
    SwipeToDismissBox(state=state,enableDismissFromStartToEnd=false,enableDismissFromEndToStart=true,
        backgroundContent={
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal=20.dp),contentAlignment=Alignment.CenterEnd) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(R.drawable.ic_review_archive),null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(label,color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelLarge)
                }
            }
        }) { content() }
}
