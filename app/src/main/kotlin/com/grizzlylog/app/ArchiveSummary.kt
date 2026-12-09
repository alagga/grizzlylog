package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*

@Composable
fun ArchiveSummary(state:ArchiveState,selected:Int?) {
    if(state.total==0) return
    var reviewOpen by remember(state.sheet) { mutableStateOf(false) }
    val errors=remember(state.blocks) { state.blocks.values.sumOf { b->b.projection.review.count { it.kind.severity==ReviewSeverity.ERROR } } }
    if(reviewOpen) ImportReviewDialog(state) { reviewOpen=false }
    val count=state.blocks.size.coerceAtMost(state.total)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)) {
        TextButton(onClick={reviewOpen=true},contentPadding=PaddingValues(horizontal=0.dp,vertical=4.dp)) {
            Text(stringResource(R.string.review_summary,count,state.total,errors))
        }
        if(state.syncing) Text(stringResource(R.string.archive_syncing),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(!state.syncing && count<state.total) Text(pluralStringResource(R.plurals.archive_incomplete,state.total-count,state.total-count),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
        if(state.failed.isNotEmpty()) Text(pluralStringResource(R.plurals.archive_failed_count,state.failed.size,state.failed.size),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error)
    }
}
