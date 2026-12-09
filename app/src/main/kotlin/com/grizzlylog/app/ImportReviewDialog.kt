package com.grizzlylog.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
private fun ImportFinding.hint()=when(kind) {
    ReviewKind.UNKNOWN_PATTERN->when {
        legacy->R.string.review_hint_legacy
        timed->R.string.review_hint_timed
        grouped->R.string.review_hint_grouped
        else->R.string.review_hint_individual
    }
    ReviewKind.ORPHAN_QUALIFIER->R.string.review_hint_orphan
    ReviewKind.MISSING_ANCHOR->R.string.review_hint_anchor
    ReviewKind.COUNT_MISMATCH->R.string.review_hint_count
    ReviewKind.LAYOUT->R.string.review_hint_layout
    ReviewKind.DATE_VALUE->R.string.review_hint_date
    ReviewKind.MISSING_WEIGHT->R.string.review_hint_weight
    ReviewKind.MISSING_REPS->R.string.review_hint_reps
    ReviewKind.AMBIGUOUS_VALUE->R.string.review_hint_ambiguous
}
private data class ReviewRow(val block:String,val tab:Int,val finding:ImportFinding,val key:String,val priority:ReviewPriority)
private fun ReviewPriority.title()=when(this) {
    ReviewPriority.PLAN->R.string.review_priority_plan
    ReviewPriority.MAIN_LIFTS->R.string.review_priority_main
    ReviewPriority.OTHER->R.string.review_priority_other
    ReviewPriority.WARNING->R.string.review_priority_warning
}
@Composable
fun ImportReviewDialog(state:ArchiveState,onClose:()->Unit) {
    val prefs=LocalContext.current.getSharedPreferences("import-review",android.content.Context.MODE_PRIVATE)
    val scope=remember(state.sheet) { PlanParser.digest(state.sheet) }
    var ignored by remember(scope) { mutableStateOf(prefs.getStringSet(scope,emptySet()).orEmpty().toSet()) }
    fun acknowledge(key:String,value:Boolean) {
        ignored=if(value) ignored+key else ignored-key
        prefs.edit().putStringSet(scope,ignored).apply()
    }
    var mode by rememberSaveable { mutableIntStateOf(-1) }
    var block by rememberSaveable { mutableStateOf<Int?>(null) }
    var blockMenu by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val blocks=remember(state.blocks) { state.blocks.values.sortedByDescending { PlanSelection.number(it.tab.name) ?: -1 } }
    val current=remember(blocks) { blocks.firstOrNull { PlanSelection.number(it.tab.name)!=null }?.tab?.id }
    val rows=remember(blocks,state.sheet,current) {
        blocks.flatMap { b->b.projection.review.sortedWith(compareBy<ImportFinding>{ it.row ?: -1 }.thenBy { it.column ?: -1 }.thenBy { it.set ?: -1 }).map {
            ReviewRow(b.tab.name,b.tab.id,it,it.acknowledgementKey(state.sheet,b.tab.id),it.priority(b.tab.id==current))
        } }.distinctBy { it.key }
    }
    val scoped=remember(rows,block) { rows.filter { block==null || it.tab==block } }
    val buckets=remember(scoped,ignored) {
        ReviewPriority.entries.map { p->scoped.filter { it.priority==p && (p==ReviewPriority.PLAN || it.key !in ignored) } }
    }
    val dismissed=remember(scoped,ignored) { scoped.filter { it.priority!=ReviewPriority.PLAN && it.key in ignored } }
    val activeMode=if(mode<0) (0..2).firstOrNull { buckets[it].isNotEmpty() } ?: 0 else mode
    val visible=remember(buckets,dismissed,activeMode,query) {
        val terms=query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        (if(activeMode==4) dismissed else buckets[activeMode]).filter { x->
            terms.all { term->listOf(x.block,x.finding.week,x.finding.day,x.finding.exercise,x.finding.detail,x.finding.cell,x.finding.raw,x.finding.cellValue.orEmpty()).any { it.contains(term,true) } }
        }
    }
    val errors=remember(buckets) { buckets.take(3).flatten() }
    val clipboard=LocalClipboardManager.current
    val uriHandler=LocalUriHandler.current
    fun link(tab:Int,cell:String="")="https://docs.google.com/spreadsheets/d/"+state.sheet+"/edit#gid="+tab+(if(cell.isNotBlank()) "&range="+cell else "")
    var openFailed by remember { mutableStateOf(false) }
    fun open(url:String) { runCatching { uriHandler.openUri(url) }.onFailure { openFailed=true } }
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.review_title),style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
                    TextButton(onClick=onClose) { Text(stringResource(android.R.string.cancel)) }
                }
                Text(stringResource(R.string.review_scope,state.blocks.size,state.total),style=MaterialTheme.typography.bodySmall)
                if(state.syncing || state.failed.isNotEmpty() || state.blocks.size<state.total)
                    Text(stringResource(R.string.review_incomplete),color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall)
                Box {
                    OutlinedButton(onClick={blockMenu=true},modifier=Modifier.fillMaxWidth()) {
                        Text((blocks.firstOrNull { it.tab.id==block }?.tab?.name ?: stringResource(R.string.review_all_blocks))+"  ▾")
                    }
                    DropdownMenu(expanded=blockMenu,onDismissRequest={blockMenu=false}) {
                        DropdownMenuItem(text={Text(stringResource(R.string.review_all_blocks))},onClick={block=null;blockMenu=false;mode=-1})
                        blocks.forEach { b->
                            val n=rows.count { it.tab==b.tab.id && it.priority!=ReviewPriority.WARNING && (it.priority==ReviewPriority.PLAN || it.key !in ignored) }
                            DropdownMenuItem(text={Text(b.tab.name+" · "+stringResource(R.string.review_open_findings,n))},onClick={block=b.tab.id;blockMenu=false;mode=-1})
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    (ReviewPriority.entries.mapIndexed { i,p->p.title() to buckets[i].size }+ (R.string.review_ignored to dismissed.size)).forEachIndexed { index,(label,n)->
                        FilterChip(activeMode==index,{mode=index},{Text(stringResource(label,n))})
                    }
                }
                Text(stringResource(when(activeMode) { 0->R.string.review_explain_plan;1->R.string.review_explain_main;2->R.string.review_explain_other;3->R.string.review_explain_warning;else->R.string.review_explain_ignored }),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text(stringResource(R.string.review_search))})
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    val tab=block
                    if(tab!=null) TextButton(onClick={open(link(tab))}) { Text(stringResource(R.string.review_open_block)) }
                    TextButton(enabled=errors.isNotEmpty(),onClick={
                        clipboard.setText(AnnotatedString(errors.joinToString("\n") { x->
                            listOf(x.block,x.finding.week,x.finding.day,x.finding.exercise,x.finding.cell,
                                x.finding.cellValue ?: x.finding.raw,link(x.tab,x.finding.cell)).joinToString(" · ")
                        }))
                    }) { Text(stringResource(R.string.review_copy_errors)) }
                }
                if(openFailed) Text(stringResource(R.string.review_open_failed),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.review_visible,visible.size),style=MaterialTheme.typography.labelMedium)
                LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=12.dp)) {
                    if(visible.isEmpty()) item { Text(stringResource(R.string.review_empty),style=MaterialTheme.typography.bodyMedium) }
                    items(visible,key={it.key}) { row->
                        val f=row.finding
                        val location=listOf(row.block,f.week,f.day,f.cell).filter { it.isNotBlank() }.joinToString(" · ")
                        val reason=stringResource(f.kind.label())
                        val hint=stringResource(f.hint())
                        val setText=f.set?.let { stringResource(R.string.set_number,it) }.orEmpty()
                        val expectedCount=f.expectedCount
                        val actualCount=f.actualCount
                        val countText=if(expectedCount!=null && actualCount!=null) stringResource(R.string.count_mismatch,expectedCount,actualCount) else ""
                        val original=stringResource(R.string.review_original)
                        val expected=stringResource(R.string.review_expected)
                        val source=f.cellValue ?: f.raw
                        val shownSource=source.ifBlank { stringResource(R.string.review_blank) }
                        val context=f.raw.takeIf { it.isNotBlank() && it!=source }.orEmpty()
                        val contextLabel=stringResource(R.string.review_context)
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                Text(location,style=MaterialTheme.typography.labelMedium)
                                if(f.exercise.isNotBlank()) Text(f.exercise,style=MaterialTheme.typography.titleMedium)
                                if(f.detail.isNotBlank()) Text(f.detail,style=MaterialTheme.typography.bodySmall)
                                if(setText.isNotBlank()) Text(setText,style=MaterialTheme.typography.labelSmall)
                                Text(reason,color=if(row.priority==ReviewPriority.PLAN) MaterialTheme.colorScheme.error else if(row.priority==ReviewPriority.MAIN_LIFTS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.titleSmall)
                                if(countText.isNotBlank()) Text(countText,style=MaterialTheme.typography.bodySmall)
                                if(f.cellValue!=null || f.raw.isNotBlank()) {
                                    Text(original,style=MaterialTheme.typography.labelMedium)
                                    SelectionContainer { Text(shownSource,style=MaterialTheme.typography.bodyMedium) }
                                }
                                if(context.isNotBlank()) {
                                    Text(contextLabel,style=MaterialTheme.typography.labelMedium)
                                    SelectionContainer { Text(context,style=MaterialTheme.typography.bodySmall) }
                                }
                                Text(expected,style=MaterialTheme.typography.labelMedium)
                                Text(hint,style=MaterialTheme.typography.bodySmall)
                                f.proposedCorrection?.let { proposed->
                                    Text(stringResource(R.string.review_proposed_correction),style=MaterialTheme.typography.labelMedium)
                                    SelectionContainer { Text(proposed,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary) }
                                }
                                Row(Modifier.horizontalScroll(rememberScrollState())) {
                                if(f.cell.isNotBlank()) TextButton(onClick={open(link(row.tab,f.cell))}) { Text(stringResource(R.string.review_open_cell)) }
                                if(row.priority!=ReviewPriority.PLAN) TextButton(onClick={acknowledge(row.key,row.key !in ignored)}) { Text(stringResource(if(row.key in ignored) R.string.review_restore else R.string.review_ignore)) }
                                TextButton(onClick={
                                    clipboard.setText(AnnotatedString(listOf(location,f.exercise,f.detail,setText,reason,countText,
                                        original+": "+shownSource,if(context.isNotBlank()) contextLabel+": "+context else "",expected+": "+hint,f.proposedCorrection.orEmpty()).filter { it.isNotBlank() }.joinToString("\n")))
                                }) { Text(stringResource(R.string.review_copy)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
