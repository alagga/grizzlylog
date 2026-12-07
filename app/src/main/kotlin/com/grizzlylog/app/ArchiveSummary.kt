package com.grizzlylog.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.grizzlylog.core.*

@Composable
fun ArchiveSummary(state:ArchiveState,selected:Int?) {
    if(state.total==0) return
    var expanded by remember(state.sheet) { mutableStateOf(false) }
    val count=state.blocks.size.coerceAtMost(state.total)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)) {
        TextButton(onClick={expanded=!expanded},contentPadding=PaddingValues(horizontal=0.dp,vertical=4.dp)) {
            Text(stringResource(R.string.archive_progress,count,state.total))
        }
        if(state.syncing) Text(stringResource(R.string.archive_syncing),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(!state.syncing && count<state.total) Text(stringResource(R.string.archive_incomplete,state.total-count),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
        if(state.failed.isNotEmpty()) Text(stringResource(R.string.archive_failed_count,state.failed.size),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error)
        if(expanded) {
            for(block in state.blocks.values.sortedByDescending { PlanSelection.number(it.tab.name) ?: -1 }) {
                val p=block.projection
                val count=remember(p) { p.days.sumOf { (_,d)->d.exercises.count { it.countMismatch } } }
                val unparsed=remember(p) { p.unparsedCount() }
                val warnings=remember(p) { p.discovery.warnings.size+p.discovery.days.sumOf { d->d.weeks.count { it.publication==Publication.NEEDS_REVIEW } } }
                Text(block.tab.name,style=MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.archive_audit,p.days.size,count,unparsed,warnings),style=MaterialTheme.typography.bodySmall,color=if(count+unparsed+warnings>0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                if(block.tab.id in state.failed) Text(stringResource(R.string.archive_stale),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error)
            }
        }
    }
}
