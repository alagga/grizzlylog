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
private data class ReviewRow(val block:String,val finding:ImportFinding)
@Composable
fun ImportReviewDialog(state:ArchiveState,onClose:()->Unit) {
    var category by remember { mutableStateOf<ReviewCategory?>(null) }
    var query by remember { mutableStateOf("") }
    val rows=remember(state.blocks) {
        state.blocks.values.sortedByDescending { PlanSelection.number(it.tab.name) ?: -1 }.flatMap { b->
            b.projection.review.map { ReviewRow(b.tab.name,it) }
        }
    }
    val visible=remember(rows,category,query) {
        val terms=query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        rows.filter { x->(category==null || x.finding.kind.category==category) &&
            terms.all { term->listOf(x.block,x.finding.week,x.finding.day,x.finding.exercise,x.finding.detail,x.finding.cell,x.finding.raw,x.finding.cellValue.orEmpty()).any { it.contains(term,true) } } }
    }
    val clipboard=LocalClipboardManager.current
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
                Text(stringResource(R.string.review_explanation),style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text(stringResource(R.string.review_search))})
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    FilterChip(category==null,{category=null},{Text(stringResource(R.string.review_all,rows.size))})
                    ReviewCategory.entries.forEach { cat->
                        FilterChip(category==cat,{category=cat},{Text(stringResource(cat.label())+" ("+rows.count { it.finding.kind.category==cat }+")")})
                    }
                }
                Text(stringResource(R.string.review_visible,visible.size),style=MaterialTheme.typography.labelMedium)
                LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=12.dp)) {
                    if(visible.isEmpty()) item { Text(stringResource(R.string.review_empty),style=MaterialTheme.typography.bodyMedium) }
                    items(visible) { row->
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
                                Text(reason,color=if(f.kind.category==ReviewCategory.SOURCE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.titleSmall)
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
                                TextButton(onClick={
                                    clipboard.setText(AnnotatedString(listOf(location,f.exercise,f.detail,setText,reason,countText,
                                        original+": "+shownSource,if(context.isNotBlank()) contextLabel+": "+context else "",expected+": "+hint).filter { it.isNotBlank() }.joinToString("\n")))
                                }) { Text(stringResource(R.string.review_copy)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
