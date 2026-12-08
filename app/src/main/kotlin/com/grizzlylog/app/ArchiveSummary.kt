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
    var expanded by remember(state.sheet) { mutableStateOf(false) }
    var reviewOpen by remember(state.sheet) { mutableStateOf(false) }
    val reviewCount=remember(state.blocks) { state.blocks.values.sumOf { it.projection.review.size } }
    if(reviewOpen) ImportReviewDialog(state) { reviewOpen=false }
    val count=state.blocks.size.coerceAtMost(state.total)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)) {
        TextButton(onClick={expanded=!expanded},contentPadding=PaddingValues(horizontal=0.dp,vertical=4.dp)) {
            Text(stringResource(R.string.archive_progress,count,state.total))
        }
        TextButton(onClick={reviewOpen=true},contentPadding=PaddingValues(horizontal=0.dp,vertical=4.dp)) {
            Text(stringResource(R.string.review_open,reviewCount))
        }
        if(state.syncing) Text(stringResource(R.string.archive_syncing),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(!state.syncing && count<state.total) Text(pluralStringResource(R.plurals.archive_incomplete,state.total-count,state.total-count),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
        if(state.failed.isNotEmpty()) Text(pluralStringResource(R.plurals.archive_failed_count,state.failed.size,state.failed.size),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error)
        if(expanded) {
            for(block in state.blocks.values.sortedByDescending { PlanSelection.number(it.tab.name) ?: -1 }) {
                val p=block.projection
                val count=p.audit.countMismatch
                val unparsed=p.audit.rawEntries
                val warnings=p.audit.layoutWarnings
                Text(block.tab.name,style=MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.archive_audit,p.days.size,count,unparsed,warnings),style=MaterialTheme.typography.bodySmall,color=if(count+unparsed+warnings>0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.archive_measurement_audit,p.audit.measured,p.audit.partial,p.audit.fractional,p.audit.textPrescriptions,p.audit.missingAnchors),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(p.audit.unresolved>0) Text(stringResource(R.string.archive_unresolved,p.audit.unresolved),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.tertiary)
                if(p.audit.timedLoads>0) Text(stringResource(R.string.archive_timed_loads,p.audit.timedLoads),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(p.audit.missingWeights>0) Text(pluralStringResource(R.plurals.archive_missing_weight,p.audit.missingWeights,p.audit.missingWeights),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(block.tab.id in state.failed) Text(stringResource(R.string.archive_stale),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error)
            }
        }
    }
}
