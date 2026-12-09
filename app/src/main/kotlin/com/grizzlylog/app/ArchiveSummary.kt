package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*

@Composable
fun ArchiveSummary(state:ArchiveState,selected:Int?,recheck:ReviewRecheck?,onRecheck:(Int)->Unit,onExternal:(Int)->Unit) {
    if(state.total==0) return
    var reviewOpen by remember(state.sheet) { mutableStateOf(false) }
    val prefs=LocalContext.current.getSharedPreferences("import-review",android.content.Context.MODE_PRIVATE)
    val ignored=remember(state.sheet,reviewOpen,state.blocks) { prefs.getStringSet(PlanParser.digest(state.sheet),emptySet()).orEmpty().toSet() }
    val counts=remember(state.blocks,ignored) {
        val current=state.blocks.values.filter { PlanSelection.number(it.tab.name)!=null }.maxByOrNull { PlanSelection.number(it.tab.name) ?: -1 }?.tab?.id
        val result=IntArray(ReviewPriority.entries.size)
        state.blocks.values.forEach { b->b.projection.review.forEach { f->
            val p=f.priority(b.tab.id==current)
            if(p==ReviewPriority.PLAN || f.acknowledgementKey(state.sheet,b.tab.id) !in ignored) result[p.ordinal]++
        } }
        result
    }
    if(reviewOpen) ImportReviewDialog(state,recheck,onRecheck,onExternal) { reviewOpen=false }
    val count=state.blocks.size.coerceAtMost(state.total)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)) {
        TextButton(onClick={reviewOpen=true},contentPadding=PaddingValues(horizontal=0.dp,vertical=4.dp)) {
            Text(stringResource(R.string.review_priority_summary,count,state.total,counts[0]+counts[1],counts[2]))
        }
        if(state.syncing) Text(stringResource(R.string.archive_syncing),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(!state.syncing && count<state.total) Text(pluralStringResource(R.plurals.archive_incomplete,state.total-count,state.total-count),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
        if(state.failed.isNotEmpty()) Text(pluralStringResource(R.plurals.archive_failed_count,state.failed.size,state.failed.size),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error)
    }
}
